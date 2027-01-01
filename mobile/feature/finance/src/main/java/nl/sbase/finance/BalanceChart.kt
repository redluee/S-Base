package nl.sbase.finance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics

/** The day under the finger. Read it as deep in the tree as possible: it changes with every movement. */
@Stable
internal class Scrub {
    var index by mutableIntStateOf(0)
    var isActive by mutableStateOf(false)
}

private val GUTTER = 54.dp
private val CARD = 196.dp
private val EaseOutBack = Easing { part -> 1 + 2.15f * (part - 1) * (part - 1) * (part - 1) + 1.15f * (part - 1) * (part - 1) }

/**
 * The balance per day. Dragging sideways, or holding for a moment, moves a line over it with the day, the balance and
 * what happened then; moving up or down scrolls the page as usual.
 */
@Composable
internal fun BalanceChart(
    values: List<Long>,
    first: LocalDate,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    scrub: Scrub = remember { Scrub() },
    label: String = t("finance.chart.label"),
    rowsOn: ((LocalDate) -> List<Transaction>)? = null,
) {
    val scale = remember(values) { scaleOf(values) }
    val target = remember(values, scale) { sampled(values, scale) }
    var from by remember { mutableStateOf(FloatArray(SAMPLES) { 1f }) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(0f) }
    val calm = Sb.reducedMotion
    LaunchedEffect(target) {
        if (to !== target) from = mixed(from, to, progress.value)
        to = target
        progress.snapTo(if (calm) 1f else 0f)
        progress.animateTo(1f, tween(780, easing = EaseOutBack))
    }
    val haptics = rememberHaptics()
    val days by rememberUpdatedState(values.size)
    val begin by rememberUpdatedState(first)
    fun moveTo(fraction: Float) {
        val next = dayAt(fraction, days)
        val was = if (scrub.isActive) detent(begin.plusDays(scrub.index.toLong()), days) else null
        scrub.index = next
        scrub.isActive = true
        if (was != detent(begin.plusDays(next.toLong()), days)) haptics.tick()
    }
    val index = scrub.index.coerceIn(0, values.size - 1)
    val appear = animateFloatAsState(if (scrub.isActive) 1f else 0f, spring(0.7f, 900f), label = "scrub")
    val spoken = "${Days.label(first.plusDays(index.toLong()))}, ${Money.exact(values[index])}"

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().layout { content, room ->
            val height = (room.maxWidth / 1.25f).roundToInt().coerceAtMost(360.dp.roundToPx())
            val placed = content.measure(room.copy(minHeight = height, maxHeight = height))
            layout(placed.width, height) { placed.place(0, 0) }
        }) {
            val measurer = rememberTextMeasurer()
            val tickStyle = TextStyle(
                fontFamily = Sb.type.tiny.fontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Sb.colors.subtle, fontFeatureSettings = "tnum",
            )
            val accent = Sb.colors.accent
            val page = Sb.colors.background
            Canvas(
                Modifier.fillMaxSize()
                    .semantics {
                        contentDescription = label
                        stateDescription = spoken
                        progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..(values.size - 1).coerceAtLeast(1).toFloat(), (values.size - 2).coerceAtLeast(0))
                        setProgress { value ->
                            moveTo(fractionOf(value.roundToInt(), values.size))
                            true
                        }
                    }
                    .pointerInput(Unit) { scrubbing(::moveTo) { scrub.isActive = false } },
            ) {
                val width = size.width - GUTTER.toPx()
                val top = 20.dp.toPx()
                val bottom = size.height - 2.dp.toPx()
                fun y(part: Float) = top + part * (bottom - top)
                val line = mixed(from, to, progress.value)
                for (tick in scale.ticks) {
                    val at = y(scale.place(tick.toDouble()))
                    drawLine(Fin.grid, Offset(0f, at), Offset(width, at), 1.dp.toPx())
                    val text = measurer.measure(Money.axis(tick), tickStyle)
                    drawText(text, topLeft = Offset(width + 14.dp.toPx(), (at - text.size.height / 2).coerceAtMost(size.height - text.size.height)))
                }
                val path = Path()
                for (place in line.indices) {
                    val x = width * place / (line.size - 1)
                    if (place == 0) path.moveTo(x, y(line[0])) else path.lineTo(x, y(line[place]))
                }
                val area = Path().apply {
                    addPath(path)
                    lineTo(width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(area, Brush.verticalGradient(0f to accent.copy(alpha = 0.5f), 0.6f to accent.copy(alpha = 0.12f), 1f to accent.copy(alpha = 0f)))
                drawLine(
                    Fin.dash, Offset(0f, y(line[0])), Offset(width, y(line[0])), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                )
                drawPath(path, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val last = Offset(width, y(line.last()))
                drawCircle(accent.copy(alpha = 0.18f), 16.dp.toPx(), last)
                drawCircle(page, 10.dp.toPx(), last)
                drawCircle(accent, 6.5.dp.toPx(), last)
                if (appear.value > 0.01f) {
                    val fraction = fractionOf(index, values.size)
                    val at = Offset(width * fraction, y(line.at(fraction)))
                    val shown = appear.value.coerceIn(0f, 1f)
                    drawLine(Fin.cursor.copy(alpha = Fin.cursor.alpha * shown), Offset(at.x, 0f), Offset(at.x, size.height), 2.dp.toPx())
                    drawCircle(accent.copy(alpha = 0.2f * shown), 17.dp.toPx() * appear.value, at)
                    drawCircle(accent, 9.dp.toPx() * appear.value, at)
                    drawCircle(Fin.strong, 5.dp.toPx() * appear.value, at)
                }
            }
            if (scrub.isActive || appear.value > 0.01f) {
                val date = first.plusDays(index.toLong())
                DayCard(
                    date, values[index], rowsOn?.let { find -> remember(date, find) { find(date).filterNot { it.internalTransfer } } },
                    Modifier.graphicsLayer {
                        alpha = appear.value.coerceIn(0f, 1f)
                        val grown = 0.9f + 0.1f * appear.value
                        scaleX = grown
                        scaleY = grown
                    },
                    fraction = { fractionOf(index, values.size) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(end = GUTTER), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold)
            Text(startLabel, style = style, color = Sb.colors.muted)
            Text(endLabel, style = style, color = Sb.colors.muted)
        }
    }
}

private fun mixed(from: FloatArray, to: FloatArray, progress: Float): FloatArray =
    if (progress == 1f) to else FloatArray(to.size) { from[it] + (to[it] - from[it]) * progress }

/** Sideways movement or holding still takes the gesture; anything else stays with the page. */
private suspend fun PointerInputScope.scrubbing(onMove: (Float) -> Unit, onEnd: () -> Unit) {
    val width = { (size.width - GUTTER.toPx()).coerceAtLeast(1f) }
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var decided = false
        val drag = withTimeoutOrNull(HOLD_MS) {
            awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }.also { decided = true }
        }
        if (decided && drag == null) return@awaitEachGesture
        onMove((drag ?: down).position.x / width())
        horizontalDrag(down.id) { change ->
            change.consume()
            onMove(change.position.x / width())
        }
        onEnd()
    }
}

private const val HOLD_MS = 180L

@Composable
private fun DayCard(date: LocalDate, balance: Long, rows: List<Transaction>?, modifier: Modifier, fraction: () -> Float) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxWidth().padding(end = GUTTER)) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val room = constraints.maxWidth
            Column(
                modifier.offset {
                    val x = room * fraction()
                    val card = CARD.roundToPx()
                    val place = if (fraction() < 0.5f) x + 18.dp.toPx() else x - card - 18.dp.toPx()
                    IntOffset(place.roundToInt().coerceIn(0, (room - card).coerceAtLeast(0)), 0)
                }.width(CARD).background(Fin.tooltip, shape).border(1.dp, Fin.hairline, shape).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(Days.label(date), style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.muted)
                Figure(Money.exact(balance), Sb.type.number.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold))
                if (rows != null) {
                    if (rows.isEmpty()) Text(t("finance.overview.noTransactions"), style = Sb.type.small, color = Sb.colors.muted)
                    for (row in rows.take(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            row.name.ifBlank { row.description }, Modifier.weight(1f), style = Sb.type.small.copy(fontSize = 12.sp), color = Fin.soft,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            Money.signed(row.amountCents), style = Sb.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = if (row.amountCents > 0) Sb.colors.accent else Fin.soft, maxLines = 1,
                        )
                    }
                    if (rows.size > 3) Text(t("finance.overview.more", "count" to rows.size - 3), style = Sb.type.small.copy(fontSize = 12.sp), color = Sb.colors.muted)
                }
            }
        }
    }
}
