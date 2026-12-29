package dev.gymtracker.app.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.plan.PlanRepository
import dev.gymtracker.app.plan.PlanSummary
import dev.gymtracker.app.workout.timer.RestTimer
import dev.gymtracker.app.workout.timer.RestTimerState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkoutUiState(
    val loading: Boolean = true,
    /** Falha ao carregar: a tela inteira mostra o erro. */
    val error: String? = null,
    /** Treino em andamento; nulo mostra a tela para iniciar um. */
    val session: SessionDetail? = null,
    /** Fichas ativas, para iniciar um treino a partir delas. */
    val plans: List<PlanSummary> = emptyList(),
    /** Iniciando, finalizando, cancelando ou removendo um exercício. */
    val busy: Boolean = false,
    /** Valores digitados por exercício; sem entrada, vale [suggestNextSet]. */
    val drafts: Map<String, SetDraft> = emptyMap(),
    /** Exercícios com uma série sendo registrada agora. */
    val savingSets: Set<String> = emptySet(),
    val setForm: SetForm? = null,
    val entryForm: EntryForm? = null,
    val notesForm: NotesForm? = null,
    val confirm: WorkoutConfirm? = null,
    /** Resumo do treino recém-finalizado, mostrado na tela inicial. */
    val finished: SessionDetail? = null,
    val message: String? = null,
) {
    fun draftFor(entry: SessionEntry): SetDraft = drafts[entry.id] ?: suggestNextSet(entry)
}

/** Tela do treino (F3): iniciar, registrar séries, timer de descanso, finalizar ou cancelar. */
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val repository: SessionRepository,
    private val plans: PlanRepository,
    private val timer: RestTimer,
) : ViewModel() {

    private val _state = MutableStateFlow(WorkoutUiState())
    val state: StateFlow<WorkoutUiState> = _state.asStateFlow()

    val restTimer: StateFlow<RestTimerState?> = timer.state

    init {
        load()
        // Exercícios adicionados ou trocados pelo seletor: atualiza sem tirar o conteúdo da tela.
        viewModelScope.launch { repository.changes.collectLatest { refresh() } }
        viewModelScope.launch { plans.changes.collectLatest { loadPlans() } }
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            loadPlans()
            repository.current().fold(
                onSuccess = { session -> show(session) },
                onFailure = { error -> _state.update { it.copy(loading = false, error = messageFor(error)) } },
            )
        }
    }

    private suspend fun refresh() {
        repository.current().onSuccess { session -> show(session) }
    }

    private suspend fun loadPlans() {
        plans.list(archived = false).onSuccess { list -> _state.update { it.copy(plans = list) } }
    }

    // ---------- iniciar ----------

    /** `planId` nulo = treino livre (F3.1). */
    fun start(planId: String?) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, finished = null) }
        viewModelScope.launch {
            repository.start(planId).fold(
                onSuccess = { session -> show(session); _state.update { it.copy(busy = false) } },
                onFailure = { error ->
                    if (error.code == "session-in-progress") {
                        // Iniciado em outro lugar: abre o que já está em andamento.
                        refresh()
                        _state.update { it.copy(busy = false, message = "Já existe um treino em andamento") }
                    } else {
                        _state.update { it.copy(busy = false, message = messageFor(error)) }
                    }
                },
            )
        }
    }

    fun dismissFinished() = _state.update { it.copy(finished = null) }

    // ---------- registrar séries (F3.2) ----------

    fun onDraftChange(entryId: String, draft: SetDraft) =
        _state.update { it.copy(drafts = it.drafts + (entryId to draft.copy(weightError = null, repsError = null))) }

    fun addSet(entryId: String) {
        val s = _state.value
        val session = s.session ?: return
        val entry = session.exercises.find { it.id == entryId } ?: return
        if (entryId in s.savingSets) return
        val draft = s.draftFor(entry).validated()
        if (draft.hasErrors) {
            _state.update { it.copy(drafts = it.drafts + (entryId to draft)) }
            return
        }
        _state.update { it.copy(savingSets = it.savingSets + entryId) }
        viewModelScope.launch {
            repository.addSet(session.id, entryId, draft.toInput()).fold(
                onSuccess = { result ->
                    // A próxima série volta a ser sugerida a partir da que acabou de entrar.
                    _state.update {
                        it.copy(
                            savingSets = it.savingSets - entryId,
                            drafts = it.drafts - entryId,
                            message = recordsMessage(entry.exercise.name, result.newRecords) ?: it.message,
                        )
                    }
                    if (result.restSeconds > 0) timer.start(result.restSeconds, entry.exercise.name)
                    // O treino atualizado vem pelo `changes` do repositório (ver init).
                },
                onFailure = { error ->
                    val (withErrors, message) = draft.withServerErrors(error)
                    _state.update {
                        it.copy(
                            savingSets = it.savingSets - entryId,
                            drafts = it.drafts + (entryId to withErrors),
                            message = message ?: it.message,
                        )
                    }
                },
            )
        }
    }

    // ---------- editar ou remover série ----------

    fun openSet(entryId: String, setId: String) = _state.update { s ->
        val entry = s.session?.exercises?.find { it.id == entryId } ?: return@update s
        val set = entry.sets.find { it.id == setId } ?: return@update s
        s.copy(setForm = SetForm.from(entry, set))
    }

    fun onSetFormChange(draft: SetDraft) = _state.update {
        it.copy(setForm = it.setForm?.copy(draft = draft.copy(weightError = null, repsError = null), error = null))
    }

    fun dismissSetForm() = _state.update { if (it.setForm?.saving == true) it else it.copy(setForm = null) }

    fun submitSet() {
        val form = _state.value.setForm ?: return
        val session = _state.value.session ?: return
        if (form.saving) return
        val draft = form.draft.validated()
        if (draft.hasErrors) {
            _state.update { it.copy(setForm = form.copy(draft = draft)) }
            return
        }
        _state.update { it.copy(setForm = form.copy(draft = draft, saving = true, error = null)) }
        viewModelScope.launch {
            repository.updateSet(session.id, form.entryId, form.setId, draft.toInput()).fold(
                onSuccess = { updated -> show(updated); _state.update { it.copy(setForm = null) } },
                onFailure = { error ->
                    val (withErrors, message) = draft.withServerErrors(error)
                    _state.update { it.copy(setForm = it.setForm?.copy(draft = withErrors, saving = false, error = message)) }
                },
            )
        }
    }

    fun removeSet() {
        val form = _state.value.setForm ?: return
        val session = _state.value.session ?: return
        if (form.saving) return
        _state.update { it.copy(setForm = form.copy(saving = true, error = null)) }
        viewModelScope.launch {
            repository.removeSet(session.id, form.entryId, form.setId).fold(
                onSuccess = { updated ->
                    show(updated)
                    _state.update { it.copy(setForm = null, message = "Série ${form.setNumber} removida") }
                },
                onFailure = { error ->
                    _state.update { it.copy(setForm = it.setForm?.copy(saving = false, error = messageFor(error))) }
                },
            )
        }
    }

    // ---------- descanso e anotação do exercício ----------

    fun openEntry(entryId: String) = _state.update { s ->
        s.session?.exercises?.find { it.id == entryId }?.let { s.copy(entryForm = EntryForm.from(it)) } ?: s
    }

    fun onEntryFormChange(rest: String, notes: String) = _state.update {
        val form = it.entryForm ?: return@update it
        it.copy(
            entryForm = form.copy(
                rest = rest,
                notes = notes,
                restError = form.restError.takeIf { rest == form.rest },
                notesError = form.notesError.takeIf { notes == form.notes },
                error = null,
            ),
        )
    }

    fun dismissEntryForm() = _state.update { if (it.entryForm?.saving == true) it else it.copy(entryForm = null) }

    fun submitEntry() {
        val form = _state.value.entryForm?.validated() ?: return
        val session = _state.value.session ?: return
        if (form.saving) return
        if (form.hasErrors) {
            _state.update { it.copy(entryForm = form) }
            return
        }
        _state.update { it.copy(entryForm = form.copy(saving = true)) }
        viewModelScope.launch {
            repository.updateEntry(session.id, form.entryId, form.toInput()).fold(
                onSuccess = { updated -> show(updated); _state.update { it.copy(entryForm = null) } },
                onFailure = { error ->
                    _state.update { it.copy(entryForm = it.entryForm?.copy(saving = false, error = messageFor(error))) }
                },
            )
        }
    }

    /** Pede confirmação para remover o exercício aberto no diálogo (e suas séries). */
    fun askRemoveEntry() = _state.update { s ->
        val form = s.entryForm ?: return@update s
        s.copy(entryForm = null, confirm = WorkoutConfirm.RemoveEntry(form.entryId, form.exerciseName))
    }

    // ---------- anotação do treino ----------

    fun openNotes() = _state.update { s -> s.session?.let { s.copy(notesForm = NotesForm(it.notes.orEmpty())) } ?: s }

    fun onNotesChange(notes: String) = _state.update { it.copy(notesForm = it.notesForm?.copy(notes = notes, error = null)) }

    fun dismissNotes() = _state.update { if (it.notesForm?.saving == true) it else it.copy(notesForm = null) }

    fun submitNotes() {
        val form = _state.value.notesForm ?: return
        val session = _state.value.session ?: return
        if (form.saving) return
        if (form.notes.trim().length > 2000) {
            _state.update { it.copy(notesForm = form.copy(error = "Até 2000 caracteres")) }
            return
        }
        _state.update { it.copy(notesForm = form.copy(saving = true)) }
        viewModelScope.launch {
            repository.updateNotes(session.id, form.notes.trim()).fold(
                onSuccess = { updated -> show(updated); _state.update { it.copy(notesForm = null) } },
                onFailure = { error ->
                    _state.update { it.copy(notesForm = it.notesForm?.copy(saving = false, error = messageFor(error))) }
                },
            )
        }
    }

    // ---------- finalizar, cancelar, remover exercício ----------

    fun askFinish() = _state.update { if (it.session == null) it else it.copy(confirm = WorkoutConfirm.Finish) }

    fun askCancel() = _state.update { if (it.session == null) it else it.copy(confirm = WorkoutConfirm.Cancel) }

    fun dismissConfirm() = _state.update { if (it.busy) it else it.copy(confirm = null) }

    fun confirm() {
        val s = _state.value
        val session = s.session ?: return
        val action = s.confirm ?: return
        if (s.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            when (action) {
                WorkoutConfirm.Finish -> repository.finish(session.id).fold(
                    onSuccess = { done ->
                        timer.stop()
                        _state.update { it.copy(busy = false, confirm = null, session = null, drafts = emptyMap(), finished = done) }
                    },
                    onFailure = ::actionFailed,
                )
                WorkoutConfirm.Cancel -> repository.cancel(session.id).fold(
                    onSuccess = {
                        timer.stop()
                        _state.update {
                            it.copy(busy = false, confirm = null, session = null, drafts = emptyMap(), message = "Treino cancelado")
                        }
                    },
                    onFailure = ::actionFailed,
                )
                is WorkoutConfirm.RemoveEntry -> repository.removeEntry(session.id, action.entryId).fold(
                    onSuccess = { updated ->
                        show(updated)
                        _state.update {
                            it.copy(
                                busy = false,
                                confirm = null,
                                drafts = it.drafts - action.entryId,
                                message = "${action.exerciseName} removido do treino",
                            )
                        }
                    },
                    onFailure = ::actionFailed,
                )
            }
        }
    }

    private fun actionFailed(error: Throwable) =
        _state.update { it.copy(busy = false, confirm = null, message = messageFor(error)) }

    // ---------- timer de descanso (F3.3) ----------

    fun addRest(seconds: Int) = timer.add(seconds)

    fun skipRest() = timer.stop()

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun show(session: SessionDetail?) = _state.update {
        val ids = session?.exercises?.map { e -> e.id }.orEmpty().toSet()
        it.copy(
            loading = false,
            error = null,
            session = session?.takeIf { s -> s.inProgress },
            drafts = it.drafts.filterKeys { id -> id in ids },
        )
    }

    private val Throwable.code: String? get() = (this as? ApiError.Http)?.problem?.code
}

/** Aviso de recorde pessoal (F3.6), ou nulo se não houve. */
fun recordsMessage(exerciseName: String, records: List<String>): String? {
    if (records.isEmpty()) return null
    val labels = records.map(::recordLabel)
    val joined = if (labels.size == 1) labels[0] else labels.dropLast(1).joinToString(", ") + " e " + labels.last()
    return "Novo recorde em $exerciseName: $joined!"
}
