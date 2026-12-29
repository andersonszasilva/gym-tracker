package dev.gymtracker.app.exercise.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gymtracker.app.core.network.ApiError
import dev.gymtracker.app.core.network.messageFor
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.ExerciseInput
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.ExerciseRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Campos do formulário; os nomes são os mesmos da API, para casar com os erros por campo. */
enum class ExerciseField(val apiName: String) {
    NAME("name"),
    MUSCLE_GROUP("muscleGroup"),
    EQUIPMENT("equipment"),
    DESCRIPTION("description"),
    INSTRUCTIONS("instructions"),
}

data class ExerciseFormUiState(
    val isEdit: Boolean,
    /** Carregando o exercício (edição) e as opções. */
    val loading: Boolean = true,
    val loadError: String? = null,
    val options: ExerciseOptions? = null,
    val name: String = "",
    val muscleGroup: String? = null,
    val equipment: String? = null,
    val description: String = "",
    val instructions: String = "",
    val fieldErrors: Map<ExerciseField, String> = emptyMap(),
    val saving: Boolean = false,
    /** Erro que não pertence a um campo (rede, servidor). */
    val saveError: String? = null,
    /** Exercício salvo: a tela volta. */
    val saved: Boolean = false,
)

/** Criação e edição de exercício (F1.1 e F1.2). */
@HiltViewModel
class ExerciseFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ExerciseRepository,
) : ViewModel() {

    /** Argumento opcional de [dev.gymtracker.app.core.navigation.ExerciseFormRoute]: nulo = novo. */
    private val id: String? = savedStateHandle["id"]

    private val _state = MutableStateFlow(ExerciseFormUiState(isEdit = id != null))
    val state: StateFlow<ExerciseFormUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            val options = repository.options().getOrElse { error ->
                _state.update { it.copy(loading = false, loadError = messageFor(error)) }
                return@launch
            }
            val exercise = id?.let {
                repository.get(it).getOrElse { error ->
                    _state.update { s -> s.copy(loading = false, loadError = messageFor(error)) }
                    return@launch
                }
            }
            _state.update { s -> (exercise?.let(s::filledWith) ?: s).copy(loading = false, options = options) }
        }
    }

    fun onNameChange(value: String) = edit(ExerciseField.NAME) { copy(name = value) }
    fun onMuscleGroupChange(code: String) = edit(ExerciseField.MUSCLE_GROUP) { copy(muscleGroup = code) }
    fun onEquipmentChange(code: String) = edit(ExerciseField.EQUIPMENT) { copy(equipment = code) }
    fun onDescriptionChange(value: String) = edit(ExerciseField.DESCRIPTION) { copy(description = value) }
    fun onInstructionsChange(value: String) = edit(ExerciseField.INSTRUCTIONS) { copy(instructions = value) }

    fun save() {
        val s = _state.value
        if (s.loading || s.saving || s.saved) return
        val errors = validate(s)
        if (errors.isNotEmpty()) {
            _state.update { it.copy(fieldErrors = errors, saveError = null) }
            return
        }
        val input = ExerciseInput(
            name = s.name.trim(),
            muscleGroup = s.muscleGroup!!,
            equipment = s.equipment!!,
            description = s.description.trim().ifEmpty { null },
            instructions = s.instructions.trim().ifEmpty { null },
        )
        _state.update { it.copy(saving = true, saveError = null, fieldErrors = emptyMap()) }
        viewModelScope.launch {
            val result = if (id == null) repository.create(input) else repository.update(id, input)
            result.fold(
                onSuccess = { _state.update { it.copy(saving = false, saved = true) } },
                onFailure = { error -> _state.update { it.copy(saving = false).withSaveFailure(error) } },
            )
        }
    }

    private fun edit(field: ExerciseField, change: ExerciseFormUiState.() -> ExerciseFormUiState) =
        _state.update { it.change().copy(fieldErrors = it.fieldErrors - field) }

    companion object {
        const val NAME_MAX = 120
        const val DESCRIPTION_MAX = 2000
        const val INSTRUCTIONS_MAX = 4000

        /** As mesmas regras da API, para avisar antes de enviar. */
        fun validate(s: ExerciseFormUiState): Map<ExerciseField, String> = buildMap {
            val name = s.name.trim()
            when {
                name.isEmpty() -> put(ExerciseField.NAME, "Informe o nome.")
                name.length > NAME_MAX -> put(ExerciseField.NAME, "Use no máximo $NAME_MAX caracteres.")
            }
            if (s.muscleGroup == null) put(ExerciseField.MUSCLE_GROUP, "Escolha o grupo muscular.")
            if (s.equipment == null) put(ExerciseField.EQUIPMENT, "Escolha o equipamento.")
            if (s.description.trim().length > DESCRIPTION_MAX) {
                put(ExerciseField.DESCRIPTION, "Use no máximo $DESCRIPTION_MAX caracteres.")
            }
            if (s.instructions.trim().length > INSTRUCTIONS_MAX) {
                put(ExerciseField.INSTRUCTIONS, "Use no máximo $INSTRUCTIONS_MAX caracteres.")
            }
        }
    }
}

private fun ExerciseFormUiState.filledWith(e: Exercise) = copy(
    name = e.name,
    muscleGroup = e.muscleGroup,
    equipment = e.equipment,
    description = e.description.orEmpty(),
    instructions = e.instructions.orEmpty(),
)

/** Distribui o erro da API: por campo (400), conflito de nome (409) ou mensagem geral. */
private fun ExerciseFormUiState.withSaveFailure(error: Throwable): ExerciseFormUiState {
    val problem = (error as? ApiError.Http)?.problem
    if (problem?.code == NAME_TAKEN) {
        return copy(fieldErrors = mapOf(ExerciseField.NAME to (problem.detail ?: "Já existe um exercício com esse nome.")))
    }
    val byField = problem?.errors.orEmpty().mapNotNull { (name, message) ->
        ExerciseField.entries.find { it.apiName == name }?.let { it to message }
    }.toMap()
    if (byField.isNotEmpty()) return copy(fieldErrors = byField)
    return copy(saveError = messageFor(error))
}

private const val NAME_TAKEN = "exercise-name-taken"
