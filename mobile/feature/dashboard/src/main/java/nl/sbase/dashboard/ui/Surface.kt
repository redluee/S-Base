package nl.sbase.dashboard.ui

import nl.sbase.core.ui.grain
import nl.sbase.core.ui.Squircle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb

/** The ground of a tile: the card, a glow of the module in the corner, and in the dark theme grain. */
internal fun Modifier.tileGround(color: Color, card: Color, grainy: Boolean) = drawWithCache {
    val reach = size.width * 0.9f
    val stretch = size.height * 1.2f / reach.coerceAtLeast(1f)
    val corner = Offset(size.width, size.height)
    val glow = Brush.radialGradient(0f to color.copy(alpha = 0.11f), 0.7f to color.copy(alpha = 0f), center = corner, radius = reach.coerceAtLeast(1f))
    onDrawBehind {
        drawRect(card)
        scale(1f, stretch, corner) { drawRect(glow, Offset(0f, size.height - size.height / stretch), Size(size.width, size.height / stretch)) }
    }
}.then(if (grainy) Modifier.grain() else Modifier)

/** The clock of one entrance of the page. Everything that comes in reads it while drawing. */
@Stable
internal class Arrival(private val clock: Animatable<Float, *>) {
    fun at(delay: Int, length: Int, easing: Easing): Float = easing.transform(((clock.value - delay) / length).coerceIn(0f, 1f))
}

/** Longer than the whole entrance, charts included. */
private const val ARRIVAL_MS = 2_000

/** Starts when the page is there and [ready]; every time it is opened, as on the web. */
@Composable
internal fun rememberArrival(ready: Boolean = true): Arrival {
    val clock = remember { Animatable(0f) }
    val calm = Sb.reducedMotion
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (calm) clock.snapTo(ARRIVAL_MS.toFloat()) else clock.animateTo(ARRIVAL_MS.toFloat(), tween(ARRIVAL_MS, easing = LinearEasing))
    }
    return remember { Arrival(clock) }
}

internal fun Modifier.arrives(arrival: Arrival, entrance: Entrance, delay: Int) = graphicsLayer {
    val at = arrival.at(delay, entrance.millis, entrance.easing)
    alpha = at
    translationY = entrance.y.toPx() * (1 - at)
    scaleX = entrance.scaleX + (1 - entrance.scaleX) * at
    scaleY = entrance.scaleY + (1 - entrance.scaleY) * at
}

/** When the tile comes in; its chart follows from there. */
@Immutable
internal class TileEntrance(val arrival: Arrival, val delay: Int)

internal val LocalTileEntrance = staticCompositionLocalOf<TileEntrance?> { null }

/** Later tiles do not keep the page waiting: they come in with the tenth. */
internal fun tileDelay(index: Int) = 100 + minOf(index, 9) * 45

internal val TileShape = Squircle(44.dp)
