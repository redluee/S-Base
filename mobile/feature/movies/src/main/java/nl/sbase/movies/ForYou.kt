package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.Unit
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.Skeleton

/** What the tips screen shows: the tips of the server without what the user has seen or hidden since. */
internal data class Shown(val hero: Tip?, val rows: List<Tip>)

internal fun shownTips(tips: Tips, more: List<Tip>, library: Library): Shown {
    val left = (listOfNotNull(tips.top) + tips.items + more).distinctBy { it.movie.tconst }
        .filterNot { library.mark(it.movie.tconst).run { isWatched || dismissed } }
    return Shown(left.firstOrNull(), left.drop(1))
}

@Composable
internal fun ForYou(library: Library, padding: PaddingValues, go: Go) {
    val core = LocalCore.current
    val actions = rememberMovieActions()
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
    val visit = rememberVisit(state.data != null)

    fun choices(tip: Tip): TipChoices {
        val mark = library.mark(tip.movie.tconst)
        return TipChoices(
            mark.onWatchlist, { open(tip.movie) },
            { actions.submit(Changes.watchlist(tip.movie, mark.copy(match = tip.match.percent), !mark.onWatchlist)) },
            { go.log(tip.movie, mark) },
            { actions.submitWithUndo(Changes.dismiss(tip.movie, mark), t("movies.detail.dismiss")) { Changes.undismiss(tip.movie, mark.copy(dismissed = true)) } },
        )
    }

    PullRefresh(state.refreshing, { actions.refresh(Docs.tips(asked)) }) {
        if (state.data == null && state.error?.key == "movies.catalogMissing") {
            return@PullRefresh Column(Modifier.padding(padding)) { CatalogMissing { actions.refresh(Docs.tips(asked)) } }
        }
        Loaded(state, { actions.refresh(Docs.tips(asked)) }, skeleton = { TipsSkeleton(padding) }) { tips ->
            val extras = extra.takeIf { it.genre == asked && it.listId == tips.listId }
            val shown = remember(tips, extras, library) { shownTips(tips, extras?.items.orEmpty(), library) }
            LoadMoreAtEnd(scroll, extras?.hasMore ?: tips.hasMore) { model.loadMore(asked, tips) }
            LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = padding) {
                item("head") { PageHead(t(if (tips.coldStart) "movies.voorJou.titleCold" else "movies.voorJou.title")) }
                if (tips.coldStart) item("cold") { Box(Modifier.padding(top = 24.dp).arrive(Entrance.Rise)) { ColdStart { go.ask(Ask.Round) } } }
                shown.hero?.let { hero ->
                    item("hero") { Box(Modifier.padding(top = 24.dp).staggered(visit, 0, entrance = Entrance.Rise)) { Hero(hero, tips.coldStart, visit, choices(hero)) } }
                }
                val genres = all?.genres.orEmpty()
                if (genres.isNotEmpty()) item("genres") { Genres(genres, asked) { model.genre.value = it } }
                if (shown.rows.isNotEmpty()) item("more") {
                    Row(Modifier.fillMaxWidth().padding(top = if (genres.isEmpty()) 24.dp else 16.dp), Arrangement.spacedBy(16.dp)) {
                        Text(t("movies.voorJou.more"), Modifier.weight(1f).alignByBaseline().semantics { heading() }, style = Say.step)
                        Eyebrow(
                            if (shown.rows.size == 1) t("movies.voorJou.countOne") else t("movies.voorJou.count", "count" to shown.rows.size),
                            Modifier.alignByBaseline(),
                        )
                    }
                }
                if (shown.hero == null) item("empty") { EmptyNote(t(if (asked.isEmpty()) "movies.voorJou.empty" else "movies.voorJou.emptyGenre")) }
                itemsIndexed(shown.rows, { _, tip -> tip.movie.tconst }, { _, _ -> "tip" }) { index, tip ->
                    Box(Modifier.padding(top = 12.dp).moves(this).staggered(visit, index, 60)) { TipRow(tip, choices(tip)) }
                }
                item("end") {
                    val problem = extras?.error
                    if (problem != null) EndRow(problem) { model.loadMore(asked, tips) }
                    else if (extras?.loading == true) EndRow()
                }
            }
        }
    }
}

/** The genres, wider than the phone: the whole control scrolls. */
@Composable
private fun Genres(genres: List<String>, asked: String, onAsk: (String) -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(Modifier.padding(top = 24.dp).bleed(20.dp).horizontalScroll(scroll).padding(horizontal = 20.dp)) {
        val room = LocalConfiguration.current.screenWidthDp.dp - 40.dp
        Segments(
            listOf("" to t("movies.voorJou.all")) + genres.map { it to Rules.genre(it) }, asked, onAsk,
            Modifier.width(room.coerceIn(440.dp * maxOf(1f, LocalDensity.current.fontScale), 680.dp)),
        )
    }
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
internal fun EndRow(problem: String? = null, onRetry: () -> Unit = {}) = Column(
    Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    if (problem == null) Text(t("movies.loadingMore"), style = Sb.type.small, color = Sb.colors.muted)
    else {
        Notice(problem, isError = true)
        SbButton(t("movies.retry"), onRetry, compact = true)
    }
}

@Composable
private fun CatalogMissing(onRetry: () -> Unit) = Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Sb.colors.surface)) {
    Disc(Sb.colors.accent.copy(alpha = 0.1f), 256.dp, Alignment.TopEnd, 96.dp, (-96).dp)
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(t("movies.catalogMissing.title"), style = Say.amount, color = FinColors.strong)
        Text(t("movies.catalogMissing.body"), style = Sb.type.text, color = Sb.colors.subtle)
        SbButton(t("movies.retry"), onRetry)
    }
}

@Composable
private fun TipsSkeleton(padding: PaddingValues) = Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Box(Modifier.padding(bottom = 8.dp)) { PageHead(t("movies.voorJou.title")) }
    Skeleton(Modifier.fillMaxWidth().height(300.dp), 24.dp)
    repeat(3) { Skeleton(Modifier.fillMaxWidth().height(108.dp), 24.dp) }
}
