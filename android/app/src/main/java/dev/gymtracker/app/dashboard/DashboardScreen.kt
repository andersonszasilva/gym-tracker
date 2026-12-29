package dev.gymtracker.app.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gymtracker.app.R
import dev.gymtracker.app.core.ui.EmptyState
import dev.gymtracker.app.core.ui.ErrorState
import dev.gymtracker.app.core.ui.LoadingState
import dev.gymtracker.app.core.ui.ScreenScaffold
import dev.gymtracker.app.core.ui.theme.GymTrackerTheme
import dev.gymtracker.app.history.progress.ProgressChart
import dev.gymtracker.app.workout.formatElapsed
import dev.gymtracker.app.workout.formatKg
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun DashboardScreen(
    onOpenStatus: () -> Unit,
    onOpenExercise: (id: String, name: String) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DashboardContent(state, onOpenStatus, onOpenExercise, viewModel::onPeriodChange) { viewModel.load() }
}

@Composable
private fun DashboardContent(
    state: DashboardUiState,
    onOpenStatus: () -> Unit,
    onOpenExercise: (String, String) -> Unit,
    onPeriodChange: (DashboardPeriod) -> Unit,
    onRetry: () -> Unit,
) {
    ScreenScaffold(
        title = "Dashboard",
        actions = {
            IconButton(onClick = onOpenStatus) {
                Icon(painterResource(R.drawable.ic_cloud), contentDescription = "Status da conexão")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Filtro de período em uma linha, acima de todos os gráficos.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DashboardPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = state.period == period,
                        onClick = { onPeriodChange(period) },
                        label = { Text(period.label) },
                    )
                }
            }
            Box(Modifier.fillMaxSize()) {
                val data = state.data
                when {
                    state.loading && data == null -> LoadingState()
                    state.error != null -> ErrorState(state.error, onRetry)
                    data == null -> Unit
                    data.summary.totalSessions == 0 -> EmptyState(
                        title = "Nada para mostrar ainda",
                        message = "Finalize treinos na aba Treino para ver frequência, volume e evolução.",
                    )
                    else -> DashboardBody(data, state.period, onOpenExercise)
                }
                if (state.loading && data != null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
                }
            }
        }
    }
}

@Composable
private fun DashboardBody(data: DashboardData, period: DashboardPeriod, onOpenExercise: (String, String) -> Unit) {
    val weekly = data.series.granularity == "WEEK"
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        SummaryTiles(data.summary)

        Section("Frequência", if (weekly) "Treinos por semana" else "Treinos por mês") {
            PeriodBarChart(
                points = data.series.points,
                value = { it.sessions.toDouble() },
                periodLabel = { periodLabel(it, weekly) },
                valueLabel = { v -> if (v == 1.0) "1 treino" else "${v.roundToLong()} treinos" },
                axisLabel = { v -> v.roundToLong().toString() },
                description = "Treinos por ${if (weekly) "semana" else "mês"} em ${period.label}",
                integerAxis = true,
            )
        }
        Section("Volume", if (weekly) "kg levantados por semana (sem aquecimento)" else "kg levantados por mês (sem aquecimento)") {
            PeriodBarChart(
                points = data.series.points,
                value = { it.volumeKg },
                periodLabel = { periodLabel(it, weekly) },
                valueLabel = { v -> "${formatKg(v)} kg" },
                axisLabel = ::compactKg,
                description = "Volume por ${if (weekly) "semana" else "mês"} em ${period.label}",
            )
        }
        Section("Evolução das cargas", "Exercícios mais feitos no período") {
            if (data.progression.isEmpty()) {
                Muted("Sem séries válidas no período.")
            }
            data.progression.forEach { item ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenExercise(item.exercise.id, item.exercise.name) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(item.exercise.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Muted(if (item.sessions == 1) "1 treino" else "${item.sessions} treinos")
                    }
                    ProgressChart(item.asHistoryPoints())
                }
            }
        }
        Section("Grupos musculares", "Séries válidas no período") {
            MuscleGroupBars(data.muscleGroups)
        }
    }
}

@Composable
private fun Section(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Muted(subtitle)
            }
            content()
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** F5.1 como números, não como gráfico. */
@Composable
private fun SummaryTiles(summary: StatsSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Treinos", summary.sessions.toString(), "${summary.totalSessions} no total", Modifier.weight(1f))
            Tile("Dias com treino", summary.activeDays.toString(), null, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile("Volume", "${formatKg(summary.volumeKg)} kg", "${summary.sets} séries · ${summary.reps} reps", Modifier.weight(1f))
            Tile(
                "Duração média",
                summary.averageDurationSeconds?.let(::formatElapsed) ?: "—",
                null,
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Tile(label: String, value: String, detail: String?, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Muted(label)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            detail?.let { Muted(it) }
        }
    }
}

/** Barras horizontais: rótulo, barra proporcional e o número de séries; a mais longa é a referência. */
@Composable
private fun MuscleGroupBars(groups: List<MuscleGroupShare>) {
    if (groups.isEmpty()) {
        Muted("Sem séries no período.")
        return
    }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val color = if (dark) Color(0xFF338CED) else Color(0xFF257DE0)
    val max = groups.maxOf { it.sets }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.forEach { g ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(112.dp))
                Box(Modifier.weight(1f).height(16.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth(g.sets.toFloat() / max)
                            .fillMaxHeight()
                            .background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                    )
                }
                Text(
                    "${g.sets}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(40.dp).padding(start = 8.dp),
                )
            }
        }
        Muted("Volume: " + groups.joinToString(" · ") { "${it.label} ${compactKg(it.volumeKg)} kg" })
    }
}

private val ptBR = Locale.forLanguageTag("pt-BR")

/** "sem. 01/06" ou "jun/26". */
internal fun periodLabel(point: PeriodPoint, weekly: Boolean): String {
    val date = LocalDate.parse(point.periodStart)
    return if (weekly) {
        "sem. " + DateTimeFormatter.ofPattern("dd/MM", ptBR).format(date)
    } else {
        DateTimeFormatter.ofPattern("MMM/yy", ptBR).format(date).replace(".", "")
    }
}

/** Eixo de volume compacto: "12 mil", "1,5 mil", "800". */
internal fun compactKg(kg: Double): String =
    if (kg >= 1000) "${formatKg(Math.round(kg / 100) / 10.0)} mil" else formatKg(kg)

@Preview(showBackground = true, heightDp = 1600)
@Composable
private fun DashboardPreview() {
    val points = (0 until 13).map { w ->
        PeriodPoint(LocalDate.of(2026, 10, 5).plusWeeks(w.toLong()).toString(), sessions = (w % 4) + 1,
            sets = 16 * ((w % 4) + 1), volumeKg = 9500.0 * ((w % 4) + 1))
    }
    GymTrackerTheme(dynamicColor = false) {
        DashboardContent(
            state = DashboardUiState(
                loading = false,
                data = DashboardData(
                    StatsSummary("2026-10-01", "2026-12-29", 24, 80, 24, 384, 3840, 248760.0, 3720),
                    PeriodSeries("WEEK", "2026-10-01", "2026-12-29", points),
                    listOf(MuscleGroupShare("PEITO", "Peito", 120, 60000.0), MuscleGroupShare("COSTAS", "Costas", 96, 52000.0)),
                    emptyList(),
                ),
            ),
            onOpenStatus = {}, onOpenExercise = { _, _ -> }, onPeriodChange = {}, onRetry = {},
        )
    }
}
