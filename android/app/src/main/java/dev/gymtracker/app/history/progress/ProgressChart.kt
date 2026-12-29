package dev.gymtracker.app.history.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gymtracker.app.history.ExerciseHistoryPoint
import dev.gymtracker.app.workout.formatKg
import dev.gymtracker.app.workout.formatShortDate
import java.time.Instant
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Cores das séries: slots 1 (azul) e 2 (laranja) da paleta categórica validada, com tons próprios
 * para o modo escuro (não uma inversão automática).
 */
private object SeriesColors {
    val weightLight = Color(0xFF257DE0)
    val weightDark = Color(0xFF338CED)
    val oneRmLight = Color(0xFFF47230)
    val oneRmDark = Color(0xFFE76624)
}

/** Ponto do gráfico: dia (época, em segundos) e valor em kg. */
private data class ChartPoint(val index: Int, val x: Double, val y: Double)

/**
 * Evolução do exercício: carga máxima e 1RM estimado por treino, num único eixo em kg.
 * Tocar ou arrastar seleciona o treino mais próximo (cruz + leitura acima do gráfico).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressChart(points: List<ExerciseHistoryPoint>, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val weightColor = if (dark) SeriesColors.weightDark else SeriesColors.weightLight
    val oneRmColor = if (dark) SeriesColors.oneRmDark else SeriesColors.oneRmLight
    val surface = MaterialTheme.colorScheme.surface
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val textPrimary = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = textSecondary)
    val endLabelStyle = TextStyle(fontSize = 12.sp, color = textPrimary)

    val xs = remember(points) { points.map { Instant.parse(it.finishedAt).epochSecond.toDouble() } }
    val weight = remember(points) { points.mapIndexedNotNull { i, p -> p.maxWeightKg?.let { ChartPoint(i, xs[i], it) } } }
    val oneRm = remember(points) { points.mapIndexedNotNull { i, p -> p.bestEstimated1rmKg?.let { ChartPoint(i, xs[i], it) } } }
    var selected by remember(points) { mutableStateOf<Int?>(null) }

    if (weight.isEmpty()) {
        Text(
            "Sem séries válidas no período para desenhar o gráfico.",
            style = MaterialTheme.typography.bodyMedium,
            color = textSecondary,
            modifier = modifier,
        )
        return
    }

    val shown = selected ?: points.lastIndex
    val readout = points[shown]
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Legenda (2 séries) com a leitura do treino selecionado: identidade nunca só pela cor.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(weightColor, "Carga máxima", readout.maxWeightKg)
            LegendItem(oneRmColor, "1RM estimado", readout.bestEstimated1rmKg)
            Text(formatShortDate(readout.finishedAt), style = MaterialTheme.typography.labelMedium, color = textSecondary)
        }
        val description = "Gráfico de evolução: carga máxima de ${formatKg(weight.first().y)} kg a " +
            "${formatKg(weight.last().y)} kg em ${points.size} treinos"
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(220.dp)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        selected = nearest(offset.x, 40.dp.toPx(), size.width - 56.dp.toPx(), xs)
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(onDragEnd = {}) { change, _ ->
                        selected = nearest(change.position.x, 40.dp.toPx(), size.width - 56.dp.toPx(), xs)
                    }
                },
        ) {
            val left = 40.dp.toPx()
            val right = size.width - 56.dp.toPx() // espaço para os rótulos no fim das linhas
            val top = 8.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val values = weight.map { it.y } + oneRm.map { it.y }
            val ticks = niceTicks(values.min(), values.max())
            val minX = xs.first()
            val maxX = xs.last()
            fun px(x: Double) = if (maxX == minX) (left + right) / 2 else (left + (x - minX) / (maxX - minX) * (right - left)).toFloat()
            fun py(y: Double) = (bottom - (y - ticks.first()) / (ticks.last() - ticks.first()) * (bottom - top)).toFloat()

            // Grade recessiva: linhas finas sólidas e rótulos do eixo em kg.
            ticks.forEach { t ->
                val y = py(t)
                drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                val label = measurer.measure(formatKg(t), labelStyle)
                drawText(label, topLeft = Offset(left - label.size.width - 6.dp.toPx(), y - label.size.height / 2))
            }
            val first = measurer.measure(formatShortDate(points.first().finishedAt), labelStyle)
            drawText(first, topLeft = Offset(left, bottom + 4.dp.toPx()))
            if (points.size > 1) {
                val last = measurer.measure(formatShortDate(points.last().finishedAt), labelStyle)
                drawText(last, topLeft = Offset(right - last.size.width, bottom + 4.dp.toPx()))
            }

            selected?.let { i ->
                val x = px(xs[i])
                drawLine(textSecondary, Offset(x, top), Offset(x, bottom), strokeWidth = 1.dp.toPx())
            }
            drawSeries(oneRm, oneRmColor, surface, ::px, ::py)
            drawSeries(weight, weightColor, surface, ::px, ::py)
            selected?.let { i ->
                weight.find { it.index == i }?.let { drawDot(Offset(px(it.x), py(it.y)), weightColor, surface) }
                oneRm.find { it.index == i }?.let { drawDot(Offset(px(it.x), py(it.y)), oneRmColor, surface) }
            }

            // Rótulos diretos no fim (valor), em cor de texto; omitidos se colidirem (a legenda cobre).
            val endW = measurer.measure("${formatKg(weight.last().y)} kg", endLabelStyle)
            val endR = oneRm.lastOrNull()?.let { measurer.measure("${formatKg(it.y)} kg", endLabelStyle) }
            val yW = py(weight.last().y)
            val yR = oneRm.lastOrNull()?.let { py(it.y) }
            if (endR == null || yR == null || abs(yR - yW) >= endW.size.height) {
                drawText(endW, topLeft = Offset(px(weight.last().x) + 8.dp.toPx(), yW - endW.size.height / 2))
                if (endR != null && yR != null) {
                    drawText(endR, topLeft = Offset(px(oneRm.last().x) + 8.dp.toPx(), yR - endR.size.height / 2))
                }
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String, value: Double?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(width = 16.dp, height = 2.dp)) {
            Canvas(Modifier.size(width = 16.dp, height = 2.dp)) {
                drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Text(
            if (value == null) label else "$label ${formatKg(value)} kg",
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** Linha de 2px com junções arredondadas e ponto no fim (anel na cor da superfície). */
private fun DrawScope.drawSeries(
    series: List<ChartPoint>,
    color: Color,
    surface: Color,
    px: (Double) -> Float,
    py: (Double) -> Float,
) {
    if (series.isEmpty()) return
    if (series.size > 1) {
        val path = Path()
        series.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.x), py(p.y)) else path.lineTo(px(p.x), py(p.y)) }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    val end = series.last()
    drawDot(Offset(px(end.x), py(end.y)), color, surface)
}

private fun DrawScope.drawDot(center: Offset, color: Color, surface: Color) {
    drawCircle(surface, radius = 6.dp.toPx(), center = center)
    drawCircle(color, radius = 4.dp.toPx(), center = center)
}

/** Índice do treino mais próximo do toque, no eixo do tempo. */
internal fun nearest(touchX: Float, left: Float, right: Float, xs: List<Double>): Int {
    if (xs.size == 1 || right <= left) return xs.lastIndex
    val fraction = ((touchX - left) / (right - left)).coerceIn(0f, 1f)
    val target = xs.first() + fraction * (xs.last() - xs.first())
    return xs.indices.minBy { abs(xs[it] - target) }
}

/** 3 a 5 marcas "redondas" (1, 2, 2,5 ou 5 × 10ⁿ) cobrindo o intervalo. */
internal fun niceTicks(min: Double, max: Double): List<Double> {
    val low = if (max == min) min - 5 else min
    val high = if (max == min) max + 5 else max
    val rough = (high - low) / 4
    val magnitude = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= rough }
    val start = floor(low / step) * step
    val end = ceil(high / step) * step
    return generateSequence(start) { it + step }.takeWhile { it <= end + step / 2 }.toList()
}
