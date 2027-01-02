package nl.sbase.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.graphics.Shader
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import java.util.Random

/** `corner-shape: squircle` with [radius] as its `border-radius`: every corner follows x⁴ + y⁴ = 1. */
@Immutable
data class Squircle(val radius: Dp) : Shape {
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
fun Modifier.grain(fades: Boolean = false) = drawWithCache {
    val shader = noiseShader(density)
    val brush = ShaderBrush(
        if (!fades) shader else ComposeShader(
            shader, LinearGradient(0f, size.height * 0.55f, 0f, size.height * 0.95f, android.graphics.Color.BLACK, android.graphics.Color.TRANSPARENT, Shader.TileMode.CLAMP),
            PorterDuff.Mode.DST_IN,
        ),
    )
    onDrawBehind { drawRect(brush, alpha = GRAIN_ALPHA) }
}
