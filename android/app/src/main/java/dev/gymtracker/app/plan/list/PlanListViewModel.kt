package dev.gymtracker.app.plan.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.ExerciseRepository
import dev.gymtracker.app.plan.PlanNameForm
import dev.gymtracker.app.plan.PlanRepository
import dev.gymtracker.app.plan.PlanSummary
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanListUiState(
    val archived: Boolean = false,
    val loading: Boolean = true,
    val plans: List<PlanSummary> = emptyList(),
    val error: String? = null,
    /** Rótulos dos grupos musculares. */
    val options: ExerciseOptions? = null,
    /** Diálogo "Nova ficha" aberto. */
    val createForm: PlanNameForm? = null,
    /** Ficha recém-criada: a tela abre o editor e chama [PlanListViewModel.onPlanOpened]. */
    val openPlanId: String? = null,
)

/** Lista de fichas (F2.1). */
@HiltViewModel
class PlanListViewModel @Inject constructor(
    private val repository: PlanRepository,
    private val exercises: ExerciseRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PlanListUiState())
    val state: StateFlow<PlanListUiState> = _state.asStateFlow()

    private val archived = MutableStateFlow(false)
    private val reloads = MutableStateFlow(0)

    init {
        viewModelScope.launch { repository.changes.collect { reload() } }
        viewModelScope.launch {
            combine(archived, reloads) { archived, _ -> archived }.collectLatest(::load)
        }
    }

    fun onArchivedChange(value: Boolean) {
        _state.update { it.copy(archived = value) }
        archived.value = value
    }

    fun reload() = reloads.update { it + 1 }

    fun startCreate() = _state.update { it.copy(createForm = PlanNameForm()) }

    fun onCreateFormChange(name: String, description: String) = _state.update {
        val form = it.createForm ?: return@update it
        it.copy(
            createForm = form.copy(
                name = name,
                description = description,
                nameError = form.nameError.takeIf { name == form.name },
                descriptionError = form.descriptionError.takeIf { description == form.description },
                error = null,
            ),
        )
    }

    fun dismissCreate() = _state.update { if (it.createForm?.saving == true) it else it.copy(createForm = null) }

    fun submitCreate() {
        val form = _state.value.createForm?.validated() ?: return
        if (form.saving) return
        if (form.hasErrors) {
            _state.update { it.copy(createForm = form) }
            return
        }
        _state.update { it.copy(createForm = form.copy(saving = true)) }
        viewModelScope.launch {
            repository.create(form.toInput()).fold(
                onSuccess = { plan -> _state.update { it.copy(createForm = null, openPlanId = plan.id) } },
                onFailure = { error -> _state.update { it.copy(createForm = it.createForm?.withFailure(error)) } },
            )
        }
    }

    fun onPlanOpened() = _state.update { it.copy(openPlanId = null) }

    private suspend fun load(archived: Boolean) {
        _state.update { it.copy(loading = true, error = null) }
        if (_state.value.options == null) {
            exercises.options().onSuccess { options -> _state.update { it.copy(options = options) } }
        }
        repository.list(archived).fold(
            onSuccess = { plans -> _state.update { it.copy(loading = false, plans = plans) } },
            onFailure = { error -> _state.update { it.copy(loading = false, plans = emptyList(), error = messageFor(error)) } },
        )
    }
}
