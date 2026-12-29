package dev.gymtracker.app.exercise.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.ExerciseRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExerciseDetailUiState(
    val loading: Boolean = true,
    val exercise: Exercise? = null,
    val options: ExerciseOptions? = null,
    /** Falha ao carregar: a tela inteira mostra o erro. */
    val error: String? = null,
    /** Arquivando ou restaurando. */
    val busy: Boolean = false,
    /** Falha ao arquivar ou restaurar: aparece em snackbar. */
    val actionError: String? = null,
)

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ExerciseRepository,
) : ViewModel() {

    /** Argumento de [dev.gymtracker.app.core.navigation.ExerciseDetailRoute]. */
    private val id: String = checkNotNull(savedStateHandle["id"]) { "id do exercício ausente" }

    private val _state = MutableStateFlow(ExerciseDetailUiState())
    val state: StateFlow<ExerciseDetailUiState> = _state.asStateFlow()

    init {
        load()
        // Volta da edição: atualiza sem tirar o conteúdo da tela.
        viewModelScope.launch { repository.changes.collect { load(silent = true) } }
    }

    fun load(silent: Boolean = false) {
        if (!silent) _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            if (_state.value.options == null) {
                repository.options().onSuccess { options -> _state.update { it.copy(options = options) } }
            }
            repository.get(id).fold(
                onSuccess = { exercise -> _state.update { it.copy(loading = false, exercise = exercise, error = null) } },
                onFailure = { error ->
                    // Numa recarga silenciosa mantém o que já está na tela.
                    if (!silent || _state.value.exercise == null) {
                        _state.update { it.copy(loading = false, error = messageFor(error)) }
                    }
                },
            )
        }
    }

    fun archive() = runAction {
        repository.archive(id).map { _state.value.exercise!!.copy(active = false) }
    }

    fun restore() = runAction { repository.restore(id) }

    fun dismissActionError() = _state.update { it.copy(actionError = null) }

    private fun runAction(action: suspend () -> Result<Exercise>) {
        if (_state.value.busy || _state.value.exercise == null) return
        _state.update { it.copy(busy = true, actionError = null) }
        viewModelScope.launch {
            action().fold(
                onSuccess = { exercise -> _state.update { it.copy(busy = false, exercise = exercise) } },
                onFailure = { error -> _state.update { it.copy(busy = false, actionError = messageFor(error)) } },
            )
        }
    }
}
