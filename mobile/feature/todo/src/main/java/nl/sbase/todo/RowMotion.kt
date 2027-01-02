package nl.sbase.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.ui.Motion

/** CSS `ease-out`, which the web gives to `.animate()`. Tailwind's `ease-out` is `Motion.Out`. */
internal val CssEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

private const val OPEN = 340
private const val RISE = 380
private const val RISE_DELAY = 70
private const val GLOW = 1100
private const val GLOW_ALPHA = 0.16f
private const val FADE = 120

/** How a row comes into the list. */
internal enum class Arrival { None, Grows, Flies, Returns }

/**
 * Everything that moves in one row: fill, wave, squash and collapse when it is completed, the same backwards when that is
 * undone, and growing open when it is new. `motion/choreography.ts`, `motion/row-animations.ts` and `todo/row-enter.tsx`.
 */
@Stable
internal class RowMotion(private val arrival: Arrival) {
    private val starts = arrival != Arrival.None
    private val height = Animatable(if (starts) 0f else 1f)
    private val squash = Animatable(if (arrival == Arrival.Returns) 0f else 1f)
    private val seen = Animatable(1f)
    private val wave = Animatable(if (arrival == Arrival.Returns) 1f else 0f)
    private val rise = Animatable(if (arrival == Arrival.Grows) 0f else 1f)
    private val glow = Animatable(0f)
    private var landed by mutableStateOf(arrival != Arrival.Flies)
    private var clips by mutableStateOf(starts)

    /** How high the row is when it is open, in pixels. */
    var full = 0
        private set

    /** Whether the check is filled. */
    var checked by mutableStateOf(arrival == Arrival.Returns)
        private set
    var busy by mutableStateOf(arrival == Arrival.Returns)

    suspend fun arrive() {
        when (arrival) {
            Arrival.None -> return
            Arrival.Returns -> {
                height.animateTo(1f, tween(Motion.GAP_OPEN, easing = Motion.Spring))
                squash.animateTo(1f, tween(Motion.UNSQUASH, easing = Motion.Spring))
                wave.animateTo(0f, tween(Motion.DRAIN, easing = Motion.EaseOut))
                checked = false
                busy = false
            }
            Arrival.Grows, Arrival.Flies -> coroutineScope {
                val flies = arrival == Arrival.Flies
                launch { height.animateTo(1f, tween(OPEN, easing = Motion.EaseOut)) }
                launch { rise.animateTo(1f, tween(RISE, RISE_DELAY, LinearEasing)) }
                delay(if (flies) FLIGHT.toLong() else RISE_DELAY.toLong())
                landed = true
                val hold = if (flies) 0f else 0.3f
                glow.animateTo(1f, tween(GLOW, easing = LinearEasing)) { glowNow = GLOW_ALPHA * (1 - ((CssEaseOut.transform(value) - hold) / (1 - hold)).coerceIn(0f, 1f)) }
                glowNow = 0f
            }
        }
        clips = false
    }

    private var glowNow by mutableFloatStateOf(0f)

    /** Plays the choreography. [onDust] is the moment the row falls apart. */
    suspend fun complete(calm: Boolean, lead: Int = 0, onDust: () -> Unit) {
        busy = true
        delay(lead.toLong())
        checked = true
        delay(Motion.FILL.toLong())
        wave.snapTo(0f)
        wave.animateTo(1f, tween(Motion.WAVE, easing = Motion.EaseOut))
        squash.animateTo(0f, tween(Motion.SQUASH, easing = Motion.EaseOut))
        if (!calm) onDust()
        collapse()
    }

    suspend fun collapse() = coroutineScope {
        busy = true
        clips = true
        launch { seen.animateTo(0f, tween(FADE, easing = Motion.EaseOut)) }
        height.animateTo(0f, tween(Motion.COLLAPSE, easing = Motion.Spring))
    }

    /** Put it around the whole row, [color] is that of its category. */
    fun frame(color: () -> Color): Modifier = Modifier
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            full = placeable.height
            layout(placeable.width, (placeable.height * height.value).roundToInt().coerceAtLeast(0)) { placeable.place(0, 0) }
        }
        .graphicsLayer { clip = clips }
        .drawBehind { if (glowNow > 0f) drawRect(color(), alpha = glowNow) }
        .graphicsLayer {
            val up = Motion.Spring.transform(rise.value)
            translationY = (-10).dp.toPx() * (1 - up)
            scaleX = 0.97f + 0.03f * up
            scaleY = scaleX * (Motion.SQUASH_SCALE + (1 - Motion.SQUASH_SCALE) * squash.value)
            this.alpha = if (!landed) 0f else up.coerceIn(0f, 1f) * seen.value * (0.75f + 0.25f * squash.value.coerceAtMost(1f))
        }
        .drawWithContent {
            drawContent()
            if (wave.value > 0f) drawRect(color(), size = Size(size.width * wave.value, size.height), alpha = Motion.WAVE_ALPHA)
        }
}
