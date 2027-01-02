package nl.sbase.finance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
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
import kotlin.Unit
import kotlin.math.roundToInt
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics

/** The day under the finger. Read it as deep in the tree as possible: it changes with every movement. */
@Stable
internal class Scrub {
    var index by mutableIntStateOf(0)
    var isActive by mutableStateOf(false)
}

private val GUTTER = 60.dp
private val CARD = 180.dp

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
    onCard: Boolean = false,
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
        progress.animateTo(1f, tween(TWEEN_MS, easing = EaseBack))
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
    val shown = animateFloatAsState(if (scrub.isActive) 1f else 0f, tween(200, easing = Motion.Press), label = "scrubShown")
    val line = animateFloatAsState(if (scrub.isActive) 1f else 0f, tween(200, easing = Motion.InOut), label = "scrubLine")
    val grown = animateFloatAsState(if (scrub.isActive || calm) 1f else 0.85f, tween(460, easing = Motion.Press), label = "scrubGrown")
    val scaleIn = remember(first, values.size) { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(scaleIn) { scaleIn.animateTo(1f, tween(TWEEN_MS, easing = Motion.FinOut)) }
    val spoken = "${Days.label(first.plusDays(index.toLong()))}, ${Money.exact(values[index])}"

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.fillMaxWidth().layout { content, room ->
            val height = (room.maxWidth / 1.25f).roundToInt().coerceAtMost(440.dp.roundToPx())
            val placed = content.measure(room.copy(minHeight = height, maxHeight = height))
            layout(placed.width, height) { placed.place(0, 0) }
        }) {
            val measurer = rememberTextMeasurer()
            val tickStyle = TextStyle(
                fontFamily = Sb.type.tiny.fontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Sb.colors.subtle, fontFeatureSettings = "tnum",
            )
            val accent = Sb.colors.accent
            val page = if (onCard) Sb.colors.surface else Sb.colors.background
            val text = Sb.colors.text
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
                val top = size.height * 0.06f
                val bottom = size.height * 0.995f
                fun y(part: Float) = top + part * (bottom - top)
                val places = mixed(from, to, progress.value)
                for (tick in scale.ticks) {
                    val at = y(scale.place(tick.toDouble()))
                    drawLine(FinColors.grid.copy(alpha = FinColors.grid.alpha * scaleIn.value), Offset(0f, at), Offset(width, at), 1.dp.toPx())
                    val tag = measurer.measure(Money.axis(tick), tickStyle)
                    drawText(tag, alpha = scaleIn.value, topLeft = Offset(width + 22.dp.toPx(), at - tag.size.height / 2))
                }
                val path = Path()
                for (place in places.indices) {
                    val x = width * place / (places.size - 1)
                    if (place == 0) path.moveTo(x, y(places[0])) else path.lineTo(x, y(places[place]))
                }
                val area = Path().apply {
                    addPath(path)
                    lineTo(width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(area, Brush.verticalGradient(0f to accent.copy(alpha = 0.5f), 0.6f to accent.copy(alpha = 0.12f), 1f to accent.copy(alpha = 0f)))
                drawLine(
                    FinColors.dash, Offset(0f, y(places[0])), Offset(width, y(places[0])), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                )
                drawPath(path, accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val last = Offset(width, y(places.last()))
                drawCircle(accent.copy(alpha = 0.18f), 18.dp.toPx(), last)
                drawCircle(page, 11.dp.toPx(), last)
                drawCircle(accent, 7.dp.toPx(), last)
                if (shown.value > 0f || line.value > 0f) {
                    val fraction = fractionOf(index, values.size)
                    val at = Offset(width * fraction, y(places.at(fraction)))
                    drawLine(FinColors.cursor.copy(alpha = FinColors.cursor.alpha * line.value), Offset(at.x, 0f), Offset(at.x, size.height), 2.dp.toPx())
                    val seen = shown.value.coerceIn(0f, 1f)
                    drawCircle(accent.copy(alpha = 0.2f * seen), 17.dp.toPx() * grown.value, at)
                    drawCircle(accent.copy(alpha = seen), 9.dp.toPx() * grown.value, at)
                    drawCircle(text.copy(alpha = seen), 5.dp.toPx() * grown.value, at)
                }
            }
            if (scrub.isActive || shown.value > 0f) {
                val date = first.plusDays(index.toLong())
                DayCard(
                    date, values[index], rowsOn?.let { find -> remember(date, find) { find(date).filterNot { it.internalTransfer } } },
                    Modifier.graphicsLayer {
                        alpha = shown.value.coerceIn(0f, 1f)
                        scaleX = grown.value
                        scaleY = grown.value
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    },
                    fraction = { fractionOf(index, values.size) },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(end = GUTTER), horizontalArrangement = Arrangement.SpaceBetween) {
            val style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold)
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
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val room = constraints.maxWidth
            Column(
                modifier.offset {
                    val x = room * fraction()
                    val card = CARD.roundToPx()
                    val place = if (fraction() < 0.5f) x + 16.dp.toPx() else x - card - 16.dp.toPx()
                    IntOffset(place.roundToInt().coerceIn(0, (room - card).coerceAtLeast(0)), 0)
                }.width(CARD).background(FinColors.tooltip, shape).border(1.dp, FinColors.hairline, shape).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val small = Say.tiny.copy(fontWeight = FontWeight.Medium)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(Days.label(date), style = small.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.muted)
                    Figure(Money.exact(balance), Num.stat)
                }
                if (rows != null) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.padding(bottom = 2.dp).fillMaxWidth().height(1.dp).background(FinColors.hairline))
                    if (rows.isEmpty()) Text(t("finance.overview.noTransactions"), style = small, color = Sb.colors.muted)
                    for (row in rows.take(3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(row.name.ifBlank { row.description }, Modifier.weight(1f), style = small, color = FinColors.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            Money.signed(row.amountCents), style = small.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = if (row.amountCents > 0) Sb.colors.accent else FinColors.soft, maxLines = 1,
                        )
                    }
                    if (rows.size > 3) Text(t("finance.overview.more", "count" to rows.size - 3), style = small, color = Sb.colors.muted)
                }
            }
        }
    }
}
