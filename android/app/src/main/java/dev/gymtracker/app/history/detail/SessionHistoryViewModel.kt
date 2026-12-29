package dev.gymtracker.app.history.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.history.HistoryRepository
import dev.gymtracker.app.history.SessionComparison
import dev.gymtracker.app.workout.SessionDetail
import dev.gymtracker.app.workout.SessionRepository
import dev.gymtracker.app.workout.SetDraft
import dev.gymtracker.app.workout.SetForm
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionHistoryUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val session: SessionDetail? = null,
    /** Nula enquanto carrega ou se falhar (a tela mostra o treino sem a comparação). */
    val comparison: SessionComparison? = null,
    val setForm: SetForm? = null,
    val message: String? = null,
)

/** Detalhe de um treino passado (F4.2), comparação com o anterior da ficha (F4.4) e correção de séries (F3.9). */
@HiltViewModel
class SessionHistoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val sessions: SessionRepository,
    private val history: HistoryRepository,
) : ViewModel() {

    /** Argumento de [dev.gymtracker.app.core.navigation.SessionHistoryRoute]. */
    private val id: String = checkNotNull(savedStateHandle["id"]) { "id do treino ausente" }

    private val _state = MutableStateFlow(SessionHistoryUiState())
    val state: StateFlow<SessionHistoryUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            val comparison = async { history.comparison(id) }
            sessions.get(id).fold(
                onSuccess = { session -> _state.update { it.copy(loading = false, session = session) } },
                onFailure = { error -> _state.update { it.copy(loading = false, error = messageFor(error)) } },
            )
            comparison.await().onSuccess { c -> _state.update { it.copy(comparison = c) } }
        }
    }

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
        if (form.saving) return
        val draft = form.draft.validated()
        if (draft.hasErrors) {
            _state.update { it.copy(setForm = form.copy(draft = draft)) }
            return
        }
        _state.update { it.copy(setForm = form.copy(draft = draft, saving = true, error = null)) }
        viewModelScope.launch {
            sessions.updateSet(id, form.entryId, form.setId, draft.toInput()).fold(
                onSuccess = { updated -> changed(updated, "Série ${form.setNumber} corrigida") },
                onFailure = { error ->
                    val (withErrors, message) = draft.withServerErrors(error)
                    _state.update { it.copy(setForm = it.setForm?.copy(draft = withErrors, saving = false, error = message)) }
                },
            )
        }
    }

    fun removeSet() {
        val form = _state.value.setForm ?: return
        if (form.saving) return
        _state.update { it.copy(setForm = form.copy(saving = true, error = null)) }
        viewModelScope.launch {
            sessions.removeSet(id, form.entryId, form.setId).fold(
                onSuccess = { updated -> changed(updated, "Série ${form.setNumber} removida") },
                onFailure = { error ->
                    _state.update { it.copy(setForm = it.setForm?.copy(saving = false, error = messageFor(error))) }
                },
            )
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Volume e cargas mudaram: a comparação também. */
    private suspend fun changed(session: SessionDetail, message: String) {
        _state.update { it.copy(session = session, setForm = null, message = message) }
        history.comparison(id).onSuccess { c -> _state.update { it.copy(comparison = c) } }
    }
}
