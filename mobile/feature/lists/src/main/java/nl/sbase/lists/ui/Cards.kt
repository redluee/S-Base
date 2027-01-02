package nl.sbase.lists.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb

internal val CardRadius = 18.dp
private const val SECTION_WAVE = 780

/**
 * Tells that an item of a lazy list is a piece of [card]. It is used as the content type, so pieces of the same [kind]
 * count as the same type whatever card they are in.
 */
internal class CardPart(val card: String, private val kind: String, val isFirst: Boolean, val isLast: Boolean) {
    override fun equals(other: Any?) = other is CardPart && other.kind == kind
    override fun hashCode() = kind.hashCode()

    val shape: Shape get() {
        val top = if (isFirst) CardRadius else 0.dp
        val bottom = if (isLast) CardRadius else 0.dp
        return RoundedCornerShape(top, top, bottom, bottom)
    }
}

/** A flash of colour over a whole card, for a section that got finished. `checklist/section-wave.ts` */
@Stable
internal class CardWaves {
    private val running = mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()

    suspend fun play(card: String) {
        val time = Animatable(0f)
        running[card] = time
        time.animateTo(1f, tween(SECTION_WAVE, easing = Motion.EaseOut))
        running.remove(card)
    }

    fun at(card: String): Float? = running[card]?.value
}

/**
 * The cards of a lazy list. Their rows are items of their own, so a card is one surface drawn behind all of its pieces;
 * it follows when a row collapses or is dragged away.
 */
@Composable
internal fun Modifier.cards(state: LazyListState, color: Color, waves: CardWaves? = null): Modifier {
    val surface = Sb.colors.surface
    val ring = Sb.colors.text.copy(alpha = 0.06f)
    return drawWithContent {
        val rects = cardRects(state.layoutInfo, CardRadius.roundToPx())
        val left = 16.dp.toPx()
        val width = size.width - 2 * left
        val radius = CornerRadius(CardRadius.toPx())
        val line = 1.dp.toPx()
        for ((_, place) in rects) {
            val (top, bottom) = place
            drawRoundRect(surface, Offset(left, top.toFloat()), Size(width, (bottom - top).toFloat()), radius)
            drawRoundRect(
                ring, Offset(left + line / 2, top + line / 2), Size(width - line, (bottom - top - line).coerceAtLeast(0f)), CornerRadius(radius.x - line / 2),
                style = Stroke(line),
            )
        }
        drawContent()
        if (waves != null) for ((card, place) in rects) {
            val now = waves.at(card) ?: continue
            val (top, bottom) = place
            val path = Path().apply { addRoundRect(RoundRect(left, top.toFloat(), left + width, bottom.toFloat(), radius)) }
            clipPath(path) {
                drawRect(
                    color, Offset(left, top.toFloat()), Size(width * (now / SWEEP).coerceAtMost(1f), (bottom - top).toFloat()),
                    alpha = WAVE_ALPHA * (1 - (now - SWEEP) / (1 - SWEEP)).coerceIn(0f, 1f),
                )
            }
        }
    }
}

private const val SWEEP = 0.55f
private const val WAVE_ALPHA = 0.22f

/** Where each card is, from its top to its bottom. One that runs on outside the screen gets a little longer there. */
internal fun cardRects(info: LazyListLayoutInfo, beyond: Int): Map<String, Pair<Int, Int>> {
    val found = LinkedHashMap<String, Pair<Int, Int>>()
    for (item in info.visibleItemsInfo) {
        val part = item.contentType as? CardPart ?: continue
        val top = item.offset - info.viewportStartOffset
        val bottom = top + item.size
        val before = found[part.card]
        found[part.card] = Pair(before?.first ?: if (part.isFirst) top else top - beyond, if (part.isLast) bottom else bottom + beyond)
    }
    return found.filterValues { (top, bottom) -> bottom > top }
}

/** Room between cards. */
internal fun LazyListScope.gap(key: String, height: Dp) = item("gap:$key", "gap") { Spacer(Modifier.height(height)) }
