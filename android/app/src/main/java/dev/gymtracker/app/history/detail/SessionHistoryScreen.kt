package dev.gymtracker.app.history.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.R
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.history.ExerciseComparison
import dev.gymtracker.app.history.ExerciseMetrics
import dev.gymtracker.app.history.SessionComparison
import dev.gymtracker.app.plan.ExerciseRef
import dev.gymtracker.app.workout.SessionDetail
import dev.gymtracker.app.workout.SessionEntry
import dev.gymtracker.app.workout.SetEntry
import dev.gymtracker.app.workout.components.SetDialog
import dev.gymtracker.app.workout.formatDeltaKg
import dev.gymtracker.app.workout.formatKg
import dev.gymtracker.app.workout.formatLongDate
import dev.gymtracker.app.workout.formatShortDate
import dev.gymtracker.app.workout.summaryLine

@Composable
fun SessionHistoryScreen(
    onBack: () -> Unit,
    onOpenExercise: (exerciseId: String, name: String) -> Unit,
    viewModel: SessionHistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    ScreenScaffold(title = state.session?.title ?: "Treino", onBack = onBack, snackbarHostState = snackbar) { padding ->
        val modifier = Modifier.padding(padding)
        val session = state.session
        when {
            session == null && state.loading -> LoadingState(modifier)
            session == null -> ErrorState(state.error ?: "Treino não encontrado.", viewModel::load, modifier)
            else -> SessionHistoryContent(
                session = session,
                comparison = state.comparison,
                onOpenExercise = onOpenExercise,
                onOpenSet = viewModel::openSet,
                modifier = modifier,
            )
        }
    }
    state.setForm?.let { form ->
        SetDialog(
            form = form,
            onChange = viewModel::onSetFormChange,
            onConfirm = viewModel::submitSet,
            onRemove = viewModel::removeSet,
            onDismiss = viewModel::dismissSetForm,
        )
    }
}

@Composable
private fun SessionHistoryContent(
    session: SessionDetail,
    comparison: SessionComparison?,
    onOpenExercise: (String, String) -> Unit,
    onOpenSet: (entryId: String, setId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatLongDate(session.startedAt), style = MaterialTheme.typography.bodyMedium)
                Text(
                    summaryLine(session.durationSeconds ?: 0, session.setCount(), session.volumeKg),
                    style = MaterialTheme.typography.titleMedium,
                )
                session.notes?.takeIf { it.isNotBlank() }?.let {
                    Text("Anotação: $it", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                comparison?.let { ComparisonSummary(it) }
            }
        }
        items(session.exercises, key = SessionEntry::id) { entry ->
            EntryCard(
                entry = entry,
                comparison = comparison?.takeIf { it.previousSessionId != null }?.forExercise(entry.exercise.id),
                onOpenExercise = { onOpenExercise(entry.exercise.id, entry.exercise.name) },
                onOpenSet = { setId -> onOpenSet(entry.id, setId) },
            )
        }
        comparison?.missing?.takeIf { it.isNotEmpty() }?.let { missing ->
            item {
                Text(
                    "Feitos no treino anterior e não neste: " + missing.joinToString(", ", transform = ExerciseRef::name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Text(
                "Toque numa série para corrigir. Toque no exercício para ver a evolução.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Séries válidas (sem aquecimento), como no histórico. */
private fun SessionDetail.setCount(): Int = exercises.sumOf { e -> e.sets.count { !it.warmup } }

@Composable
private fun ComparisonSummary(comparison: SessionComparison) {
    val previousAt = comparison.previousFinishedAt
    val delta = comparison.volumeDeltaKg
    val text = if (previousAt == null || delta == null) {
        "Sem treino anterior da mesma ficha para comparar."
    } else {
        "Volume ${formatDeltaKg(delta)} em relação ao treino de ${formatShortDate(previousAt)}"
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun EntryCard(
    entry: SessionEntry,
    comparison: ExerciseComparison?,
    onOpenExercise: () -> Unit,
    onOpenSet: (setId: String) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpenExercise).padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(entry.exercise.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Volume ${formatKg(entry.volumeKg)} kg",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(painterResource(R.drawable.ic_history), contentDescription = "Evolução de ${entry.exercise.name}")
            }
            comparison?.let { DeltaLine(it) }
            entry.notes?.takeIf { it.isNotBlank() }?.let {
                Text(
                    "Anotação: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }
            entry.sets.forEach { set -> SetRow(set) { onOpenSet(set.id) } }
        }
    }
}

/** "vs. anterior: carga +2,5 kg · volume +57,5 kg", ou aviso se o exercício não estava no anterior. */
@Composable
private fun DeltaLine(comparison: ExerciseComparison) {
    val previous: ExerciseMetrics? = comparison.previous
    val text = if (previous == null) {
        "Não estava no treino anterior"
    } else {
        listOfNotNull(
            comparison.maxWeightDeltaKg?.let { "carga ${formatDeltaKg(it)}" },
            comparison.volumeDeltaKg?.let { "volume ${formatDeltaKg(it)}" },
        ).joinToString(" · ", prefix = "vs. anterior: ")
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
    )
}

@Composable
private fun SetRow(set: SetEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${set.setNumber}", modifier = Modifier.width(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            if (set.weightKg == 0.0) "${set.reps} reps" else "${formatKg(set.weightKg)} kg × ${set.reps}",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (set.warmup) {
            Text("aquecimento", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SessionHistoryPreview() {
    val bench = ExerciseRef("e1", "Supino reto", "PEITO", "BARRA")
    val session = SessionDetail(
        "s1", "p1", "A", "FINISHED", "2026-12-28T21:00:00Z", "2026-12-28T22:02:00Z", 3720, volumeKg = 1440.0,
        exercises = listOf(
            SessionEntry("x1", 1, bench, restSeconds = 120, volumeKg = 1440.0,
                sets = listOf(SetEntry("a", 1, 40.0, 12, warmup = true), SetEntry("b", 2, 90.0, 8), SetEntry("c", 3, 90.0, 8))),
        ),
    )
    val comparison = SessionComparison(
        "s1", "s0", "2026-12-21T22:00:00Z", 1440.0, 1400.0, 40.0,
        exercises = listOf(ExerciseComparison(bench, ExerciseMetrics(90.0, 1440.0, 2, 16), ExerciseMetrics(87.5, 1400.0, 2, 16), 2.5, 40.0)),
    )
    GymTrackerTheme(dynamicColor = false) {
        SessionHistoryContent(session, comparison, { _, _ -> }, { _, _ -> })
    }
}
