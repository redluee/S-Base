package nl.sbase.core.ui

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The curves and times of the web app. A curve that ends above 1 overshoots, as it does there. */
object Motion {
    /** Tailwind: `ease-out`, `ease-in`, and the default of `transition-*`. */
    val Out = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    val In = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val InOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    /** CSS `ease`. */
    val Ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    /** `components/motion/choreography.ts`: EASE_OUT (also `--dash-ease`) and SPRING_EASING. */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val Spring = CubicBezierEasing(0.22f, 1.2f, 0.36f, 1f)
    /** `sheet-morph.ts`: sheets that slide or grow into place. */
    val Sheet = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    /** Module opening and tiles. */
    val Expo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val Back = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val Draw = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

    /** `finance.css` and `movies.css`. */
    val Press = CubicBezierEasing(0.34f, 1.8f, 0.64f, 1f)
    val Slide = CubicBezierEasing(0.34f, 1.45f, 0.64f, 1f)
    val Pop = CubicBezierEasing(0.34f, 1.6f, 0.64f, 1f)
    val Bounce = CubicBezierEasing(0.34f, 1.3f, 0.64f, 1f)
    val Exit = CubicBezierEasing(0.5f, 0f, 0.75f, 0f)
    val FinOut = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

    const val FILL = 120
    const val WAVE = 300
    const val SQUASH = 180
    const val DUST = 600
    const val COLLAPSE = 420
    const val GAP_OPEN = 240
    const val UNSQUASH = 180
    const val DRAIN = 300
    const val SWIPE_OUT = 180
    const val SQUASH_SCALE = 0.55f
    const val WAVE_ALPHA = 0.28f
    const val MORPH = 420
    const val ROLL = 320
}

/** How something comes in: from where, how long, along which curve. */
data class Entrance(
    val millis: Int,
    val easing: Easing,
    val x: Dp = 0.dp,
    val y: Dp = 0.dp,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val fades: Boolean = true,
    val fadeMillis: Int = millis,
    val fadeEasing: Easing = easing,
    val origin: TransformOrigin = TransformOrigin.Center,
) {
    companion object {
        /** `fin-screen`, `fin-rise`, `fin-swipe`, `fin-row` and their `mov-` twins. Mirror [x] for the other direction. */
        val Screen = Entrance(520, Motion.Bounce, x = 44.dp, fadeEasing = Motion.FinOut)
        val Rise = Entrance(820, Motion.Bounce, y = 12.dp, fadeEasing = Motion.FinOut)
        val Swipe = Entrance(820, Motion.Bounce, x = 56.dp, fadeEasing = Motion.FinOut)
        val Row = Entrance(460, Motion.Bounce, y = 14.dp, fadeEasing = Motion.FinOut)

        /** `cf-page > *` (delays 0, 50, 100, 150), `cf-grow`, `cf-widen`, `cf-pop`. */
        val Page = Entrance(620, Motion.Bounce, y = 12.dp, fadeMillis = 420, fadeEasing = Motion.FinOut)
        val Grow = Entrance(820, Motion.Bounce, scaleY = 0f, fades = false, origin = TransformOrigin(0.5f, 1f))
        val Widen = Entrance(900, Motion.FinOut, scaleX = 0f, fades = false, origin = TransformOrigin(0f, 0.5f))
        val Popped = Entrance(520, Motion.Pop, scaleX = 0.4f, scaleY = 0.4f)

        /** `dash-rise`, `dash-enter`, `dash-grow`. */
        val Tile = Entrance(500, Motion.EaseOut, y = 18.dp, scaleX = 0.96f, scaleY = 0.96f)
        val Heading = Entrance(500, Motion.EaseOut, y = 10.dp)
        val Bar = Entrance(600, Motion.Expo, scaleY = 0f, fades = false, origin = TransformOrigin(0.5f, 1f))

        /** `todo-fade-up`; the children of a sheet that grows; tw-animate-css `fade-in`, `zoom-in-95`, `slide-in-from-…-2`. */
        val FadeUp = Entrance(260, Motion.EaseOut, y = 6.dp)
        val Fade = Entrance(150, Motion.Ease)
        val Zoom = Entrance(150, Motion.Ease, scaleX = 0.95f, scaleY = 0.95f)
        val FromTop = Entrance(150, Motion.Ease, y = (-8).dp)
        val FromBottom = Entrance(150, Motion.Ease, y = 8.dp)
    }
}

/**
 * One look at a page or sheet. What came in during it does not come in again when it scrolls out of a lazy list and back, and what
 * scrolls into view is there already, as on a web page that is there as a whole. The next look plays everything again.
 */
internal class Visit {
    val id = next++
    private var scrolledAt = 0L
    val isScrolling get() = SystemClock.uptimeMillis() - scrolledAt < SCROLLING

    val watch = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (consumed.y != 0f) scrolledAt = SystemClock.uptimeMillis()
            return Offset.Zero
        }
    }

    private companion object {
        const val SCROLLING = 120L
        var next = 1
    }
}

internal val LocalVisit = staticCompositionLocalOf { Visit() }

/**
 * Plays [entrance] when the element first appears in this visit of the page, after [delay] ms. Give a [key] to play again for other
 * content, such as another period of a chart.
 */
@Composable
fun Modifier.enter(entrance: Entrance, delay: Int = 0, key: Any? = null): Modifier {
    val calm = Sb.reducedMotion
    val visit = LocalVisit.current
    var seen by rememberSaveable(key?.toString()) { mutableIntStateOf(0) }
    val time = remember(key, visit) { Animatable(if (seen == visit.id || visit.isScrolling) 1f else 0f) }
    LaunchedEffect(key, visit) {
        seen = visit.id
        if (time.value >= 1f) return@LaunchedEffect
        if (calm) time.snapTo(1f) else time.animateTo(1f, tween(maxOf(entrance.millis, entrance.fadeMillis), delay, LinearEasing))
    }
    if (calm) return this
    return graphicsLayer {
        val now = time.value
        if (now >= 1f) return@graphicsLayer
        val length = maxOf(entrance.millis, entrance.fadeMillis)
        val at = entrance.easing.transform((now * length / entrance.millis).coerceAtMost(1f))
        translationX = entrance.x.toPx() * (1 - at)
        translationY = entrance.y.toPx() * (1 - at)
        scaleX = entrance.scaleX + (1 - entrance.scaleX) * at
        scaleY = entrance.scaleY + (1 - entrance.scaleY) * at
        transformOrigin = entrance.origin
        if (entrance.fades) alpha = entrance.fadeEasing.transform((now * length / entrance.fadeMillis).coerceAtMost(1f)).coerceIn(0f, 1f)
    }
}

/** An element that a sheet or block can grow out of: put [anchor] on it, and give [take] to `SbSheet(origin = …)`. */
class OriginAnchor internal constructor() {
    internal var bounds = Rect.Zero

    /** Where the element is now. [color] is its fill, when it has one of its own. */
    fun take(radius: Dp, color: Color? = null) = Origin(bounds, radius, color)
}

data class Origin(val bounds: Rect, val radius: Dp, val color: Color? = null)

@Composable
fun rememberOriginAnchor() = remember { OriginAnchor() }

fun Modifier.anchor(anchor: OriginAnchor) = onGloballyPositioned { anchor.bounds = it.boundsInWindow() }
