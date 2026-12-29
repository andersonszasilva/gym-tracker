package dev.gymtracker.app.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gymtracker.app.history.progress.niceTicks
import kotlin.math.max
import kotlin.math.min

/** Slot 1 (azul) da paleta validada, com o tom próprio do modo escuro. */
private val BarLight = Color(0xFF257DE0)
private val BarDark = Color(0xFF338CED)

/**
 * Colunas de uma série por período (semana ou mês), a partir de uma linha de base. Tocar ou
 * arrastar seleciona um período; a leitura acima mostra o rótulo e o valor (padrão: o último).
 */
@Composable
fun PeriodBarChart(
    points: List<PeriodPoint>,
    value: (PeriodPoint) -> Double,
    periodLabel: (PeriodPoint) -> String,
    valueLabel: (Double) -> String,
    axisLabel: (Double) -> String,
    description: String,
    modifier: Modifier = Modifier,
    /** Contagens (treinos): marcas só em números inteiros. */
    integerAxis: Boolean = false,
) {
    if (points.isEmpty()) return
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val bar = if (dark) BarDark else BarLight
    val selectedBar = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = TextStyle(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val shown = points[selected ?: points.lastIndex]

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "${periodLabel(shown)}: ${valueLabel(value(shown))}",
            style = MaterialTheme.typography.labelLarge,
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    detectTapGestures { selected = indexAt(it.x, AXIS_WIDTH.toPx(), size.width.toFloat(), points.size) }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures { change, _ ->
                        selected = indexAt(change.position.x, AXIS_WIDTH.toPx(), size.width.toFloat(), points.size)
                    }
                },
        ) {
            val left = AXIS_WIDTH.toPx()
            val top = 4.dp.toPx()
            val bottom = size.height - 18.dp.toPx()
            val values = points.map(value)
            val ticks = niceTicks(0.0, max(values.max(), 1.0))
                .filter { it >= 0 && (!integerAxis || it % 1.0 == 0.0) }
                .ifEmpty { listOf(0.0, 1.0) }
            val maxTick = ticks.last()
            fun py(v: Double) = (bottom - v / maxTick * (bottom - top)).toFloat()

            ticks.forEach { t ->
                val y = py(t)
                drawLine(grid, Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                val label = measurer.measure(axisLabel(t), labelStyle)
                drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), y - label.size.height / 2))
            }

            val slot = (size.width - left) / points.size
            val gap = 2.dp.toPx()
            val width = min(24.dp.toPx(), slot - gap)
            val radius = min(4.dp.toPx(), width / 2)
            values.forEachIndexed { i, v ->
                if (v <= 0) return@forEachIndexed
                val x = left + slot * i + (slot - width) / 2
                val y = py(v)
                // Topo arredondado (4px), base reta sobre a linha de base.
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = x, top = y, right = x + width, bottom = bottom,
                            topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                            bottomLeftCornerRadius = CornerRadius.Zero, bottomRightCornerRadius = CornerRadius.Zero,
                        ),
                    )
                }
                drawPath(path, if (i == selected) selectedBar else bar)
            }
            drawLine(grid, Offset(left, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())

            val first = measurer.measure(periodLabel(points.first()), labelStyle)
            drawText(first, topLeft = Offset(left, bottom + 2.dp.toPx()))
            if (points.size > 1) {
                val last = measurer.measure(periodLabel(points.last()), labelStyle)
                drawText(last, topLeft = Offset(size.width - last.size.width, bottom + 2.dp.toPx()))
            }
        }
    }
}

/** Espaço dos rótulos do eixo vertical ("30 mil"). */
private val AXIS_WIDTH = 48.dp

/** Período sob o toque. */
internal fun indexAt(x: Float, left: Float, width: Float, count: Int): Int {
    if (count <= 1 || width <= left) return 0
    val slot = (width - left) / count
    return ((x - left) / slot).toInt().coerceIn(0, count - 1)
}
