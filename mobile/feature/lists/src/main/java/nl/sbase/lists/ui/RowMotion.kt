package nl.sbase.lists.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.round
import kotlin.math.round
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.Motion

private const val FADE = 120

/** Everything that moves in one row when it leaves: fill, wave, squash and collapse. `motion/choreography.ts` */
@Stable
internal class RowMotion {
    private val height = Animatable(1f)
    private val squash = Animatable(1f)
    private val seen = Animatable(1f)
    private val wave = Animatable(0f)
    private var clips by mutableStateOf(false)

    /** Whether the check is filled. */
    var checked by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)

    /** [onDust] is the moment the row falls apart. */
    suspend fun complete(calm: Boolean, lead: Int = 0, onDust: () -> Unit) {
        busy = true
        delay(lead.toLong())
        checked = true
        delay(Motion.FILL.toLong())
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

    /** The row stays after all, for example because the change could not be made. */
    suspend fun reset() {
        height.snapTo(1f)
        squash.snapTo(1f)
        seen.snapTo(1f)
        wave.snapTo(0f)
        clips = false
        checked = false
        busy = false
    }

    /** Put it around the whole row. */
    fun frame(color: () -> Color): Modifier = Modifier
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, (placeable.height * height.value).roundToInt().coerceAtLeast(0)) { placeable.place(0, 0) }
        }
        .graphicsLayer { clip = clips }
        .graphicsLayer {
            scaleY = Motion.SQUASH_SCALE + (1 - Motion.SQUASH_SCALE) * squash.value
            alpha = seen.value * (0.75f + 0.25f * squash.value.coerceAtMost(1f))
        }
        .drawWithContent {
            drawContent()
            if (wave.value > 0f) drawRect(color(), size = Size(size.width * wave.value, size.height), alpha = Motion.WAVE_ALPHA)
        }
}

/** Dust where a row or card was, drawn above everything else of the page. */
@Stable
internal class Bursts {
    internal data class Burst(val id: Int, val at: Rect, val color: Color)

    internal val all = mutableStateListOf<Burst>()

    /** [at] in the window. */
    fun add(at: Rect, color: Color) {
        all += Burst((all.lastOrNull()?.id ?: 0) + 1, at, color)
    }
}

@Composable
internal fun BurstLayer(bursts: Bursts, origin: () -> Offset) {
    for (burst in bursts.all) key(burst.id) {
        with(LocalDensity.current) {
            DustBurst(
                1, burst.color,
                Modifier.offset { (burst.at.topLeft - origin()).round() }.size(burst.at.width.toDp(), burst.at.height.toDp()),
            )
        }
        LaunchedEffect(Unit) {
            delay(800)
            bursts.all.removeAll { it.id == burst.id }
        }
    }
}
