package nl.sbase.movies

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlin.math.abs
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

/** Keeps the round of films the same while it lasts, whatever the server would offer next. */
class RoundModel : ViewModel() {
    var films by mutableStateOf<List<Movie>?>(null)
}

/** One well-known film at a time: seen and how good, or not. Makes the tips personal. */
@Composable
fun OnboardingScreen() = MovTheme {
    val core = LocalCore.current
    val back = LocalBack.current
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

    fun next(film: Film, answer: (Mark) -> nl.sbase.core.store.Change) {
        haptics.confirm()
        actions.submit(answer(Mark()))
        answered++
        index++
    }

    val finish = {
        if (answered > 0) refreshTipsWhenSent(core)
        back()
    }
    androidx.activity.compose.BackHandler(answered > 0) { finish() }
    SbScreen(t("movies.onboarding.title"), onBack = finish) { padding ->
        Loaded(DocState(round.films, state.loaded, state.refreshing, state.fetchedAt, state.error), { actions.refresh(Docs.onboarding) }) { films ->
            if (films.isEmpty()) return@Loaded EmptyState(t("movies.onboarding.empty"), icon = Glyphs.forYou)
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Text(
                        if (index < films.size) t("movies.onboarding.caption", "current" to index + 1, "total" to films.size) else "",
                        Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted,
                    )
                    Text(t("movies.onboarding.rated", "count" to answered), style = Sb.type.label, color = Sb.colors.muted)
                }
                ProgressBar(index.toFloat() / films.size, Modifier.fillMaxWidth().height(6.dp))
                val calm = Sb.reducedMotion
                AnimatedContent(
                    index,
                    transitionSpec = {
                        if (calm) fadeIn() togetherWith fadeOut()
                        else (slideInHorizontally(spring(0.8f, 400f)) { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally(tween(160)) { -it / 4 } + fadeOut(tween(120)))
                    },
                    label = "film",
                ) { at ->
                    val film = films.getOrNull(at)
                    if (film == null) Done(answered, finish)
                    else Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = padding.calculateBottomPadding()),
                        Arrangement.spacedBy(14.dp),
                    ) {
                        Swiped(onLeft = { index++ }, onRight = { next(film) { Changes.watch(film, it, null) } }) {
                            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                                FilmArt(film, Modifier.fillMaxWidth().aspectRatio(16f / 9).clip(RoundedCornerShape(20.dp)), "w780", banner = true)
                                Text(film.title, Modifier.padding(horizontal = 4.dp).semantics { heading() }, style = Sb.type.figure.copy(fontSize = Sb.type.heading.fontSize * 1.3f, lineHeight = Sb.type.heading.lineHeight * 1.3f), color = Mov.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(Rules.fullMeta(film), Modifier.padding(horizontal = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
                            }
                        }
                        SbCard {
                            Text(t("movies.onboarding.rate"), style = Sb.type.title)
                            Space(12.dp)
                            RatingPicker(null, { stars -> next(film) { Changes.watch(film, it, null, rating = stars) } })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SbButton(t("movies.onboarding.skip"), { index++ }, Modifier.weight(1f), icon = Lucide.X, compact = true)
                            SbButton(t("movies.badge.watched"), { next(film) { Changes.watch(film, it, null) } }, Modifier.weight(1f), icon = Lucide.Check, compact = true)
                        }
                        SbButton(t("movies.onboarding.dismiss"), { next(film) { Changes.dismiss(film, it) } }, Modifier.fillMaxWidth(), ButtonKind.Ghost)
                        Text(t("movies.onboarding.swipeHint"), Modifier.fillMaxWidth(), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun Done(answered: Int, onClose: () -> Unit) = Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(14.dp)) {
    Text(t("movies.onboarding.done.title"), style = Sb.type.figure, color = Mov.strong)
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
                } else place.animateTo(0f, spring(0.7f, 500f))
                armed = false
            },
        ),
    ) { content() }
}
