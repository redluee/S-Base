package nl.sbase.workout.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.smoothPath
import nl.sbase.workout.change
import nl.sbase.workout.describe
import nl.sbase.workout.value

/** One line of a chart. A point without a value is left out. */
class ChartLine(val values: List<Double?>, val color: Color, val name: String = "")

/**
 * Lines over time. Press or drag to read a point; [onRead] gets its place in the list, or null after letting go.
 * [positions] are places between 0 and 1.
 */
@Composable
fun ProgressChart(lines: List<ChartLine>, positions: List<Float>, describe: (Int) -> String, modifier: Modifier = Modifier, onRead: (Int?) -> Unit) {
    val haptics = rememberHaptics()
    var active by remember(positions) { mutableStateOf<Int?>(null) }
    val read by rememberUpdatedState(onRead)
    val grid = Sb.colors.line
    val marker = Sb.colors.text
    val surface = Sb.colors.surface
    val known = lines.flatMap { it.values }.filterNotNull()
    if (known.isEmpty()) return
    val low = known.min()
    val span = (known.max() - low).takeIf { it > 0 }

    fun select(x: Float, width: Float) {
        val at = (x / width).coerceIn(0f, 1f)
        val next = positions.indices.filter { index -> lines.any { it.values[index] != null } }.minByOrNull { abs(positions[it] - at) }
        if (next != active) {
            active = next
            haptics.tick()
            read(next)
        }
    }

    Canvas(
        modifier.fillMaxWidth().height(170.dp).semantics { contentDescription = describe(active ?: positions.lastIndex) }
            .pointerInput(positions) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    select(down.position.x, size.width.toFloat())
                    val dragged = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (dragged != null) horizontalDrag(dragged.id) { change ->
                        change.consume()
                        select(change.position.x, size.width.toFloat())
                    }
                    active = null
                    read(null)
                }
            },
    ) {
        val side = 7.dp.toPx()
        val top = 12.dp.toPx()
        val bottom = 14.dp.toPx()
        fun place(index: Int, value: Double) = Offset(
            side + positions[index] * (size.width - side * 2),
            size.height - bottom - (if (span == null) 0.5f else ((value - low) / span).toFloat()) * (size.height - top - bottom),
        )
        for (part in 0..2) {
            val y = top + part * (size.height - top - bottom) / 2
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 8f)))
        }
        for (line in lines) {
            val points = line.values.mapIndexedNotNull { index, value -> value?.let { place(index, it) } }
            if (points.size == 1) drawCircle(line.color, 4.dp.toPx(), points[0])
            if (points.size < 2) continue
            val path = smoothPath(points)
            if (lines.size == 1) {
                val area = Path().apply {
                    addPath(path)
                    lineTo(points.last().x, size.height)
                    lineTo(points.first().x, size.height)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(line.color.copy(alpha = 0.28f), Color.Transparent)))
            }
            drawPath(path, line.color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(line.color, 4.5.dp.toPx(), points.last())
        }
        val index = active ?: return@Canvas
        val x = place(index, low).x
        drawLine(marker.copy(alpha = 0.3f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        for (line in lines) line.values[index]?.let {
            drawCircle(surface, 8.dp.toPx(), place(index, it))
            drawCircle(line.color, 5.5.dp.toPx(), place(index, it))
        }
    }
}

/** The first and last day under a chart. */
@Composable
fun ChartDays(first: String, last: String?) = Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(first, style = Sb.type.tiny, color = Sb.colors.muted)
    if (last != null) Text(last, style = Sb.type.tiny, color = Sb.colors.muted)
}
