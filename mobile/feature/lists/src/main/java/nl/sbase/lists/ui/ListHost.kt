package nl.sbase.lists.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb

private const val CLOSING = 336
private const val FADING = 160
private const val CONTENT_IN = 240
private const val CONTENT_DELAY = 140
private const val CONTENT_OUT = 120

/** The page of a list growing out of its tile and back into it. `home/list-host.tsx` */
@Stable
internal class PageMotion {
    /** The list on the page, also while it closes. */
    var shown by mutableStateOf<String?>(null)
    private val time = Animatable(1f)
    private var closing by mutableStateOf(false)
    private var morphs by mutableStateOf(false)
    var tile: Rect? = null
        private set

    suspend fun open(id: String, from: Rect?, calm: Boolean, atOnce: Boolean) {
        closing = false
        tile = from
        morphs = from != null && !calm && !atOnce
        if (!atOnce) time.snapTo(0f)
        shown = id
        time.animateTo(1f, tween(if (morphs) Motion.MORPH else FADING, easing = LinearEasing))
    }

    suspend fun close(to: Rect?, calm: Boolean) {
        if (shown == null) return
        tile = to
        morphs = to != null && !calm
        closing = true
        time.snapTo(0f)
        time.animateTo(1f, tween(if (morphs) CLOSING else FADING, easing = LinearEasing))
        shown = null
        closing = false
    }

    /** 0 is the tile and 1 the whole page. */
    val at: Float get() {
        if (!morphs) return 1f
        val eased = Motion.Sheet.transform(time.value)
        return if (closing) 1 - eased else eased
    }
    val alpha: Float get() = if (morphs) 1f else Motion.Sheet.transform(time.value).let { if (closing) 1 - it else it }
    val content: Float get() = when {
        !morphs -> 1f
        closing -> 1 - Motion.Sheet.transform((time.value * CLOSING / CONTENT_OUT).coerceAtMost(1f))
        else -> Motion.Sheet.transform(((time.value * Motion.MORPH - CONTENT_DELAY) / CONTENT_IN).coerceIn(0f, 1f))
    }
}

@Composable
internal fun rememberPageMotion(open: String?): PageMotion {
    val here = LocalHere.current
    val calm = Sb.reducedMotion
    val motion = remember { PageMotion().apply { shown = open } }
    LaunchedEffect(open) {
        val before = motion.shown
        if (open == null) motion.close(before?.let { here.ui.places[it] }, calm)
        else {
            here.ui.markOpened()
            motion.open(open, here.ui.places[open].takeIf { before == null }, calm, atOnce = before == open)
        }
    }
    return motion
}

@Composable
internal fun ListHost(motion: PageMotion) {
    val here = LocalHere.current
    val kept = rememberSaveableStateHolder()
    val id = motion.shown ?: return
    // The last version stays on the screen while the page of a removed list goes.
    var last by remember(id) { mutableStateOf(here.index.list(id)) }
    val list = here.index.list(id) ?: last ?: return
    LaunchedEffect(list) { last = list }
    val corner = remember { arrayOf(Offset.Zero) }
    val from = Sb.colors.surface
    val to = Sb.colors.background
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { at -> at.parentLayoutCoordinates?.let { corner[0] = it.positionInWindow() } }.graphicsLayer {
            val tile = motion.tile?.translate(-corner[0]) ?: Rect(Offset.Zero, size)
            val at = motion.at
            alpha = motion.alpha
            if (at < 1f) {
                translationX = tile.left * (1 - at)
                translationY = tile.top * (1 - at)
                clip = true
                shape = MorphShape(tile.size, 16.dp.toPx(), 0f, at)
            }
        }.drawBehind { drawRect(lerp(from, to, motion.at)) }.pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = list.name },
    ) { Box(Modifier.fillMaxSize().graphicsLayer { alpha = motion.content }) { kept.SaveableStateProvider(id) { ListPage(list) } } }
}
