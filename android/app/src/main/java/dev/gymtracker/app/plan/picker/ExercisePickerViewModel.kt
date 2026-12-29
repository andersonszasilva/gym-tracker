package dev.gymtracker.app.plan.picker

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.plan.PlanItemInput
import dev.gymtracker.app.plan.PlanRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExercisePickerUiState(
    /** Exercícios sendo adicionados agora (toques repetidos são ignorados). */
    val adding: Set<String> = emptySet(),
    /** Quantas vezes cada exercício foi adicionado nesta visita ao seletor. */
    val added: Map<String, Int> = emptyMap(),
    val message: String? = null,
)

/**
 * Adiciona exercícios do catálogo à ficha (F2.2) com parâmetros padrão; o seletor fica aberto
 * para adicionar vários seguidos. A busca e os filtros vêm do ExerciseListViewModel.
 */
@HiltViewModel
class ExercisePickerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PlanRepository,
) : ViewModel() {

    /** Argumento de [dev.gymtracker.app.core.navigation.ExercisePickerRoute]. */
    private val planId: String = checkNotNull(savedStateHandle["planId"]) { "id da ficha ausente" }

    private val _state = MutableStateFlow(ExercisePickerUiState())
    val state: StateFlow<ExercisePickerUiState> = _state.asStateFlow()

    fun add(exercise: Exercise) {
        if (exercise.id in _state.value.adding) return
        _state.update { it.copy(adding = it.adding + exercise.id) }
        viewModelScope.launch {
            repository.addItem(planId, PlanItemInput.defaults(exercise.id)).fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            adding = it.adding - exercise.id,
                            added = it.added + (exercise.id to (it.added[exercise.id] ?: 0) + 1),
                            message = "${exercise.name} adicionado à ficha",
                        )
                    }
                },
                onFailure = { error ->
                    _state.update { it.copy(adding = it.adding - exercise.id, message = messageFor(error)) }
                },
            )
        }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }
}
