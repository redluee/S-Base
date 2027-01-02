package nl.sbase.photos.people

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.map
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.Tw
import nl.sbase.photos.Review
import nl.sbase.photos.faceUrl

internal enum class ReviewAnswer(val millis: Int) { Yes(280), No(240), Skip(160) }
internal data class ReviewCard(val review: Review, val answer: ReviewAnswer?)

/** When a face that got a yes reaches the known face next to it. */
private const val LANDING_MS = 170

/** Long enough for the slowest card to be out of view. */
internal const val LEAVE_MS = 400L

/** `people/review-stack.tsx`: a yes slides onto the known face, a no falls away. */
@Composable
internal fun ReviewStack(cards: List<ReviewCard>, landed: Int) {
    val front = cards.firstOrNull { it.answer == null }
    val person = (front ?: cards.last()).review.person.id
    val afterYes = cards.any { it.answer == ReviewAnswer.Yes && it.review.person.id != person }
    val calm = Sb.reducedMotion
    val landing = remember { Animatable(1f) }
    LaunchedEffect(landed) {
        if (landed == 0) return@LaunchedEffect
        landing.snapTo(0f)
        landing.animateTo(1f, tween(320, LANDING_MS, Motion.EaseOut))
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.weight(1f).aspectRatio(1f).graphicsLayer {
                val scale = if (calm) 1f else 1f + 0.05f * bump(landing.value, 0.3f, 0.3f)
                scaleX = scale
                scaleY = scale
            },
        ) {
            for (known in cards.map { it.review.person }.distinctBy { it.id }) key(known.id) {
                val visible by animateFloatAsState(if (known.id == person) 1f else 0f, tween(150, if (afterYes) LANDING_MS + 80 else 0, Motion.InOut), label = "known")
                Face(known.faceId, Modifier.graphicsLayer { alpha = visible })
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = bump(landing.value, 0.25f, 0.6f) }.border(3.dp, Sb.colors.accent, RoundedCornerShape(14.dp)).padding(8.dp), Alignment.BottomEnd) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(Sb.colors.accent), Alignment.Center) { Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Tw.zinc950) }
            }
        }
        Box(Modifier.weight(1f).aspectRatio(1f)) {
            for (card in cards.reversed()) key("${card.review.face.id}:${card.review.person.id}") { JudgedFace(card, isFront = card === front, calm) }
        }
    }
}

/** Up to 1 at [rise], there until [fall], and back to 0 at the end. */
private fun bump(at: Float, rise: Float, fall: Float) = when {
    at < rise -> at / rise
    at <= fall -> 1f
    else -> (1f - at) / (1f - fall)
}

@Composable
private fun JudgedFace(card: ReviewCard, isFront: Boolean, calm: Boolean) {
    val shown by animateFloatAsState(if (isFront || card.answer != null) 1f else 0f, if (calm) snap() else tween(200, easing = Motion.EaseOut), label = "card")
    val time = remember { Animatable(0f) }
    LaunchedEffect(card.answer) { card.answer?.let { time.animateTo(1f, tween(it.millis, easing = LinearEasing)) } }
    Face(
        card.review.face.id,
        Modifier.zIndex(if (card.answer != null) 2f else if (isFront) 1f else 0f).graphicsLayer {
            val ms = time.value * (card.answer?.millis ?: 0)
            val at = Motion.EaseOut.transform(if (card.answer == ReviewAnswer.Yes) (ms / 260).coerceAtMost(1f) else time.value)
            alpha = shown * when (card.answer) {
                null -> 1f
                ReviewAnswer.Yes -> 1f - ((ms - 140) / 140).coerceIn(0f, 1f)
                else -> 1f - at
            }
            if (calm) return@graphicsLayer
            val shrinks = card.answer == ReviewAnswer.Yes || card.answer == ReviewAnswer.Skip
            val scale = 0.9f + 0.1f * shown - if (shrinks) 0.1f * at else 0f
            scaleX = scale
            scaleY = scale
            if (card.answer == ReviewAnswer.Yes) translationX = -(size.width + 8.dp.toPx()) * at
            if (card.answer == ReviewAnswer.No) {
                translationX = size.width / 3 * at
                translationY = 24.dp.toPx() * at
                rotationZ = 8f * at
            }
        },
    )
}

@Composable
private fun Face(faceId: String?, modifier: Modifier) = Box(modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(Sb.colors.raised)) {
    if (faceId != null) SbImage(faceUrl(faceId), null, Modifier.fillMaxSize())
}
