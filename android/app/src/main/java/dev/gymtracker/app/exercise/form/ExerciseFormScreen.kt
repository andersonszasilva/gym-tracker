package dev.gymtracker.app.exercise.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.Option
import dev.gymtracker.app.exercise.components.OptionDropdownField
import dev.gymtracker.app.exercise.form.ExerciseFormViewModel.Companion.DESCRIPTION_MAX
import dev.gymtracker.app.exercise.form.ExerciseFormViewModel.Companion.INSTRUCTIONS_MAX
import dev.gymtracker.app.exercise.form.ExerciseFormViewModel.Companion.NAME_MAX

@Composable
fun ExerciseFormScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: ExerciseFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    ExerciseFormContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::load,
        onNameChange = viewModel::onNameChange,
        onMuscleGroupChange = viewModel::onMuscleGroupChange,
        onEquipmentChange = viewModel::onEquipmentChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onInstructionsChange = viewModel::onInstructionsChange,
        onSave = viewModel::save,
    )
}

@Composable
private fun ExerciseFormContent(
    state: ExerciseFormUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onNameChange: (String) -> Unit,
    onMuscleGroupChange: (String) -> Unit,
    onEquipmentChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onInstructionsChange: (String) -> Unit,
    onSave: () -> Unit,
) {
    ScreenScaffold(
        title = if (state.isEdit) "Editar exercício" else "Novo exercício",
        onBack = onBack,
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        val options = state.options
        when {
            state.loading -> LoadingState(contentModifier)
            state.loadError != null || options == null ->
                ErrorState(state.loadError ?: "Não foi possível carregar o formulário.", onRetry, contentModifier)
            else -> Column(
                modifier = contentModifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val enabled = !state.saving
                val errors = state.fieldErrors
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text("Nome") },
                    isError = ExerciseField.NAME in errors,
                    supportingText = { FieldSupport(errors[ExerciseField.NAME], state.name.length, NAME_MAX) },
                    singleLine = true,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OptionDropdownField(
                    label = "Grupo muscular",
                    selected = state.muscleGroup,
                    options = options.muscleGroups,
                    onSelect = onMuscleGroupChange,
                    error = errors[ExerciseField.MUSCLE_GROUP],
                    enabled = enabled,
                )
                OptionDropdownField(
                    label = "Equipamento",
                    selected = state.equipment,
                    options = options.equipment,
                    onSelect = onEquipmentChange,
                    error = errors[ExerciseField.EQUIPMENT],
                    enabled = enabled,
                )
                OutlinedTextField(
                    value = state.description,
                    onValueChange = onDescriptionChange,
                    label = { Text("Descrição (opcional)") },
                    isError = ExerciseField.DESCRIPTION in errors,
                    supportingText = {
                        FieldSupport(errors[ExerciseField.DESCRIPTION], state.description.length, DESCRIPTION_MAX)
                    },
                    minLines = 2,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.instructions,
                    onValueChange = onInstructionsChange,
                    label = { Text("Instruções (opcional)") },
                    isError = ExerciseField.INSTRUCTIONS in errors,
                    supportingText = {
                        FieldSupport(errors[ExerciseField.INSTRUCTIONS], state.instructions.length, INSTRUCTIONS_MAX)
                    },
                    minLines = 3,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                state.saveError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onSave, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    if (state.saving) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Salvar")
                    }
                }
            }
        }
    }
}

/** Erro do campo, ou o contador de caracteres quando o texto se aproxima do limite. */
@Composable
private fun FieldSupport(error: String?, length: Int, max: Int) {
    when {
        error != null -> Text(error)
        length > max * 0.8 -> Text("$length / $max")
    }
}

@Preview(showBackground = true)
@Composable
private fun ExerciseFormPreview() {
    GymTrackerTheme(dynamicColor = false) {
        ExerciseFormContent(
            state = ExerciseFormUiState(
                isEdit = false,
                loading = false,
                options = ExerciseOptions(listOf(Option("PEITO", "Peito")), listOf(Option("BARRA", "Barra"))),
                name = "Supino reto",
                muscleGroup = "PEITO",
                fieldErrors = mapOf(
                    ExerciseField.NAME to "Já existe um exercício chamado 'Supino reto'",
                    ExerciseField.EQUIPMENT to "Escolha o equipamento.",
                ),
            ),
            onBack = {},
            onRetry = {},
            onNameChange = {},
            onMuscleGroupChange = {},
            onEquipmentChange = {},
            onDescriptionChange = {},
            onInstructionsChange = {},
            onSave = {},
        )
    }
}
