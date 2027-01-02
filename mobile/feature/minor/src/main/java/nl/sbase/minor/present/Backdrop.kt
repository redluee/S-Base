package nl.sbase.minor.present

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt
import kotlinx.coroutines.flow.map
import nl.sbase.core.ui.Sb

private class Blob(val top: Float, val left: Float, val size: Float, val alpha: Float)

private val BACKDROPS = listOf(
    Blob(.18f, .18f, 680f, .44f) to Blob(.76f, .80f, 720f, .36f),
    Blob(.16f, .82f, 700f, .48f) to Blob(.78f, .16f, 640f, .38f),
    Blob(.74f, .78f, 720f, .46f) to Blob(.20f, .28f, 620f, .38f),
    Blob(.45f, .86f, 680f, .48f) to Blob(.15f, .14f, 620f, .38f),
    Blob(.80f, .48f, 700f, .48f) to Blob(.15f, .70f, 620f, .38f),
    Blob(.50f, .12f, 660f, .45f) to Blob(.18f, .76f, 720f, .38f),
    Blob(.68f, .24f, 680f, .46f) to Blob(.26f, .76f, 700f, .36f),
    Blob(.16f, .50f, 680f, .46f) to Blob(.76f, .82f, 680f, .36f),
)

private fun backdropOf(code: String) = when (code.uppercase()) {
    "INTRO" -> 0
    "US" -> 1
    "RS" -> 2
    "LS" -> 3
    "BUG", "FIX" -> 4
    "TECH", "SPIKE" -> 5
    "OUTRO" -> 6
    else -> 1 + code.uppercase().fold(0) { hash, char -> (hash * 31 + char.code) % BACKDROPS.size } % (BACKDROPS.size - 1)
}

private val Glide = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val Sway = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** The masks of the web; they reach a bit past the circle there, and the blur makes that visible. */
private fun cloud(color: Color, alpha: Float, full: Float) =
    arrayOf(0f to color.copy(alpha = alpha), 0.4f to color.copy(alpha = alpha * full), 0.75f to color.copy(alpha = alpha * 0.35f), 1f to color.copy(alpha = 0f))

private fun core(color: Color, alpha: Float) = arrayOf(0f to color.copy(alpha = alpha), 0.53f to color.copy(alpha = alpha * 0.6f), 1f to color.copy(alpha = 0f))

/** Two slow clouds of light in the colour of the story, under a grid of dots: `presentation-background.tsx`. */
@Composable
internal fun Backdrop(accent: Color, code: String) {
    val calm = Sb.reducedMotion
    val color by animateColorAsState(accent, tween(if (calm) 0 else 1100, easing = Glide), label = "accent")
    val (first, second) = BACKDROPS[backdropOf(code)]
    val move = tween<Float>(if (calm) 0 else 1400, easing = Glide)
    val places = listOf(first, second).map { blob ->
        listOf(blob.left, blob.top, blob.size, blob.alpha).map { animateFloatAsState(it, move, label = "place") }
    }
    val drift = if (calm) null else rememberInfiniteTransition(label = "drift")
    val turns = listOf(7_000, 9_000).map { millis ->
        drift?.animateFloat(0f, 1f, infiniteRepeatable(tween(millis, easing = Sway), RepeatMode.Reverse), label = "turn")
    }
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val step = 28.dp.toPx()
        val dots = (0..(size.height / step).toInt()).flatMap { row -> (0..(size.width / step).toInt()).map { Offset((it + 0.5f) * step, (row + 0.5f) * step) } }
        // An ellipse through the corners, as CSS makes it.
        val corner = size.height / 2 * sqrt(2f)
        val dark = Brush.radialGradient(0.5f to Color.Transparent, 1f to Color(0xA6000000), radius = corner)
        onDrawBehind {
            drawRect(Color.Black)
            places.forEachIndexed { index, (left, top, width, alpha) ->
                val turn = turns[index]?.value ?: 0f
                val shift = if (index == 0) Offset(24f, -20f) else Offset(-22f, 22f)
                val scale = if (index == 0) 1f + 0.06f * turn else 1.04f - 0.08f * turn
                val center = Offset(size.width * left.value + shift.x * turn * density, size.height * top.value + shift.y * turn * density)
                val radius = width.value.dp.toPx() / 2 * scale
                val outer = radius * 1.13f
                drawCircle(Brush.radialGradient(*cloud(color, alpha.value, if (index == 0) 0.82f else 0.8f), center = center, radius = outer), outer, center)
                val inner = radius * (if (index == 0) 0.56f else 0.52f) * 1.06f
                drawCircle(Brush.radialGradient(*core(color, if (index == 0) 0.4f else 0.32f), center = center, radius = inner), inner, center)
            }
            drawPoints(dots, PointMode.Points, Color.White.copy(alpha = 0.05f), 2.dp.toPx(), StrokeCap.Round)
            scale(size.width / size.height, 1f) { drawCircle(dark, corner) }
        }
    })
}
