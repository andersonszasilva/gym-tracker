package dev.gymtracker.app.exercise.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.R
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.exercise.Exercise
import dev.gymtracker.app.exercise.ExerciseOptions
import dev.gymtracker.app.exercise.components.ArchivedBadge

@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    onEdit: (id: String) -> Unit,
    onOpenProgress: (id: String, name: String) -> Unit,
    viewModel: ExerciseDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.actionError) {
        state.actionError?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissActionError()
        }
    }
    ExerciseDetailContent(
        state = state,
        snackbar = snackbar,
        onBack = onBack,
        onEdit = onEdit,
        onOpenProgress = onOpenProgress,
        onRetry = viewModel::load,
        onArchive = viewModel::archive,
        onRestore = viewModel::restore,
    )
}

@Composable
private fun ExerciseDetailContent(
    state: ExerciseDetailUiState,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onOpenProgress: (String, String) -> Unit,
    onRetry: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
) {
    var confirmArchive by rememberSaveable { mutableStateOf(false) }
    val exercise = state.exercise

    ScreenScaffold(
        title = "Exercício",
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            if (exercise != null && exercise.active) {
                IconButton(onClick = { onEdit(exercise.id) }) {
                    Icon(painterResource(R.drawable.ic_edit), contentDescription = "Editar")
                }
            }
        },
    ) { padding ->
        val contentModifier = Modifier.padding(padding)
        when {
            exercise == null && state.loading -> LoadingState(contentModifier)
            exercise == null -> ErrorState(state.error ?: "Exercício não encontrado.", onRetry, contentModifier)
            else -> ExerciseDetails(
                exercise = exercise,
                options = state.options,
                busy = state.busy,
                onArchive = { confirmArchive = true },
                onRestore = onRestore,
                onOpenProgress = { onOpenProgress(exercise.id, exercise.name) },
                modifier = contentModifier,
            )
        }
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Arquivar exercício?") },
            text = {
                Text("Ele sai do catálogo e das novas fichas, mas continua no histórico. Você pode restaurá-lo depois.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmArchive = false
                    onArchive()
                }) { Text("Arquivar") }
            },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ExerciseDetails(
    exercise: Exercise,
    options: ExerciseOptions?,
    busy: Boolean,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onOpenProgress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(exercise.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f, fill = false))
            if (!exercise.active) ArchivedBadge()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = {},
                label = { Text(options?.muscleGroupLabel(exercise.muscleGroup) ?: exercise.muscleGroup) },
            )
            AssistChip(
                onClick = {},
                label = { Text(options?.equipmentLabel(exercise.equipment) ?: exercise.equipment) },
            )
        }
        Section("Descrição", exercise.description, "Sem descrição.")
        Section("Instruções", exercise.instructions, "Sem instruções.")
        OutlinedButton(onClick = onOpenProgress, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_history), contentDescription = null, modifier = Modifier.size(18.dp))
            Text("Ver histórico e evolução", modifier = Modifier.padding(start = 8.dp))
        }

        if (exercise.active) {
            OutlinedButton(
                onClick = onArchive,
                enabled = !busy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ActionLabel(busy, R.drawable.ic_archive, "Arquivar")
            }
        } else {
            Text(
                "Arquivado: não aparece no catálogo nem pode ser usado em novas fichas.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRestore, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                ActionLabel(busy, R.drawable.ic_unarchive, "Restaurar")
            }
        }
    }
}

@Composable
private fun ActionLabel(busy: Boolean, icon: Int, text: String) {
    if (busy) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
    } else {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
    }
    Text(text, modifier = Modifier.padding(start = 8.dp))
}

@Composable
private fun Section(title: String, text: String?, emptyText: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            text ?: emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = if (text == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ExerciseDetailPreview() {
    GymTrackerTheme(dynamicColor = false) {
        ExerciseDetailContent(
            state = ExerciseDetailUiState(
                loading = false,
                exercise = Exercise(
                    id = "1",
                    name = "Supino reto",
                    muscleGroup = "PEITO",
                    equipment = "BARRA",
                    description = "Exercício básico de empurrar para peitoral.",
                    instructions = "Deite no banco, desça a barra até o peito e empurre.",
                ),
            ),
            snackbar = SnackbarHostState(),
            onBack = {},
            onEdit = {},
            onOpenProgress = { _, _ -> },
            onRetry = {},
            onArchive = {},
            onRestore = {},
        )
    }
}
