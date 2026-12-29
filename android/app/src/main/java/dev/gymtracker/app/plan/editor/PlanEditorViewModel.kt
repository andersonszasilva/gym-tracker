package dev.gymtracker.app.plan.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.ExerciseRepository
import dev.gymtracker.app.plan.ItemField
import dev.gymtracker.app.plan.PlanDetail
import dev.gymtracker.app.plan.PlanItem
import dev.gymtracker.app.plan.PlanItemForm
import dev.gymtracker.app.plan.PlanNameForm
import dev.gymtracker.app.plan.PlanRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanEditorUiState(
    val loading: Boolean = true,
    /** Falha ao carregar: a tela inteira mostra o erro. */
    val error: String? = null,
    val plan: PlanDetail? = null,
    /** Itens na ordem exibida; durante o arraste difere de `plan.items` até a ordem ser salva. */
    val items: List<PlanItem> = emptyList(),
    val options: ExerciseOptions? = null,
    /** Duplicando, arquivando, restaurando ou salvando a ordem. */
    val busy: Boolean = false,
    /** Aviso em snackbar (sucesso ou falha de uma ação). */
    val message: String? = null,
    val nameForm: PlanNameForm? = null,
    val itemForm: PlanItemForm? = null,
    /** Ficha a abrir (cópia recém-criada): a tela navega e chama [PlanEditorViewModel.onPlanOpened]. */
    val openPlanId: String? = null,
)

/** Editor da ficha: nome, itens e seus parâmetros, ordem, duplicar e arquivar (F2.1–F2.5). */
@HiltViewModel
class PlanEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PlanRepository,
    private val exercises: ExerciseRepository,
) : ViewModel() {

    /** Argumento de [dev.gymtracker.app.core.navigation.PlanEditorRoute]. */
    private val id: String = checkNotNull(savedStateHandle["id"]) { "id da ficha ausente" }

    private val _state = MutableStateFlow(PlanEditorUiState())
    val state: StateFlow<PlanEditorUiState> = _state.asStateFlow()

    init {
        load()
        // Itens adicionados pelo seletor de exercícios: atualiza sem tirar o conteúdo da tela.
        viewModelScope.launch { repository.changes.collect { load(silent = true) } }
    }

    fun load(silent: Boolean = false) {
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            if (_state.value.options == null) {
                exercises.options().onSuccess { options -> _state.update { it.copy(options = options) } }
            }
            repository.get(id).fold(
                onSuccess = ::show,
                onFailure = { error ->
                    if (!silent || _state.value.plan == null) {
                        _state.update { it.copy(loading = false, error = messageFor(error)) }
                    }
                },
            )
        }
    }

    // ---------- nome e descrição ----------

    fun startRename() = _state.update { s -> s.plan?.let { s.copy(nameForm = PlanNameForm.edit(it)) } ?: s }

    fun onNameFormChange(name: String, description: String) = _state.update {
        val form = it.nameForm ?: return@update it
        it.copy(
            nameForm = form.copy(
                name = name,
                description = description,
                nameError = form.nameError.takeIf { name == form.name },
                descriptionError = form.descriptionError.takeIf { description == form.description },
                error = null,
            ),
        )
    }

    fun dismissNameForm() = _state.update { if (it.nameForm?.saving == true) it else it.copy(nameForm = null) }

    fun submitRename() {
        val form = _state.value.nameForm?.validated() ?: return
        if (form.saving) return
        if (form.hasErrors) {
            _state.update { it.copy(nameForm = form) }
            return
        }
        _state.update { it.copy(nameForm = form.copy(saving = true)) }
        viewModelScope.launch {
            repository.update(id, form.toInput()).fold(
                onSuccess = { plan -> show(plan); _state.update { it.copy(nameForm = null) } },
                onFailure = { error -> _state.update { it.copy(nameForm = it.nameForm?.withFailure(error)) } },
            )
        }
    }

    // ---------- itens ----------

    fun openItem(itemId: String) = _state.update { s ->
        s.items.find { it.id == itemId }?.let { s.copy(itemForm = PlanItemForm.from(it)) } ?: s
    }

    fun onItemFieldChange(field: ItemField, value: String) =
        _state.update { it.copy(itemForm = it.itemForm?.edit(field, value)) }

    fun dismissItemForm() = _state.update { if (it.itemForm?.saving == true) it else it.copy(itemForm = null) }

    fun submitItem() {
        val form = _state.value.itemForm ?: return
        if (form.saving) return
        val errors = form.validate()
        if (errors.isNotEmpty()) {
            _state.update { it.copy(itemForm = form.copy(errors = errors)) }
            return
        }
        _state.update { it.copy(itemForm = form.copy(saving = true, error = null)) }
        viewModelScope.launch {
            repository.updateItem(id, form.itemId, form.toInput()).fold(
                onSuccess = { plan -> show(plan); _state.update { it.copy(itemForm = null) } },
                onFailure = { error -> _state.update { it.copy(itemForm = it.itemForm?.withFailure(error)) } },
            )
        }
    }

    /** Remove o item aberto no diálogo. */
    fun removeItem() {
        val form = _state.value.itemForm ?: return
        if (form.saving) return
        _state.update { it.copy(itemForm = form.copy(saving = true, error = null)) }
        viewModelScope.launch {
            repository.removeItem(id, form.itemId).fold(
                onSuccess = { plan ->
                    show(plan)
                    _state.update { it.copy(itemForm = null, message = "${form.exerciseName} removido da ficha") }
                },
                onFailure = { error ->
                    _state.update { it.copy(itemForm = it.itemForm?.copy(saving = false, error = messageFor(error))) }
                },
            )
        }
    }

    // ---------- ordem (F2.4) ----------

    /** Durante o arraste: só muda a ordem local. */
    fun moveItem(fromId: String, toId: String) = _state.update { s ->
        val from = s.items.indexOfFirst { it.id == fromId }
        val to = s.items.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0 || from == to) return@update s
        s.copy(items = s.items.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Ao soltar o item: salva a nova ordem; se falhar, volta para a ordem do servidor. */
    fun commitOrder() {
        val s = _state.value
        val plan = s.plan ?: return
        val order = s.items.map { it.id }
        if (order == plan.items.map { it.id }) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            repository.reorder(id, order).fold(
                onSuccess = { updated -> show(updated); _state.update { it.copy(busy = false) } },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            busy = false,
                            items = it.plan?.items.orEmpty(),
                            message = "Não foi possível salvar a ordem. ${messageFor(error)}",
                        )
                    }
                },
            )
        }
    }

    // ---------- ações da ficha ----------

    fun duplicate() = action { repository.duplicate(id).map { copy -> _state.update { it.copy(openPlanId = copy.id) } } }

    fun archive() = action {
        repository.archive(id).map {
            _state.update { s -> s.copy(plan = s.plan?.copy(active = false), message = "Ficha arquivada") }
        }
    }

    fun restore() = action {
        repository.restore(id).map { plan -> show(plan); _state.update { it.copy(message = "Ficha restaurada") } }
    }

    fun onPlanOpened() = _state.update { it.copy(openPlanId = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun action(block: suspend () -> Result<Unit>) {
        if (_state.value.busy || _state.value.plan == null) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = block()
            _state.update { s -> s.copy(busy = false, message = result.exceptionOrNull()?.let(::messageFor) ?: s.message) }
        }
    }

    private fun show(plan: PlanDetail) =
        _state.update { it.copy(loading = false, error = null, plan = plan, items = plan.items) }
}
