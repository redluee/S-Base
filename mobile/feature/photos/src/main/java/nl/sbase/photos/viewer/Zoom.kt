package nl.sbase.photos.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import kotlin.math.abs
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nl.sbase.core.ui.Motion

const val MAX_ZOOM = 5f
const val TAP_ZOOM = 2.5f

/** Where a photo is when it is scaled around the middle of the screen: never further than its own edges. */
data class Zoom(val scale: Float = 1f, val offset: Offset = Offset.Zero) {
    fun clamp(stage: Size, photo: Size): Zoom {
        val size = scale.coerceIn(1f, MAX_ZOOM)
        val x = ((photo.width * size - stage.width) / 2).coerceAtLeast(0f)
        val y = ((photo.height * size - stage.height) / 2).coerceAtLeast(0f)
        return Zoom(size, Offset(offset.x.coerceIn(-x, x), offset.y.coerceIn(-y, y)))
    }

    /** Zooms while the point [at] stays where it is, measured from the middle of the stage. */
    fun around(at: Offset, factor: Float): Zoom {
        val next = (scale * factor).coerceIn(1f, MAX_ZOOM)
        return Zoom(next, at - (at - offset) * (next / scale))
    }
}

/** The size of a photo that fits inside [stage]. */
fun fitted(stage: Size, width: Int, height: Int): Size {
    if (width <= 0 || height <= 0 || stage.minDimension <= 0) return stage
    val scale = minOf(stage.width / width, stage.height / height)
    return Size(width * scale, height * scale)
}

enum class Pull { Close, Details }

/** Past a fifth of the screen, or a short flick. */
fun pullOf(distance: Float, velocity: Float, height: Float): Pull? = when {
    distance > height * 0.18f || distance > 0 && velocity > 1_400 -> Pull.Close
    distance < -height * 0.1f || distance < 0 && velocity < -1_200 -> Pull.Details
    else -> null
}

@Stable
class StageState {
    var zoom by mutableStateOf(Zoom())
    var pull by mutableFloatStateOf(0f)
    var size by mutableStateOf(Size.Zero)
    /** 0 while the photo is in place, 1 when it is about to close. */
    val leaving get() = if (size.height <= 0) 0f else (pull / (size.height * 0.5f)).coerceIn(0f, 1f)
}

/**
 * Everything fingers do with one photo: pinch, drag when zoomed in, double tap, and pulling it down (close) or up
 * (details). A drag sideways is left to the pager, also when a zoomed photo is at its edge.
 */
@Composable
fun Modifier.photoStage(state: StageState, width: Int, height: Int, zooms: Boolean, onTap: () -> Unit, onPull: (Pull) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val settle = remember { Animatable(0f) }
    val tap by rememberUpdatedState(onTap)
    val pulled by rememberUpdatedState(onPull)
    fun photo() = fitted(state.size, width, height)
    fun animate(from: Zoom, to: Zoom) = scope.launch {
        settle.snapTo(0f)
        settle.animateTo(1f, tween(200, easing = Motion.EaseOut)) {
            state.zoom = Zoom(from.scale + (to.scale - from.scale) * value, from.offset + (to.offset - from.offset) * value)
        }
    }
    return onSizeChanged { state.size = it.toSize() }
        .pointerInput(zooms, width, height) {
            detectTapGestures(
                onDoubleTap = if (!zooms) null else { at ->
                    val target = if (state.zoom.scale > 1.05f) Zoom() else Zoom().around(at - Offset(size.width / 2f, size.height / 2f), TAP_ZOOM)
                    animate(state.zoom, target.clamp(state.size, photo()))
                },
            ) { tap() }
        }
        .pointerInput(zooms, width, height) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                scope.launch { settle.stop() }
                val tracker = VelocityTracker()
                var total = Offset.Zero
                var mode = 0
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val down = event.changes.filter { it.pressed }
                    if (down.isEmpty()) break
                    if (down.size > 1) {
                        if (!zooms) continue
                        mode = PINCH
                        val middle = event.calculateCentroid(useCurrent = false) - Offset(size.width / 2f, size.height / 2f)
                        val next = state.zoom.around(middle, event.calculateZoom())
                        state.zoom = next.copy(offset = next.offset + event.calculatePan()).clamp(state.size, photo())
                        event.changes.forEach { it.consume() }
                        continue
                    }
                    val change = down.first()
                    val move = change.positionChange()
                    total += move
                    tracker.addPointerInputChange(change)
                    if (mode == 0 && total.getDistance() > viewConfiguration.touchSlop) mode = when {
                        state.zoom.scale > 1.01f -> {
                            val edge = (photo().width * state.zoom.scale - state.size.width) / 2
                            val stuck = abs(total.x) > abs(total.y) && (total.x > 0 && state.zoom.offset.x >= edge - 1 || total.x < 0 && state.zoom.offset.x <= 1 - edge)
                            if (stuck) PAGE else PAN
                        }
                        abs(total.y) > abs(total.x) * 1.2f && !change.isConsumed -> PULL
                        else -> PAGE
                    }
                    when (mode) {
                        PAN, PINCH -> if (state.zoom.scale > 1.01f) {
                            state.zoom = state.zoom.copy(offset = state.zoom.offset + move).clamp(state.size, photo())
                            change.consume()
                        }
                        PULL -> {
                            state.pull += if (state.pull + move.y < 0) move.y * 0.5f else move.y
                            change.consume()
                        }
                    }
                }
                val velocity = tracker.calculateVelocity()
                if (mode == PAN && state.zoom.scale > 1.01f) {
                    val flung = state.zoom.copy(offset = state.zoom.offset + Offset(velocity.x, velocity.y) * 0.14f).clamp(state.size, photo())
                    animate(state.zoom, flung)
                }
                if (mode == PULL) {
                    val result = pullOf(state.pull, velocity.y, state.size.height)
                    if (result != null) pulled(result)
                    if (result != Pull.Close) scope.launch {
                        val from = state.pull
                        settle.snapTo(0f)
                        settle.animateTo(1f, tween(200, easing = Motion.EaseOut)) { state.pull = from * (1 - value) }
                    }
                }
            }
        }
        .graphicsLayer {
            val shrink = 1f - 0.18f * state.leaving
            scaleX = state.zoom.scale * shrink
            scaleY = state.zoom.scale * shrink
            translationX = state.zoom.offset.x
            translationY = state.zoom.offset.y + state.pull
        }
}

private const val PAGE = 1
private const val PAN = 2
private const val PINCH = 3
private const val PULL = 4
