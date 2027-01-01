package nl.sbase.photos.people

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlin.math.abs
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.photos.FaceAvatar
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.Review

/** "Is this X?", one face at a time. Swipe the card right for yes and left for no, or use the buttons. */
@Composable
fun FaceReview() {
    val actions = rememberActions()
    val reviews = rememberDoc(PhotoDocs.reviews).value.data ?: return
    var skipped by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var answered by rememberSaveable { mutableStateOf(false) }
    val open = reviews.questions.filter { it.face.id !in skipped }
    val front = open.firstOrNull()
    AnimatedVisibility(front == null && answered) { SbCard { Text(t("photos.review.finished")) } }
    if (front != null) key("${front.face.id}:${front.person.id}") {
        ReviewCard(front, reviews.remaining - skipped.size) { same ->
            if (same == null) skipped = skipped + front.face.id else {
                answered = true
                actions.submit(PhotoChanges.answerFace(front, same))
            }
        }
    }
}

@Composable
private fun ReviewCard(review: Review, remaining: Int, onAnswer: (Boolean?) -> Unit) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    fun leave(same: Boolean?) = scope.launch {
        haptics.confirm()
        if (same != null) x.animateTo(if (same) 1_400f else -1_400f, tween(200))
        onAnswer(same)
    }
    SbCard(
        Modifier.graphicsLayer {
            translationX = x.value
            rotationZ = x.value / 90f
            alpha = (1f - abs(x.value) / 1_600f).coerceIn(0f, 1f)
        }.pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = { if (abs(x.value) > size.width * 0.25f) leave(x.value > 0) else scope.launch { x.animateTo(0f, spring(0.6f)) } },
                onDragCancel = { scope.launch { x.animateTo(0f) } },
            ) { change, amount ->
                change.consume()
                val before = abs(x.value) > size.width * 0.25f
                scope.launch { x.snapTo(x.value + amount) }
                if (!before && abs(x.value + amount) > size.width * 0.25f) haptics.threshold()
            }
        },
    ) {
        Row(Modifier.fillMaxWidth().height(116.dp), Arrangement.Center, Alignment.CenterVertically) {
            FaceAvatar(review.person.faceId, review.person.name, 84.dp)
            Box(Modifier.padding(horizontal = 14.dp)) { Text("?", style = Sb.type.heading, color = Sb.colors.muted) }
            FaceAvatar(review.face.id, null, 108.dp)
        }
        Gap(12.dp)
        Text(t("photos.review.question", "name" to (review.person.name ?: t("photos.review.samePerson"))), style = Sb.type.heading)
        Text("${PhotoText.month(review.face.takenAt)} · ${t("photos.review.remaining", "count" to remaining)}", style = Sb.type.small, color = Sb.colors.muted)
        Gap(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t("photos.review.no"), { leave(false) }, Modifier.weight(1f), ButtonKind.Outline, Lucide.X)
            SbButton(t("photos.review.yes"), { leave(true) }, Modifier.weight(1f), ButtonKind.Primary, Lucide.Check)
        }
        SbButton(t("photos.review.skip"), { leave(null) }, Modifier.fillMaxWidth(), ButtonKind.Ghost)
    }
}
