package nl.sbase.workout.ui

import android.graphics.BlurMaskFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.Int
import kotlin.String
import kotlin.collections.List
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.change
import nl.sbase.workout.describe
import nl.sbase.workout.value

private const val WIDE = 320f
private const val HIGH = 186f
private const val SIDE = 12f
private const val TOP = 40f
private const val BOTTOM = 18f

/** `exercise-progress-chart.tsx`: one line over time. Press or drag to read a point. [positions] are places between 0 and 1. */
@Composable
fun ProgressChart(values: List<Double>, positions: List<Float>, describe: (Int) -> Pair<String, String>, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    var active by remember(positions, values) { mutableStateOf<Int?>(null) }
    if (values.isEmpty()) return
    val accent = Sb.colors.accent
    val marker = Sb.colors.text
    val surface = Sb.colors.surface
    val low = values.min()
    val span = (values.max() - low).takeIf { it > 0 }
    val spots = remember(values, positions) {
        values.mapIndexed { index, value ->
            Offset(SIDE + positions[index] * (WIDE - SIDE * 2), HIGH - BOTTOM - (if (span == null) 0.5f else ((value - low) / span).toFloat()) * (HIGH - TOP - BOTTOM))
        }
    }

    fun select(x: Float, width: Float) {
        val at = ((x / width * WIDE - SIDE) / (WIDE - SIDE * 2)).coerceIn(0f, 1f)
        val next = positions.indices.minByOrNull { abs(positions[it] - at) }
        if (next != active) {
            active = next
            haptics.tick()
        }
    }

    Box(modifier.fillMaxWidth().aspectRatio(WIDE / HIGH)) {
        Canvas(
            Modifier.fillMaxSize().semantics { contentDescription = describe(active ?: values.lastIndex).let { (day, value) -> "$day: $value" } }.pointerInput(positions, values) {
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
            for (part in 1..3) {
                val y = TOP + part / 4f * (HIGH - TOP - BOTTOM)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(SIDE, y) * unit, Offset(WIDE - SIDE, y) * unit, unit, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * unit, 4 * unit)))
            }
            val points = spots.map { it * unit }
            if (points.size == 1) drawCircle(accent, 3 * unit, points[0]) else {
                val line = roundedLine(points, 4 * unit)
                val area = Path().apply {
                    addPath(line)
                    lineTo(points.last().x, (HIGH - BOTTOM) * unit)
                    lineTo(points.first().x, (HIGH - BOTTOM) * unit)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0f)), points.minOf { it.y }, (HIGH - BOTTOM) * unit))
                val glow = Paint().apply {
                    color = accent.copy(alpha = 0.5f)
                    style = PaintingStyle.Stroke
                    strokeWidth = 3 * unit
                    asFrameworkPaint().maskFilter = BlurMaskFilter(4 * unit, BlurMaskFilter.Blur.NORMAL)
                }
                drawIntoCanvas { it.drawPath(line, glow) }
                drawPath(line, accent, style = Stroke(3 * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            val point = active?.let(points::getOrNull) ?: return@Canvas
            drawLine(marker.copy(alpha = 0.3f), point, Offset(point.x, (HIGH - BOTTOM) * unit), unit)
            drawCircle(accent, 5 * unit, point)
            drawCircle(surface, 5 * unit, point, style = Stroke(2 * unit))
        }
        active?.let { index ->
            val (day, value) = describe(index)
            val spot = spots[index]
            Column(
                Modifier.layout { measurable, limits ->
                    val box = measurable.measure(limits.copy(minWidth = 0, minHeight = 0))
                    val unit = limits.maxWidth / WIDE
                    layout(box.width, box.height) {
                        // The box slides under the finger: at the left edge it hangs to the right, at the right edge to the left.
                        box.place((spot.x * unit - box.width * spot.x / WIDE).toInt(), (spot.y * unit - box.height - 12 * unit).toInt().coerceAtLeast(0))
                    }
                }.background(Tw.zinc800, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(day, style = css(12), color = Sb.colors.muted, maxLines = 1)
                Text(value, style = css(14, 500, tabular = true), maxLines = 1)
            }
        }
    }
}

/** `linePath`: straight pieces, with a small bend of [radius] in every corner. */
internal fun roundedLine(points: List<Offset>, radius: Float): Path = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (index in 1 until points.lastIndex) {
        val corner = points[index]
        val (before, after) = bend(points[index - 1], corner, points[index + 1], radius)
        lineTo(before.x, before.y)
        quadraticTo(corner.x, corner.y, after.x, after.y)
    }
    lineTo(points.last().x, points.last().y)
}

/** Where the bend around [corner] starts and ends, never further than half way to the next point. */
internal fun bend(from: Offset, corner: Offset, to: Offset, radius: Float): Pair<Offset, Offset> {
    fun towards(other: Offset): Offset {
        val way = other - corner
        val length = way.getDistance()
        return if (length == 0f) corner else corner + way * (minOf(radius, length / 2) / length)
    }
    return towards(from) to towards(to)
}

/** The first and last day under a chart. */
@Composable
fun ChartDays(first: String, last: String?) = Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(first, style = css(11, tabular = true), color = Sb.colors.muted)
    if (last != null) Text(last, style = css(11, tabular = true), color = Sb.colors.muted)
}
