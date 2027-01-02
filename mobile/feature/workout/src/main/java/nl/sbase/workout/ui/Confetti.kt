package nl.sbase.workout.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.map

/** One piece of the confetti, in the numbers of `canvas-confetti`: pixels and ticks of 1/60 second. */
internal class Confetto(val x: Float, val y: Float, private val angle: Double, private val speed: Double, val color: Color, private val wobble: Float, private val spin: Float, val round: Boolean) {
    /** Where it is after [tick] ticks: the speed drops by a tenth each tick, and it falls three pixels. */
    fun at(tick: Float): Offset {
        val way = speed * (1 - DECAY.pow(tick.toDouble())) / (1 - DECAY)
        return Offset((cos(angle) * way).toFloat(), (sin(angle) * way).toFloat() + GRAVITY * tick)
    }
    fun turn(tick: Float) = (spin + tick * 0.1f) * 57.3f
    fun flat(tick: Float) = abs(cos(wobble + tick * 0.1f))
}

private const val DECAY = 0.9
private const val GRAVITY = 3f
private const val TICKS = 60f
private const val LENGTH = 2500
private const val EVERY = 250
private val Colors = listOf(0xFF26CCFF, 0xFFA25AFD, 0xFFFF5E7E, 0xFF88FF5A, 0xFFFCFF42, 0xFFFFA62D, 0xFFFF36FF).map(::Color)

/** `triggerCelebrationConfetti`: two fountains every 250 ms, each time with fewer pieces. */
internal fun confettiCount(burst: Int): Int = (50 * (1 - burst * EVERY / LENGTH.toFloat())).toInt()

@Composable
fun Confetti(onDone: () -> Unit) {
    val bursts = remember {
        val random = Random(System.nanoTime())
        (1 until LENGTH / EVERY).map { burst ->
            listOf(0.1f..0.3f, 0.7f..0.9f).flatMap { side ->
                val x = side.start + random.nextFloat() * (side.endInclusive - side.start)
                val y = random.nextFloat() - 0.2f
                List(confettiCount(burst)) {
                    Confetto(x, y, random.nextDouble() * 2 * Math.PI, 15 + random.nextDouble() * 30, Colors.random(random), random.nextFloat() * 10, random.nextFloat() * 6, random.nextBoolean())
                }
            }
        }
    }
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(LENGTH + TICKS * 1000 / 60, tween(LENGTH + 1000, easing = LinearEasing))
        onDone()
    }
    Canvas(Modifier.fillMaxSize()) {
        bursts.forEachIndexed { index, pieces ->
            val tick = (time.value - (index + 1) * EVERY) * 60 / 1000
            if (tick < 0 || tick > TICKS) return@forEachIndexed
            for (piece in pieces) {
                val way = piece.at(tick) * density
                withTransform({
                    translate(piece.x * size.width + way.x, piece.y * size.height + way.y)
                    rotate(piece.turn(tick), Offset.Zero)
                    scale(1f, piece.flat(tick), Offset.Zero)
                }) {
                    val edge = 8.dp.toPx()
                    val color = piece.color.copy(alpha = 1 - tick / TICKS)
                    if (piece.round) drawCircle(color, edge / 2, Offset.Zero) else drawRect(color, Offset(-edge / 2, -edge / 2), Size(edge, edge))
                }
            }
        }
    }
}
