package nl.sbase.workout.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.Int
import kotlin.collections.List
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.BodyChart
import nl.sbase.workout.Measurement
import nl.sbase.workout.number
import nl.sbase.core.ui.Tw

private const val WIDE = 600f
private const val HIGH = 240f
private const val EDGE = 50f

/** The bottom and top of a body chart: a little room around what was measured. */
internal fun bodyRange(values: List<Double>): ClosedFloatingPointRange<Double> {
    val low = maxOf(0.0, values.min() * 0.95)
    return low..maxOf(values.max() * 1.05, low + 0.1)
}

/** The drawing of `body-chart.tsx`. Press or drag to read a measurement. */
@Composable
fun BodyLines(chart: BodyChart, rows: List<Measurement>, colors: List<Color>) {
    val lines = remember(chart, rows) { chart.lines.map { value -> rows.map(value) } }
    val range = remember(lines) { bodyRange(lines.flatten().filterNotNull()) }
    var active by remember(rows, chart) { mutableStateOf<Int?>(null) }
    val haptics = rememberHaptics()
    val seen by animateFloatAsState(if (active != null) 1f else 0f, tween(200, easing = Motion.InOut), label = "read")
    val measurer = rememberTextMeasurer()
    val label = css(9, 600, height = 12).copy(color = Sb.colors.muted)
    val bold = css(12, 700, tabular = true).copy(color = Sb.colors.text)
    val card = Sb.colors.surface
    var last by remember(rows, chart) { mutableIntStateOf(0) }
    fun text(index: Int) = lines.mapNotNull { it[index] }.joinToString(" / ") { number(it, 1) } + " ${chart.unit}".trimEnd() + " (${Dates.day(rows[index].date)?.let(Dates::short).orEmpty()})"
    fun select(x: Float, width: Float) {
        val at = ((x / width * WIDE - EDGE) / (WIDE - EDGE * 2) * rows.lastIndex).roundToInt().coerceIn(0, rows.lastIndex)
        if (at != active) haptics.tick()
        active = at
        last = at
    }
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(WIDE / HIGH).semantics { contentDescription = text(active ?: rows.lastIndex) }.pointerInput(rows, chart) {
            awaitEachGesture {
                val down = awaitFirstDown()
                select(down.position.x, size.width.toFloat())
                val dragged = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                if (dragged != null) horizontalDrag(dragged.id) { change ->
                    change.consume()
                    select(change.position.x, size.width.toFloat())
                }
                active = null
            }
        },
    ) {
        val unit = size.width / WIDE
        val dash = PathEffect.dashPathEffect(floatArrayOf(3 * unit, 3 * unit))
        fun y(value: Double) = (HIGH - EDGE - ((value - range.start) / (range.endInclusive - range.start)).toFloat() * (HIGH - EDGE * 2)) * unit
        fun x(index: Int) = (EDGE + index.toFloat() / rows.lastIndex.coerceAtLeast(1) * (WIDE - EDGE * 2)) * unit
        listOf(range.endInclusive, (range.endInclusive + range.start) / 2, range.start).forEachIndexed { index, value ->
            drawLine(Tw.white.copy(alpha = if (index == 2) 0.15f else 0.08f), Offset(EDGE * unit, y(value)), Offset((WIDE - EDGE) * unit, y(value)), 1.dp.toPx(), pathEffect = dash.takeIf { index < 2 })
            val words = measurer.measure(number(value, 1), label)
            drawText(words, topLeft = Offset((EDGE - 8) * unit - words.size.width, y(value) - words.size.height / 2))
        }
        lines.forEachIndexed { line, values ->
            val points = values.mapIndexedNotNull { index, value -> value?.let { Offset(x(index), y(it)) } }
            if (points.isEmpty()) return@forEachIndexed
            val path = Path().apply { points.forEachIndexed { index, point -> if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y) } }
            if (line == 0) {
                val area = Path().apply {
                    addPath(path)
                    lineTo(points.last().x, y(range.start))
                    lineTo(points.first().x, y(range.start))
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(colors[0], colors[0].copy(alpha = 0f)), points.minOf { it.y }, y(range.start)), alpha = 0.15f)
            }
            drawPath(path, colors[line], style = Stroke(2.5f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
            values.forEachIndexed { index, value ->
                if (value == null) return@forEachIndexed
                val grown = if (index == last) seen else 0f
                drawCircle(Tw.black, (5.25f + 1.5f * grown) * unit, Offset(x(index), y(value)))
                drawCircle(colors[line], (3.75f + 1.5f * grown) * unit, Offset(x(index), y(value)))
            }
        }
        if (seen > 0f) {
            val words = measurer.measure(text(last), bold)
            val box = Size(words.size.width + 16.dp.toPx(), words.size.height + 10.dp.toPx())
            val highest = lines.mapNotNull { it[last] }.maxOrNull() ?: return@Canvas
            val at = Offset((x(last) - box.width / 2).coerceIn(0f, size.width - box.width), y(highest) - box.height - 8.dp.toPx())
            val round = CornerRadius(6.dp.toPx())
            drawRoundRect(card, at, box, round, alpha = seen)
            drawRoundRect(Tw.white.copy(alpha = 0.15f), at, box, round, Stroke(1.dp.toPx()), alpha = seen)
            drawText(words, topLeft = at + Offset(8.dp.toPx(), 5.dp.toPx()), alpha = seen)
        }
    }
}
