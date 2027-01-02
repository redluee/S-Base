package nl.sbase.photos.people

import nl.sbase.photos.tw
import androidx.compose.foundation.layout.FlowRowScope
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Haptics
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText

private const val DOUBLE_TAP_MS = 200L

/** "Is this X?", one face at a time: the buttons, or a swipe to the right for yes and to the left for no. */
@Composable
fun FaceReview(modifier: Modifier = Modifier) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val reviews = rememberDoc(PhotoDocs.reviews).value.data ?: return
    var skipped by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var answered by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(emptyList<ReviewCard>()) }
    var landed by remember { mutableIntStateOf(0) }
    var last by remember { mutableLongStateOf(0L) }
    val open = reviews.questions.filter { review -> review.face.id !in skipped && leaving.none { it.review.face.id == review.face.id } }
    val front = open.firstOrNull()
    val shown = front ?: leaving.lastOrNull()?.review
    if (shown == null) {
        if (answered) Text(t("photos.review.finished"), modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Sb.colors.surface).padding(20.dp), style = Sb.type.text)
        return
    }
    fun answer(choice: ReviewAnswer) {
        val now = SystemClock.uptimeMillis()
        if (front == null || now - last < DOUBLE_TAP_MS) return
        last = now
        haptics.confirm()
        val card = ReviewCard(front, choice)
        leaving = leaving + card
        if (choice == ReviewAnswer.Yes) landed++
        if (choice == ReviewAnswer.Skip) skipped = skipped + front.face.id else {
            answered = true
            actions.submit(PhotoChanges.answerFace(front, choice == ReviewAnswer.Yes))
        }
        scope.launch {
            delay(LEAVE_MS)
            leaving = leaving - card
        }
    }
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface).border(1.dp, tw.white.copy(alpha = 0.1f), shape).reviewSwipe(haptics) { answer(if (it) ReviewAnswer.Yes else ReviewAnswer.No) }
            .padding(16.dp).semantics { contentDescription = t("photos.review.title") },
        Arrangement.spacedBy(16.dp),
    ) {
        ReviewStack(leaving + open.take(4).map { ReviewCard(it, null) }, landed)
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Text(t("photos.review.question", "name" to (shown.person.name ?: t("photos.review.samePerson"))), Modifier.semantics { heading() }, style = Sb.type.heading)
            Text(
                "${PhotoText.month(shown.face.takenAt)} · ${t("photos.review.remaining", "count" to maxOf(0, reviews.remaining - skipped.size))}",
                style = Sb.type.text.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted,
            )
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                ReviewButton(t("photos.review.yes"), Sb.colors.accent, Sb.colors.onAccent, Lucide.Check) { answer(ReviewAnswer.Yes) }
                ReviewButton(t("photos.review.no"), Sb.colors.raised, Sb.colors.text) { answer(ReviewAnswer.No) }
                ReviewButton(t("photos.review.skip"), Sb.colors.inset, Sb.colors.text, edge = Sb.colors.field) { answer(ReviewAnswer.Skip) }
            }
        }
    }
}

@Composable
private fun FlowRowScope.ReviewButton(text: String, fill: Color, ink: Color, icon: ImageVector? = null, edge: Color = Color.Transparent, onTap: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.weight(1f).tap(shape = shape, onTap = onTap).background(fill).border(1.dp, edge, shape).heightIn(min = 48.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = ink)
        Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The card follows the finger a little, so a swipe is felt before it counts. */
@Composable
private fun Modifier.reviewSwipe(haptics: Haptics, onAnswer: (Boolean) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    val moved = remember { floatArrayOf(0f) }
    val done by rememberUpdatedState(onAnswer)
    fun back() = scope.launch { x.animateTo(0f, tween(200, easing = Motion.EaseOut)) }
    return graphicsLayer { translationX = x.value }.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { moved[0] = 0f },
            onDragEnd = {
                if (abs(moved[0]) > size.width * 0.25f) done(moved[0] > 0)
                back()
            },
            onDragCancel = { back() },
        ) { change, amount ->
            change.consume()
            val before = abs(moved[0]) > size.width * 0.25f
            moved[0] += amount
            scope.launch { x.snapTo(moved[0] * 0.15f) }
            if (!before && abs(moved[0]) > size.width * 0.25f) haptics.threshold()
        }
    }
}
