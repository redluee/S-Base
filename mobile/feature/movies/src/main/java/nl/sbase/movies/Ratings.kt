package nl.sbase.movies

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** How the five shapes look and move: they differ between the log form, the page of a film and the first round of films. */
internal enum class Shapes(val box: Dp, val easing: Easing, val step: Int) {
    Log(56.dp, Motion.Press, 40), Detail(48.dp, Motion.Bounce, 0), Round(56.dp, Motion.Pop, 40),
}

/** Five shapes that grow up to the rating. Tap one, or slide over them. */
@Composable
internal fun RatingPicker(rating: Int?, onPick: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shapes: Shapes = Shapes.Log) {
    val haptics = rememberHaptics()
    val pick by rememberUpdatedState(onPick)
    var slid by remember { mutableIntStateOf(0) }
    val shown = if (slid > 0) slid else rating ?: 0
    fun at(x: Float, width: Int) = (x / width * 5).toInt().coerceIn(0, 4) + 1
    val name = t("movies.rating.group")
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = name }.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (slid > 0) pick(slid)
                    slid = 0
                },
                onDragCancel = { slid = 0 },
            ) { change, _ ->
                val next = at(change.position.x, size.width)
                if (next != slid) haptics.tick()
                slid = next
                change.consume()
            }
        },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (value in Rules.ratings) {
            val on = value <= shown
            val grown = animateFloatAsState(
                if (on) 1f else 0f, if (Sb.reducedMotion) snap() else tween(500, shapes.step * (value - 1), shapes.easing), label = "rating",
            )
            val amber = Mov.amber
            val faint = if (Sb.colors.isLight) 0.65f else 0.4f
            val label = t("movies.rating.value", "n" to value, "word" to Rules.word(value))
            val fill = when (shapes) {
                Shapes.Log -> Sb.colors.raised
                Shapes.Detail -> Color.Transparent
                Shapes.Round -> Sb.colors.surface
            }
            Box(
                Modifier.weight(1f, fill = false).size(shapes.box).tap(enabled, shape = CircleShape, scale = if (shapes == Shapes.Detail) 1f else 0.94f) {
                    haptics.tick()
                    onPick(value)
                }.background(fill, CircleShape).drawBehind {
                    drawCircle(amber.copy(alpha = (faint + (1 - faint) * grown.value).coerceIn(0f, 1f)), (10 + 10 * grown.value).coerceAtLeast(0f).dp.toPx())
                }.semantics {
                    contentDescription = label
                    selected = rating == value
                },
            )
        }
    }
}

/** The word and the large number above the shapes of the log form. */
@Composable
internal fun RatingHead(rating: Int?, word: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("movies.log.rating"))
        Text(word, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Say.name)
    }
    Text(
        buildAnnotatedString {
            append(rating?.toString() ?: "–")
            withStyle(SpanStyle(Sb.colors.muted, 22.sp, letterSpacing = 0.sp)) { append("/5") }
        },
        Modifier.clearAndSetSemantics { },
        style = Say.stat.copy(fontSize = 56.sp, lineHeight = 0.9.em, letterSpacing = (-0.03).em), color = if (rating == null) Sb.colors.muted else Mov.amber,
        maxLines = 1, softWrap = false,
    )
}
