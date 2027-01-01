package nl.sbase.movies

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.BookmarkPlus
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Clapperboard
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberHaptics

/** What the tips screen shows: the tips of the server without what the user has seen or hidden since. */
internal data class Shown(val hero: Tip?, val rows: List<Tip>)

internal fun shownTips(tips: Tips, more: List<Tip>, library: Library): Shown {
    val left = (listOfNotNull(tips.top) + tips.items + more).distinctBy { it.movie.tconst }
        .filterNot { library.mark(it.movie.tconst).run { isWatched || dismissed } }
    return Shown(left.firstOrNull(), left.drop(1))
}

@Composable
fun ForYou(library: Library, padding: PaddingValues) {
    val core = LocalCore.current
    val actions = rememberMovieActions()
    val navigate = LocalNavigate.current
    val open = rememberOpenFilm()
    val model = viewModel { TipsModel(core) }
    val asked by model.genre.collectAsStateWithLifecycle()
    val answer by model.tips.collectAsStateWithLifecycle()
    val extra by model.more.collectAsStateWithLifecycle()
    // All tips stay known, so another genre shows at once and also without a connection.
    var all by remember { mutableStateOf<Tips?>(null) }
    if (answer.first.isEmpty() && answer.second.data != null && answer.second.data !== all) all = answer.second.data
    val state = if (answer.first == asked && answer.second.data != null) answer.second else {
        val local = all?.let { tips ->
            tips.copy(top = null, items = (listOfNotNull(tips.top) + tips.items).filter { asked.isEmpty() || asked in it.movie.genres }, hasMore = false)
        }
        DocState(local, answer.second.loaded, answer.second.refreshing, null, answer.second.error)
    }
    val scroll = rememberLazyListState()
    var logging by remember { mutableStateOf<Tip?>(null) }

    fun dismiss(tip: Tip) {
        val mark = library.mark(tip.movie.tconst)
        actions.submitWithUndo(Changes.dismiss(tip.movie, mark), t("movies.detail.dismiss")) { Changes.undismiss(tip.movie, mark.copy(dismissed = true)) }
    }

    fun save(tip: Tip) {
        val mark = library.mark(tip.movie.tconst)
        actions.submit(Changes.watchlist(tip.movie, mark.copy(match = tip.match.percent), !mark.onWatchlist))
    }

    PullRefresh(state.refreshing, { actions.refresh(Docs.tips(asked)) }) {
        val error = state.error
        if (state.data == null && error?.key == "movies.catalogMissing") {
            return@PullRefresh EmptyState(t("movies.catalogMissing.title"), text = t("movies.catalogMissing.body"), icon = Lucide.Clapperboard) {
                SbButton(t("movies.retry"), { actions.refresh(Docs.tips(asked)) })
            }
        }
        Loaded(state, { actions.refresh(Docs.tips(asked)) }, skeleton = { TipsSkeleton(padding) }) { tips ->
            val extras = extra.takeIf { it.genre == asked && it.listId == tips.listId }
            val shown = remember(tips, extras, library) { shownTips(tips, extras?.items.orEmpty(), library) }
            val hasMore = extras?.hasMore ?: tips.hasMore
            LoadMoreAtEnd(scroll, hasMore) { model.loadMore(asked, tips) }
            LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("intro") { Caption(t(if (tips.coldStart) "movies.voorJou.titleCold" else "movies.voorJou.title")) }
                if (tips.coldStart) item("cold") { ColdStart(Modifier.animateItem()) { navigate("/movies/onboarding") } }
                shown.hero?.let { hero ->
                    item("hero") {
                        Hero(
                            hero, tips.coldStart, library.mark(hero.movie.tconst).onWatchlist, { open(hero.movie) },
                            { save(hero) }, { logging = hero }, { dismiss(hero) },
                        )
                    }
                }
                val genres = all?.genres.orEmpty()
                if (genres.isNotEmpty()) item("genres") {
                    ChipRow(padding = PaddingValues(0.dp)) {
                        SbChip(t("movies.voorJou.all"), asked.isEmpty(), { model.genre.value = "" })
                        for (genre in genres) SbChip(Rules.genre(genre), asked == genre, { model.genre.value = if (asked == genre) "" else genre })
                    }
                }
                if (shown.rows.isNotEmpty()) item("more") {
                    Text(t("movies.voorJou.more"), Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() }, style = Sb.type.heading)
                }
                if (shown.hero == null) item("empty") { EmptyState(t(if (asked.isEmpty()) "movies.voorJou.empty" else "movies.voorJou.emptyGenre"), icon = Lucide.Clapperboard) }
                items(shown.rows, { it.movie.tconst }, { "tip" }) { tip ->
                    TipRow(tip, library.mark(tip.movie.tconst).onWatchlist, { open(tip.movie) }, { save(tip) }, { dismiss(tip) }, Modifier.animateItem())
                }
                item("end") {
                    val problem = extras?.error
                    if (problem != null) EndRow(problem) { model.loadMore(asked, tips) }
                    else if (extras?.loading == true) EndRow()
                }
            }
        }
    }
    logging?.let { tip -> LogSheet(tip.movie, library.mark(tip.movie.tconst), { logging = null }) }
}

/** Runs [load] when the last rows come near. */
@Composable
fun LoadMoreAtEnd(scroll: LazyListState, hasMore: Boolean, load: () -> Unit) {
    val run by rememberUpdatedState(load)
    LaunchedEffect(scroll, hasMore) {
        if (!hasMore) return@LaunchedEffect
        snapshotFlow { scroll.layoutInfo.run { totalItemsCount to ((visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 6) } }
            .distinctUntilChanged().filter { it.second }.collect { run() }
    }
}

/** The end of a list that has more: it loads, or it says why not. */
@Composable
fun EndRow(problem: String? = null, onRetry: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        if (problem == null) CircularProgressIndicator(Modifier.size(24.dp), Sb.colors.muted, 2.dp)
        else {
            Text(problem, style = Sb.type.small, color = Sb.colors.muted)
            SbButton(t("movies.retry"), onRetry)
        }
    }
}

@Composable
private fun TipRow(tip: Tip, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit, modifier: Modifier) {
    val haptics = rememberHaptics()
    val name = t(if (saved) "movies.voorJou.unsaveLabel" else "movies.voorJou.saveLabel", "title" to tip.movie.title)
    SwipeRow(
        modifier,
        toRight = SwipeAction(if (saved) Lucide.X else Lucide.BookmarkPlus, Sb.colors.accent, name, leaves = false, run = onSave),
        toLeft = SwipeAction(Lucide.X, Sb.colors.danger, t("movies.detail.dismiss"), run = onDismiss),
    ) {
        FilmRow(tip.movie, onOpen, meta = Rules.fullMeta(tip.movie, director = false), detail = { MatchText(tip.match.percent) }) {
            SbIconButton(
                if (saved) Lucide.BookmarkCheck else Lucide.BookmarkPlus, name,
                {
                    haptics.tick()
                    onSave()
                },
                tint = if (saved) Sb.colors.onAccent else Sb.colors.text, fill = if (saved) Sb.colors.accent else Sb.colors.raised,
            )
        }
    }
}

@Composable
private fun Hero(
    tip: Tip, cold: Boolean, saved: Boolean, onOpen: () -> Unit, onSave: () -> Unit, onSeen: () -> Unit, onDismiss: () -> Unit,
) {
    val movie = tip.movie
    val ink = Mov.ink(movie.tconst)
    SbCard(onClick = onOpen, padding = PaddingValues(0.dp)) {
        Box {
            Box(Modifier.align(Alignment.TopEnd).offset(120.dp, (-110).dp).size(300.dp).background(ink.copy(alpha = 0.12f), CircleShape))
            Box(
                Modifier.align(Alignment.BottomEnd).offset((-24).dp, 50.dp).size(130.dp).graphicsLayer { rotationZ = 18f }
                    .background(ink.copy(alpha = 0.07f), RoundedCornerShape(28.dp)),
            )
            Column(Modifier.padding(18.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FilmArt(movie, Modifier.size(104.dp, 148.dp).clip(RoundedCornerShape(16.dp)), "w780")
                    Column(Modifier.weight(1f).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Eyebrow(t(if (cold) "movies.voorJou.topPick" else "movies.voorJou.topMatch"))
                        CountUp(tip.match.percent)
                    }
                    SbIconButton(Lucide.X, t("movies.detail.dismiss"), onDismiss, Modifier.offset(8.dp, (-8).dp), tint = Sb.colors.muted, iconSize = 20.dp)
                }
                Space(14.dp)
                Text(movie.title, style = Sb.type.figure.copy(fontSize = 27.sp, lineHeight = 31.sp), color = Mov.strong, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(Rules.fullMeta(movie), Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
                movie.overview?.let {
                    Text(it, Modifier.padding(top = 10.dp), style = Sb.type.text, color = Mov.soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SbButton(
                        t(if (saved) "movies.voorJou.onWatchlist" else "movies.voorJou.watchlist"), onSave, Modifier.weight(1.25f),
                        if (saved) ButtonKind.Primary else ButtonKind.Default, if (saved) Lucide.Check else Lucide.Plus, compact = true,
                    )
                    SbButton(t("movies.voorJou.markWatched"), onSeen, Modifier.weight(1f), icon = Glyphs.seen, compact = true)
                }
            }
        }
    }
}

/** The match, counting up the first time it is shown. */
@Composable
private fun CountUp(percent: Int) {
    val calm = Sb.reducedMotion
    var counted by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(-1) }
    val value = remember(percent) { Animatable(if (calm || counted == percent) percent.toFloat() else 0f) }
    LaunchedEffect(percent) {
        value.animateTo(percent.toFloat(), tween(1_100, easing = EaseOutCubic))
        counted = percent
    }
    val name = t("movies.matchRing.label", "percent" to percent)
    Text(
        buildAnnotatedString {
            append(value.value.roundToInt().toString())
            withStyle(SpanStyle(fontSize = 26.sp)) { append("%") }
        },
        Modifier.clearAndSetSemantics { contentDescription = name },
        style = Sb.type.hero, color = Sb.colors.accent, maxLines = 1, softWrap = false,
    )
}

@Composable
private fun ColdStart(modifier: Modifier, onStart: () -> Unit) = SbCard(modifier, padding = PaddingValues(0.dp)) {
    Box {
        Box(Modifier.align(Alignment.TopEnd).offset(64.dp, (-80).dp).size(192.dp).background(Sb.colors.accent.copy(alpha = 0.1f), CircleShape))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t("movies.voorJou.cold.title"), style = Sb.type.heading, color = Mov.strong)
            Text(t("movies.voorJou.cold.body"), style = Sb.type.text, color = Sb.colors.subtle)
            SbButton(t("movies.voorJou.cold.action"), onStart, Modifier.padding(top = 6.dp), ButtonKind.Primary)
        }
    }
}

@Composable
private fun TipsSkeleton(padding: PaddingValues) = Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Space(22.dp)
    Skeleton(Modifier.fillMaxWidth().height(330.dp), 24.dp)
    repeat(4) { Skeleton(Modifier.fillMaxWidth().height(94.dp), 24.dp) }
}
