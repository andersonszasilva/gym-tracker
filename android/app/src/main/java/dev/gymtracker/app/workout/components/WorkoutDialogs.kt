package dev.gymtracker.app.workout.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.gymtracker.app.R
import dev.gymtracker.app.workout.EntryForm
import dev.gymtracker.app.workout.NotesForm
import dev.gymtracker.app.workout.SessionDetail
import dev.gymtracker.app.workout.SetDraft
import dev.gymtracker.app.workout.SetForm
import dev.gymtracker.app.workout.WorkoutConfirm
import dev.gymtracker.app.workout.summaryLine
import java.time.Duration
import java.time.Instant

@Composable
private fun SaveButton(label: String, saving: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = !saving) {
        if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(label)
    }
}

/** Corrige ou remove uma série registrada. */
@Composable
fun SetDialog(
    form: SetForm,
    onChange: (SetDraft) -> Unit,
    onConfirm: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val draft = form.draft
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${form.exerciseName} — série ${form.setNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.weight,
                        onValueChange = { onChange(draft.copy(weight = it)) },
                        label = { Text("Carga (kg)") },
                        isError = draft.weightError != null,
                        supportingText = draft.weightError?.let { { Text(it) } },
                        singleLine = true,
                        enabled = !form.saving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = draft.reps,
                        onValueChange = { onChange(draft.copy(reps = it)) },
                        label = { Text("Reps") },
                        isError = draft.repsError != null,
                        supportingText = draft.repsError?.let { { Text(it) } },
                        singleLine = true,
                        enabled = !form.saving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                FilterChip(
                    selected = draft.warmup,
                    onClick = { onChange(draft.copy(warmup = !draft.warmup)) },
                    label = { Text("Aquecimento") },
                    enabled = !form.saving,
                )
                form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { SaveButton("Salvar", form.saving, onConfirm) },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onRemove,
                    enabled = !form.saving,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Remover") }
                TextButton(onClick = onDismiss, enabled = !form.saving) { Text("Cancelar") }
            }
        },
    )
}

/** Descanso e anotação do exercício, mais trocar ou remover (F3.4). */
@Composable
fun EntryDialog(
    form: EntryForm,
    onChange: (rest: String, notes: String) -> Unit,
    onConfirm: () -> Unit,
    onSwap: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(form.exerciseName) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                OutlinedTextField(
                    value = form.rest,
                    onValueChange = { onChange(it, form.notes) },
                    label = { Text("Descanso (segundos)") },
                    isError = form.restError != null,
                    supportingText = form.restError?.let { { Text(it) } },
                    singleLine = true,
                    enabled = !form.saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = form.notes,
                    onValueChange = { onChange(form.rest, it) },
                    label = { Text("Anotação") },
                    placeholder = { Text("Ex.: banco no 3, cotovelo incomodou") },
                    isError = form.notesError != null,
                    supportingText = form.notesError?.let { { Text(it) } },
                    enabled = !form.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row {
                    TextButton(onClick = onSwap, enabled = !form.saving && !form.hasSets) {
                        Icon(painterResource(R.drawable.ic_swap), contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Trocar")
                    }
                    TextButton(
                        onClick = onRemove,
                        enabled = !form.saving,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Remover")
                    }
                }
                if (form.hasSets) {
                    Text(
                        "Com séries registradas não dá para trocar o exercício; remova as séries ou adicione outro.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { SaveButton("Salvar", form.saving, onConfirm) },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !form.saving) { Text("Cancelar") } },
    )
}

/** Anotação geral do treino. */
@Composable
fun NotesDialog(form: NotesForm, onChange: (String) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Anotação do treino") },
        text = {
            Column {
                OutlinedTextField(
                    value = form.notes,
                    onValueChange = onChange,
                    placeholder = { Text("Ex.: dormi mal, academia cheia") },
                    enabled = !form.saving,
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                form.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { SaveButton("Salvar", form.saving, onConfirm) },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !form.saving) { Text("Cancelar") } },
    )
}

/** Confirmação de finalizar (com resumo), cancelar ou remover exercício. */
@Composable
fun ConfirmDialog(
    confirm: WorkoutConfirm,
    session: SessionDetail,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, message, action) = when (confirm) {
        WorkoutConfirm.Finish -> {
            val elapsed = runCatching { Duration.between(Instant.parse(session.startedAt), Instant.now()).seconds }
                .getOrDefault(0)
            val warning = if (session.setCount == 0) "\n\nNenhuma série registrada: não dá para finalizar um treino vazio — cancele se for o caso." else ""
            Triple("Finalizar treino?", summaryLine(elapsed, session.setCount, session.volumeKg) + warning, "Finalizar")
        }
        WorkoutConfirm.Cancel -> Triple(
            "Cancelar treino?",
            "O treino é descartado e não entra no histórico nem nos recordes.",
            "Cancelar treino",
        )
        is WorkoutConfirm.RemoveEntry -> Triple(
            "Remover ${confirm.exerciseName}?",
            "O exercício sai do treino junto com as séries registradas.",
            "Remover",
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            val danger = confirm !is WorkoutConfirm.Finish
            TextButton(
                onClick = onConfirm,
                enabled = !busy && !(confirm is WorkoutConfirm.Finish && session.setCount == 0),
                colors = if (danger) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.textButtonColors(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(action)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Voltar") } },
    )
}
