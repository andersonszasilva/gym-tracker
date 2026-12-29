package dev.gymtracker.app.workout.picker

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.workout.SessionRepository
import dev.gymtracker.app.workout.UpdateEntryInput
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SessionPickerUiState(
    /** Trocando um exercício (um toque escolhe e fecha) em vez de adicionar vários. */
    val replacing: Boolean = false,
    val adding: Set<String> = emptySet(),
    val added: Map<String, Int> = emptyMap(),
    val message: String? = null,
    /** Troca concluída: a tela fecha. */
    val done: Boolean = false,
)

/** Adiciona exercícios ao treino em andamento (F3.4) ou troca o de um item (`entryId`). */
@HiltViewModel
class SessionPickerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: SessionRepository,
) : ViewModel() {

    /** Argumentos de [dev.gymtracker.app.core.navigation.SessionPickerRoute]. */
    private val sessionId: String = checkNotNull(savedStateHandle["sessionId"]) { "id do treino ausente" }
    private val entryId: String? = savedStateHandle["entryId"]

    private val _state = MutableStateFlow(SessionPickerUiState(replacing = entryId != null))
    val state: StateFlow<SessionPickerUiState> = _state.asStateFlow()

    fun pick(exercise: Exercise) {
        val s = _state.value
        if (exercise.id in s.adding || (s.replacing && s.adding.isNotEmpty())) return
        _state.update { it.copy(adding = it.adding + exercise.id) }
        viewModelScope.launch {
            val result = if (entryId != null) {
                repository.updateEntry(sessionId, entryId, UpdateEntryInput(exerciseId = exercise.id))
            } else {
                repository.addExercise(sessionId, exercise.id)
            }
            result.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            adding = it.adding - exercise.id,
                            added = it.added + (exercise.id to (it.added[exercise.id] ?: 0) + 1),
                            message = if (it.replacing) null else "${exercise.name} adicionado ao treino",
                            done = it.replacing,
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
