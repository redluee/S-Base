package nl.sbase.todo

import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Origin
import nl.sbase.core.ui.Sb

internal const val FLIGHT = 520
private const val LANDING = 160
private const val FRESH = 2_000
private val ROW_RADIUS = 12.dp

/** A new task on its way from the button that added it to its row: `todo/task-launch.ts`. */
internal class Flight(val line: TaskLine, val from: Origin, val to: Rect)

internal object Flights {
    private class Launch(val id: Long, val from: Origin, val at: Long)

    private var launch: Launch? = null
    var flight by mutableStateOf<Flight?>(null)

    fun arm(id: Long, from: Origin) {
        launch = Launch(id, from, SystemClock.uptimeMillis())
    }

    fun take(id: Long): Origin? = launch?.takeIf { it.id == id && SystemClock.uptimeMillis() - it.at < FRESH }?.from.also { if (it != null) launch = null }
}

/** From the size and corners of [from] to those of the element itself, held at the top left. `motion/sheet-morph.ts` */
internal class MorphShape(private val from: Size, private val corner: Float, private val end: Float, private val at: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val width = minOf(from.width, size.width)
        val height = minOf(from.height, size.height)
        val start = minOf(corner, width / 2, height / 2)
        return Outline.Rounded(RoundRect(0f, 0f, lerp(width, size.width, at), lerp(height, size.height, at), CornerRadius(lerp(start, end, at))))
    }
}

/** Draws the flight above everything, also above the sheet it is called from. */
@Composable
internal fun FlightLayer() {
    val flight = Flights.flight ?: return
    val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    key(flight) {
        Popup(remember { TopLeft }, properties = PopupProperties(flags, usePlatformDefaultWidth = false)) { FlyingRow(flight) }
    }
    DisposableEffect(Unit) { onDispose { Flights.flight = null } }
}

private object TopLeft : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

@Composable
private fun FlyingRow(flight: Flight) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(flight) {
        time.animateTo(FLIGHT + LANDING.toFloat(), tween(FLIGHT + LANDING, easing = LinearEasing))
        if (Flights.flight === flight) Flights.flight = null
    }
    val surface = Sb.colors.surface
    val (from, to) = flight.from to flight.to
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        Box(
            Modifier.width(with(LocalDensity.current) { to.width.toDp() }).graphicsLayer {
                val at = Motion.Sheet.transform((time.value / FLIGHT).coerceAtMost(1f))
                translationX = lerp(from.bounds.left, to.left, at)
                translationY = lerp(from.bounds.top, to.top, at)
                shape = MorphShape(from.bounds.size, from.radius.toPx(), ROW_RADIUS.toPx(), at)
                clip = true
                alpha = 1 - CssEaseOut.transform(((time.value - FLIGHT) / LANDING).coerceIn(0f, 1f))
            }.drawBehind {
                val at = Motion.EaseOut.transform((time.value / (FLIGHT * 0.7f)).coerceAtMost(1f))
                drawRect(androidx.compose.ui.graphics.lerp(from.color ?: surface, surface, ((at - 0.2f) / 0.8f).coerceIn(0f, 1f)))
            },
        ) {
            Box(
                Modifier.graphicsLayer { alpha = ((Motion.EaseOut.transform((time.value / FLIGHT).coerceAtMost(1f)) - 0.35f) / 0.65f).coerceIn(0f, 1f) },
            ) { TaskLineContent(flight.line, checked = false, busy = true, {}, {}) }
        }
    }
}
