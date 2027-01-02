package nl.sbase.dashboard.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.Shader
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
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Random
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb

/** `corner-shape: squircle` with [radius] as its `border-radius`: every corner follows x⁴ + y⁴ = 1. */
@Immutable
internal data class Squircle(val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(path(size, with(density) { radius.toPx() }))

    fun path(size: Size, radius: Float): Path {
        val (w, h) = size
        val r = minOf(radius, w / 2, h / 2)
        // Distances from the corner of two curves that meet halfway, fitted to within 0.04% of the radius.
        val a = r * (1 - 0.38f)
        val q = r * (1 - 0.8409f)
        val far = r * (1 - 0.6709f)
        val near = r * (1 - 1.0109f)
        return Path().apply {
            moveTo(w, r)
            lineTo(w, h - r)
            cubicTo(w, h - a, w - near, h - far, w - q, h - q)
            cubicTo(w - far, h - near, w - a, h, w - r, h)
            lineTo(r, h)
            cubicTo(a, h, far, h - near, q, h - q)
            cubicTo(near, h - far, 0f, h - a, 0f, h - r)
            lineTo(0f, r)
            cubicTo(0f, a, near, far, q, q)
            cubicTo(far, near, a, 0f, r, 0f)
            lineTo(w - r, 0f)
            cubicTo(w - a, 0f, w - far, near, w - q, q)
            cubicTo(w - near, far, w, a, w, r)
            close()
        }
    }
}

private const val GRAIN_SIDE = 160
private const val GRAIN_ALPHA = 0.045f

/** One tile of noise, the same on every start. */
private val noise: Bitmap by lazy {
    val random = Random(7)
    val pixels = IntArray(GRAIN_SIDE * GRAIN_SIDE) {
        val grey = (255 * (0.5 + 0.27 * random.nextGaussian())).toInt().coerceIn(0, 255)
        (0xFF shl 24) or (grey shl 16) or (grey shl 8) or grey
    }
    Bitmap.createBitmap(pixels, GRAIN_SIDE, GRAIN_SIDE, Bitmap.Config.ARGB_8888)
}

private fun noiseShader(density: Float) = BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
    filterMode = BitmapShader.FILTER_MODE_LINEAR
    setLocalMatrix(Matrix().apply { setScale(density, density) })
}

/** `dash-grain`: film grain that dithers the gradients, so their colour steps do not show as bands. */
internal fun Modifier.grain(fades: Boolean = false) = drawWithCache {
    val shader = noiseShader(density)
    val brush = ShaderBrush(
        if (!fades) shader else ComposeShader(
            shader, LinearGradient(0f, size.height * 0.55f, 0f, size.height * 0.95f, android.graphics.Color.BLACK, android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP),
            PorterDuff.Mode.DST_IN,
        ),
    )
    onDrawBehind { drawRect(brush, alpha = GRAIN_ALPHA) }
}

/** The ground of a tile: the card, a glow of the module in the corner, and grain. */
internal fun Modifier.tileGround(color: Color, card: Color) = drawWithCache {
    val reach = size.width * 0.9f
    val stretch = size.height * 1.2f / reach.coerceAtLeast(1f)
    val corner = Offset(size.width, size.height)
    val glow = Brush.radialGradient(0f to color.copy(alpha = 0.11f), 0.7f to color.copy(alpha = 0f), center = corner, radius = reach.coerceAtLeast(1f))
    onDrawBehind {
        drawRect(card)
        scale(1f, stretch, corner) { drawRect(glow, Offset(0f, size.height - size.height / stretch), Size(size.width, size.height / stretch)) }
    }
}.grain()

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
