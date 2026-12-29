package dev.gymtracker.app.history.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.history.ExerciseHistoryPoint
import dev.gymtracker.app.history.ExerciseRecords
import dev.gymtracker.app.history.RecordMark
import dev.gymtracker.app.workout.PreviousSet
import dev.gymtracker.app.workout.formatKg
import dev.gymtracker.app.workout.formatLongDate
import dev.gymtracker.app.workout.formatSet
import dev.gymtracker.app.workout.formatShortDate

@Composable
fun ExerciseProgressScreen(
    onBack: () -> Unit,
    onOpenSession: (id: String) -> Unit,
    viewModel: ExerciseProgressViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ExerciseProgressContent(state, onBack, onOpenSession, viewModel::onPeriodChange, viewModel::retry)
}

@Composable
private fun ExerciseProgressContent(
    state: ExerciseProgressUiState,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
    onPeriodChange: (ProgressPeriod) -> Unit,
    onRetry: () -> Unit,
) {
    ScreenScaffold(title = state.name.ifBlank { "Evolução" }, onBack = onBack) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading && state.points.isEmpty() && state.records == null -> LoadingState()
                state.error != null -> ErrorState(state.error, onRetry)
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    item { RecordsCard(state.records, onOpenSession) }
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProgressPeriod.entries.forEach { period ->
                                FilterChip(
                                    selected = state.period == period,
                                    onClick = { onPeriodChange(period) },
                                    label = { Text(period.label) },
                                )
                            }
                        }
                    }
                    item {
                        if (state.points.isEmpty()) {
                            Text(
                                "Nenhum treino com este exercício no período.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        } else {
                            ProgressChart(state.points, Modifier.padding(16.dp))
                        }
                    }
                    if (state.points.isNotEmpty()) {
                        item {
                            Text(
                                "Treinos (${state.points.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                    // Tabela dos dados do gráfico, do mais recente para o mais antigo.
                    items(state.points.asReversed(), key = ExerciseHistoryPoint::sessionId) { point ->
                        PointRow(point) { onOpenSession(point.sessionId) }
                        HorizontalDivider()
                    }
                }
            }
            if (state.loading && (state.points.isNotEmpty() || state.records != null)) {
                LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }
    }
}

@Composable
private fun RecordsCard(records: ExerciseRecords?, onOpenSession: (String) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Recordes pessoais", style = MaterialTheme.typography.titleMedium)
            if (records == null || records.isEmpty) {
                Text(
                    "Ainda sem recordes: finalize um treino com este exercício.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            records.maxWeight?.let { RecordLine("Maior carga", "${formatKg(it.value)} kg × ${it.reps}", it, onOpenSession) }
            records.maxEstimated1rm?.let {
                RecordLine("Maior 1RM estimado", "${formatKg(it.value)} kg (${formatSet(it.weightKg ?: 0.0, it.reps ?: 0)})", it, onOpenSession)
            }
            records.maxSessionVolume?.let { RecordLine("Maior volume num treino", "${formatKg(it.value)} kg", it, onOpenSession) }
            if (records.repsAtWeight.isNotEmpty()) {
                Text(
                    "Mais repetições por carga",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                val visible = if (showAll) records.repsAtWeight else records.repsAtWeight.take(5)
                visible.forEach { mark ->
                    RecordLine(
                        if ((mark.weightKg ?: 0.0) == 0.0) "Peso corporal" else "${formatKg(mark.weightKg ?: 0.0)} kg",
                        "${mark.reps} reps",
                        mark,
                        onOpenSession,
                    )
                }
                if (records.repsAtWeight.size > 5) {
                    TextButton(onClick = { showAll = !showAll }) {
                        Text(if (showAll) "Mostrar menos" else "Ver todas as ${records.repsAtWeight.size} cargas")
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordLine(label: String, value: String, mark: RecordMark, onOpenSession: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpenSession(mark.sessionId) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
        Text(
            formatShortDate(mark.achievedAt),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun PointRow(point: ExerciseHistoryPoint, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        overlineContent = { Text("${formatLongDate(point.finishedAt)} · ${point.title}") },
        headlineContent = { Text(setsLine(point.sets)) },
        supportingContent = {
            Text(
                listOfNotNull(
                    point.maxWeightKg?.let { "Máx. ${formatKg(it)} kg" },
                    point.bestEstimated1rmKg?.let { "1RM est. ${formatKg(it)} kg" },
                    "Volume ${formatKg(point.volumeKg)} kg",
                ).joinToString(" · "),
            )
        },
    )
}

/** "80 × 8, 80 × 8, 75 × 10" (aquecimento marcado). */
private fun setsLine(sets: List<PreviousSet>): String =
    sets.joinToString(", ") { formatSet(it.weightKg, it.reps) + if (it.warmup) " (aq.)" else "" }

@Preview(showBackground = true)
@Composable
private fun ExerciseProgressPreview() {
    val points = (0 until 12).map { w ->
        val kg = 60.0 + 2.5 * (w / 2)
        ExerciseHistoryPoint("s$w", "A", "2026-0${(w / 4) + 6}-${10 + w % 4 * 5}T21:00:00Z", kg, kg * (1 + 8 / 30.0),
            kg * 23, 23, listOf(PreviousSet(1, kg, 8), PreviousSet(2, kg, 8), PreviousSet(3, kg, 7)))
    }
    GymTrackerTheme(dynamicColor = false) {
        ExerciseProgressContent(
            state = ExerciseProgressUiState(
                name = "Supino reto",
                loading = false,
                points = points,
                records = ExerciseRecords(
                    "e1",
                    RecordMark(72.5, 72.5, 8, "s10", "2026-08-10T21:00:00Z"),
                    RecordMark(91.83, 72.5, 8, "s10", "2026-08-10T21:00:00Z"),
                    RecordMark(1667.5, null, null, "s10", "2026-08-10T21:00:00Z"),
                    listOf(RecordMark(8.0, 72.5, 8, "s10", "2026-08-10T21:00:00Z")),
                ),
            ),
            onBack = {}, onOpenSession = {}, onPeriodChange = {}, onRetry = {},
        )
    }
}
