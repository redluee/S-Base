package nl.sbase.movies

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.Unit
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.Change
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

/** Keeps the round of films the same while it lasts, whatever the server would offer next. */
class RoundModel : ViewModel() {
    var films by mutableStateOf<List<Movie>?>(null)
}

/** `onboarding.tsx`. One well-known film at a time: seen and how good, or not. Makes the tips personal. */
@Composable
internal fun OnboardingSheet(onClose: () -> Unit) {
    val core = LocalCore.current
    val actions = rememberMovieActions()
    val haptics = rememberHaptics()
    val state by rememberDoc(Docs.onboarding)
    val round = viewModel { RoundModel() }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var answered by rememberSaveable { mutableIntStateOf(0) }
    val library by libraryModel().library.collectAsStateWithLifecycle()
    LaunchedEffect(state.data, library) {
        val offer = state.data
        // The stored round may hold films that were answered since.
        if (round.films == null && offer != null && library.settled) round.films = offer.filterNot { library.mark(it.tconst).run { isWatched || dismissed } }
    }

    fun next(film: Film, answer: (Mark) -> Change) {
        haptics.confirm()
        actions.submit(answer(Mark()))
        answered++
        index++
    }

    val films = round.films
    val film = films?.getOrNull(index)
    SbSheet(
        {
            round.films = null
            if (answered > 0) refreshTipsWhenSent(core)
            onClose()
        },
        title = t("movies.onboarding.title"),
        caption = if (film == null) null else t("movies.onboarding.caption", "current" to index + 1, "total" to films.size),
    ) { close ->
        if (films == null) {
            if (state.error != null) {
                Notice(state.error!!.userMessage(), isError = true)
                SbButton(t("movies.retry"), { actions.refresh(Docs.onboarding) })
            } else Box(Modifier.fillMaxWidth().aspectRatio(16f / 9).background(Sb.colors.raised, RoundedCornerShape(20.dp)))
            return@SbSheet
        }
        if (films.isEmpty()) return@SbSheet EmptyNote(t("movies.onboarding.empty"))
        val share = animateFloatAsState(index.coerceAtMost(films.size).toFloat() / films.size, tween(500, easing = Motion.FinOut), label = "progress")
        val accent = Sb.colors.accent
        val name = t("movies.onboarding.progress")
        Box(
            Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Sb.colors.raised).semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(index.toFloat(), 0f..films.size.toFloat())
            }.drawBehind { if (share.value > 0f) drawRoundRect(accent, size = Size(size.width * share.value, size.height), cornerRadius = CornerRadius(size.height / 2)) },
        )
        if (film == null) return@SbSheet Done(answered, close)
        key(film.tconst) {
            Column(Modifier.arrive(Entrance.Swipe), Arrangement.spacedBy(20.dp)) {
                Swiped(onLeft = { index++ }, onRight = { next(film) { Changes.watch(film, it, null) } }) {
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                        FilmArt(film, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(20.dp)), "w780", banner = true)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(film.title, Modifier.semantics { heading() }, style = Say.amount, color = FinColors.strong)
                            Text(Rules.fullMeta(film), style = Sb.type.small, color = Sb.colors.muted)
                        }
                    }
                }
                Rate { stars -> next(film) { Changes.watch(film, it, null, rating = stars) } }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SbButton(t("movies.onboarding.seenNoRating"), { next(film) { Changes.watch(film, it, null) } }, Modifier.fillMaxWidth())
                    SbButton(t("movies.onboarding.skip"), { index++ }, Modifier.fillMaxWidth())
                    SbButton(t("movies.onboarding.dismiss"), { next(film) { Changes.dismiss(film, it) } }, Modifier.fillMaxWidth(), ButtonKind.Ghost)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                    Text(t("movies.onboarding.rated", "count" to answered), style = Say.tiny, color = Sb.colors.muted)
                    Text(t("movies.onboarding.swipeHint"), Modifier.weight(1f), style = Say.tiny, color = Sb.colors.muted, textAlign = TextAlign.End)
                }
            }
        }
    }
}

@Composable
private fun Rate(onRate: (Int) -> Unit) {
    var given by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(given) {
        val stars = given ?: return@LaunchedEffect
        // Long enough to see the shapes grow, as the preview under a finger does on the web.
        delay(RATE_MS)
        onRate(stars)
    }
    Column(Modifier.fillMaxWidth().background(Sb.colors.raised, RoundedCornerShape(20.dp)).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Eyebrow(t("movies.onboarding.rate"), Modifier.weight(1f))
            Text(given?.let { Rules.word(it) }.orEmpty(), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = Mov.amber)
        }
        RatingPicker(given, { if (given == null) given = it }, shapes = Shapes.Round)
    }
}

private const val RATE_MS = 260L

@Composable
private fun Done(answered: Int, onClose: () -> Unit) = Column(Modifier.arrive(Entrance.Rise), Arrangement.spacedBy(12.dp)) {
    Text(t("movies.onboarding.done.title"), style = Say.amount, color = FinColors.strong)
    Text(
        when (answered) {
            0 -> t("movies.onboarding.done.bodyNone")
            1 -> t("movies.onboarding.done.bodyOne")
            else -> t("movies.onboarding.done.body", "count" to answered)
        },
        style = Sb.type.text, color = Sb.colors.subtle,
    )
    SbButton(t("movies.onboarding.done.action"), onClose, kind = ButtonKind.Primary)
}

/** A card that follows the finger and answers when it is let go far enough to one side. */
@Composable
private fun Swiped(onLeft: () -> Unit, onRight: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val left by rememberUpdatedState(onLeft)
    val right by rememberUpdatedState(onRight)
    val place = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(1) }
    Column(
        Modifier.onSizeChanged { width = it.width.coerceAtLeast(1) }.graphicsLayer {
            translationX = place.value
            rotationZ = place.value / size.width.coerceAtLeast(1f) * 8f
            alpha = 1f - (abs(place.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) * 0.5f
        }.draggable(
            rememberDraggableState { delta ->
                scope.launch { place.snapTo(place.value + delta) }
                val past = abs(place.value + delta) > width * 0.28f
                if (past != armed) {
                    armed = past
                    haptics.threshold()
                }
            },
            Orientation.Horizontal,
            onDragStopped = {
                if (armed) {
                    val answer = if (place.value > 0) right else left
                    place.animateTo(if (place.value > 0) width.toFloat() else -width.toFloat(), tween(140))
                    answer()
                } else place.animateTo(0f, tween(520, easing = Motion.Bounce))
                armed = false
            },
        ),
    ) { content() }
}
