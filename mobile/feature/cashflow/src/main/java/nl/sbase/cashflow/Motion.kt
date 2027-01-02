package nl.sbase.cashflow

import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.semantics.text
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import kotlin.Int
import kotlin.math.pow
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb

/**
 * One look at a page or window. What came in during it does not come in again when it scrolls out of a lazy list and back,
 * and what scrolls into view is there already, as on a page that is there as a whole. Another look plays everything again.
 */
class Visit(private val list: LazyListState? = null) {
    internal val seen = HashSet<Any>()
    internal val isScrolling get() = list?.isScrollInProgress == true
}

val LocalVisit = staticCompositionLocalOf { Visit() }

/** Plays [entrance] when the element appears. With [always] also when it appeared before in this [Visit], as what is unfolded does. */
@Composable
fun Modifier.comesIn(entrance: Entrance, delay: Int = 0, always: Boolean = false): Modifier {
    if (Sb.reducedMotion) return this
    val visit = LocalVisit.current
    val id = currentCompositeKeyHashCode
    val length = maxOf(entrance.millis, entrance.fadeMillis)
    val time = remember(visit) { Animatable(if (always || id !in visit.seen && !visit.isScrolling) 0f else 1f) }
    LaunchedEffect(time) {
        visit.seen += id
        if (time.value < 1f) time.animateTo(1f, tween(length, delay, LinearEasing))
    }
    return graphicsLayer {
        val now = time.value * length
        if (now >= length) return@graphicsLayer
        val at = entrance.easing.transform((now / entrance.millis).coerceAtMost(1f))
        translationX = entrance.x.toPx() * (1 - at)
        translationY = entrance.y.toPx() * (1 - at)
        scaleX = entrance.scaleX + (1 - entrance.scaleX) * at
        scaleY = entrance.scaleY + (1 - entrance.scaleY) * at
        transformOrigin = entrance.origin
        if (entrance.fades) alpha = entrance.fadeEasing.transform((now / entrance.fadeMillis).coerceAtMost(1f)).coerceIn(0f, 1f)
    }
}

/** A part of a page: `.cf-page > *`. */
@Composable
fun Modifier.part(index: Int) = comesIn(Entrance.Page, minOf(index, 3) * 50)

/** A row of a list: `cf-row`. */
@Composable
fun Modifier.rowComesIn(index: Int) = comesIn(Entrance.Row, minOf(index, 12) * 28)

/** A row that slides to its new place in the list: `use-list-flip.ts`. */
@Composable
fun LazyItemScope.slides(): Modifier =
    if (Sb.reducedMotion) Modifier else Modifier.animateItem(null, tween(360, easing = Motion.EaseOut), tween(200, easing = Motion.In))

private const val COUNTING = 820
private val Cubic = Easing { 1 - (1 - it).pow(3) }

/** An amount that counts up when it comes into view and on to its next value after that: `animated-euro.tsx`. */
@Composable
fun Amount(amount: Double, modifier: Modifier = Modifier, style: TextStyle = Sb.type.number, color: Color = Sb.colors.text) {
    val visit = LocalVisit.current
    val id = currentCompositeKeyHashCode
    val calm = Sb.reducedMotion
    val shown = remember(visit) { mutableDoubleStateOf(if (calm || id in visit.seen) amount else 0.0) }
    LaunchedEffect(visit, amount) {
        visit.seen += id
        val from = shown.doubleValue
        if (from != amount && !calm) Animatable(0f).animateTo(1f, tween(COUNTING, easing = Cubic)) { shown.doubleValue = from + (amount - from) * value }
        shown.doubleValue = amount
    }
    Text(
        euro(roundToCents(shown.doubleValue)), modifier.clearAndSetSemantics { text = AnnotatedString(euro(amount)) }.lineOf(style), style = style, color = color,
        maxLines = 1, softWrap = false,
    )
}

/** How far the letters of the display font go up minus how far they go down, halved, as a part of the size. */
private const val ABOVE_MIDDLE = 0.346f

/** The height and baseline that the style asks for. Android makes a line with a euro sign higher, as if it came from another font. */
private fun Modifier.lineOf(style: TextStyle) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val size = style.fontSize.toPx()
    val height = if (style.lineHeight.isEm) size * style.lineHeight.value else style.lineHeight.toPx()
    val baseline = height / 2 + size * ABOVE_MIDDLE
    layout(placeable.width, height.roundToInt(), mapOf(FirstBaseline to baseline.roundToInt())) {
        placeable.place(0, (baseline - placeable[FirstBaseline]).roundToInt())
    }
}
