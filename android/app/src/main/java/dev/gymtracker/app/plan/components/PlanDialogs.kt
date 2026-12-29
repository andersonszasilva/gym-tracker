package dev.gymtracker.app.plan.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.gymtracker.app.plan.ItemField
import dev.gymtracker.app.plan.PlanItemForm
import dev.gymtracker.app.plan.PlanNameForm
import dev.gymtracker.app.plan.formatRest

/** Nome e descrição da ficha; serve para criar e para renomear. */
@Composable
fun PlanNameDialog(
    form: PlanNameForm,
    onChange: (name: String, description: String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (form.isEdit) "Editar ficha" else "Nova ficha") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { onChange(it, form.description) },
                    label = { Text("Nome") },
                    placeholder = { Text("Ex.: Treino A") },
                    isError = form.nameError != null,
                    supportingText = form.nameError?.let { { Text(it) } },
                    singleLine = true,
                    enabled = !form.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = form.description,
                    onValueChange = { onChange(form.name, it) },
                    label = { Text("Descrição (opcional)") },
                    placeholder = { Text("Ex.: Peito e tríceps") },
                    isError = form.descriptionError != null,
                    supportingText = form.descriptionError?.let { { Text(it) } },
                    enabled = !form.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !form.saving) {
                if (form.saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (form.isEdit) "Salvar" else "Criar")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !form.saving) { Text("Cancelar") } },
    )
}

/** Séries, faixa de repetições, descanso e observação de um item (F2.3). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanItemDialog(
    form: PlanItemForm,
    editable: Boolean,
    onChange: (ItemField, String) -> Unit,
    onConfirm: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val enabled = editable && !form.saving
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(form.exerciseName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NumberField("Séries", form.sets, form.errors[ItemField.SETS], enabled) { onChange(ItemField.SETS, it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Reps mín.", form.repsMin, form.errors[ItemField.REPS_MIN], enabled, Modifier.weight(1f)) {
                        onChange(ItemField.REPS_MIN, it)
                    }
                    NumberField("Reps máx.", form.repsMax, form.errors[ItemField.REPS_MAX], enabled, Modifier.weight(1f)) {
                        onChange(ItemField.REPS_MAX, it)
                    }
                }
                NumberField("Descanso (segundos)", form.restSeconds, form.errors[ItemField.REST], enabled) {
                    onChange(ItemField.REST, it)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlanItemForm.REST_PRESETS.forEach { seconds ->
                        FilterChip(
                            selected = form.restSeconds == seconds.toString(),
                            onClick = { onChange(ItemField.REST, seconds.toString()) },
                            label = { Text(formatRest(seconds)) },
                            enabled = enabled,
                        )
                    }
                }
                OutlinedTextField(
                    value = form.notes,
                    onValueChange = { onChange(ItemField.NOTES, it) },
                    label = { Text("Observação (opcional)") },
                    isError = ItemField.NOTES in form.errors,
                    supportingText = form.errors[ItemField.NOTES]?.let { { Text(it) } },
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (editable) {
                    TextButton(
                        onClick = onRemove,
                        enabled = enabled,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Remover da ficha") }
                }
            }
        },
        confirmButton = {
            if (editable) {
                TextButton(onClick = onConfirm, enabled = enabled) {
                    if (form.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Salvar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !form.saving) { Text(if (editable) "Cancelar" else "Fechar") }
        },
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    error: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}
