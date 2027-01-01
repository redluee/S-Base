package nl.sbase.movies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.BookmarkPlus
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import java.net.URLEncoder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.rememberHaptics

/** What the catalogue of the server found for [query]. */
data class Found(
    val query: String = "",
    val items: List<SearchResult> = emptyList(),
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val isOffline: Boolean = false,
    val error: String? = null,
)

class SearchModel(private val core: Core) : ViewModel() {
    val text = MutableStateFlow("")
    val found = MutableStateFlow(Found())

    init {
        viewModelScope.launch {
            text.map(Rules::query).distinctUntilChanged().collectLatest { query ->
                if (query.isEmpty()) {
                    found.value = Found()
                    return@collectLatest
                }
                // The results of a moment ago stay until there are new ones, so the list does not blink.
                found.update { it.copy(loading = true, error = null) }
                delay(DEBOUNCE_MS)
                found.value = page(Found(query))
            }
        }
    }

    fun loadMore() {
        val now = found.value
        if (now.loading || !now.hasMore) return
        found.value = now.copy(loading = true, error = null)
        viewModelScope.launch {
            val next = page(now)
            found.update { if (it.query == now.query) next else it }
        }
    }

    fun retry() {
        val now = found.value
        if (now.items.isNotEmpty()) return loadMore()
        viewModelScope.launch { found.value = page(Found(Rules.query(text.value))) }
    }

    private suspend fun page(now: Found): Found = try {
        val answer = core.api.get<SearchPage>("/movies/search?q=${URLEncoder.encode(now.query, "UTF-8")}&limit=$LIMIT&offset=${now.items.size}")
        now.copy(items = (now.items + answer.items).distinctBy { it.tconst }, hasMore = answer.hasMore, loading = false)
    } catch (error: ApiException) {
        now.copy(loading = false, isOffline = error.isOffline, error = if (error.isOffline) t("movies.search.offline") else error.userMessage())
    }

    private companion object {
        const val DEBOUNCE_MS = 220L
        const val LIMIT = 25
    }
}

/** Finds films: at once on the phone, and a moment later in the whole catalogue. */
@Composable
fun SearchScreen(forLog: Boolean) = MovTheme {
    val core = LocalCore.current
    val open = rememberOpenFilm()
    val actions = rememberMovieActions()
    val focus = LocalFocusManager.current
    val model = viewModel { SearchModel(core) }
    val library by libraryModel().library.collectAsStateWithLifecycle()
    val text by model.text.collectAsStateWithLifecycle()
    val found by model.found.collectAsStateWithLifecycle()
    val query = Rules.query(text)
    // With a connection the catalogue has the rest of them, in its own order.
    val all = found.error != null
    val own = remember(query, library, all) { library.search(query).let { if (all) it else it.take(OWN_FIRST) } }
    val rest = remember(found, own) { if (query.isEmpty()) emptyList() else own.mapTo(HashSet()) { it.tconst }.let { known -> found.items.filter { it.tconst !in known } } }
    val scroll = rememberLazyListState()
    val field = remember { FocusRequester() }
    var wasFocused by rememberSaveable { mutableStateOf(false) }
    var logging by remember { mutableStateOf<Pair<Film, Mark>?>(null) }
    LaunchedEffect(Unit) {
        if (!wasFocused) field.requestFocus()
        wasFocused = true
    }
    LaunchedEffect(query) { scroll.scrollToItem(0) }
    LaunchedEffect(scroll) { snapshotFlow { scroll.isScrollInProgress }.filter { it }.collect { focus.clearFocus() } }
    LoadMoreAtEnd(scroll, found.hasMore && !found.loading && found.query == query, model::loadMore)

    SbScreen(t(if (forLog) "movies.log.title" else "movies.search.title")) { padding ->
        Column(Modifier.fillMaxSize().imePadding()) {
            SearchField(text, { model.text.value = it.take(Rules.QUERY_MAX) }, t("movies.search.placeholder"), Modifier.padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(field))
            if (query.isEmpty()) {
                EmptyState(t("movies.search.nothingHere"), text = t("movies.search.nothingHereDetail"), icon = Lucide.Search)
                return@Column
            }
            LazyColumn(
                Modifier.fillMaxSize(), scroll, PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                fun results(films: List<Film>) = items(films, { it.tconst }, { "film" }) { film ->
                    val mark = when {
                        film is SearchResult && !library.isComplete -> Mark(
                            watchCount = if (film.watched) 1 else 0, onWatchlist = film.onWatchlist, favourite = film.favourite,
                        )
                        else -> library.mark(film.tconst)
                    }
                    FoundRow(
                        film, mark, { open(film) }, { actions.submit(Changes.watchlist(film, mark, !mark.onWatchlist)) },
                        { logging = film to mark }, Modifier.animateItem(),
                    )
                }
                if (own.isNotEmpty()) item("own") { Heading(t("movies.search.onPhone")) }
                results(own)
                if (rest.isNotEmpty() && own.isNotEmpty()) item("rest") { Heading(t("movies.search.catalogue")) }
                results(rest)
                val waits = found.loading || found.query != query
                when {
                    found.error != null && found.query == query -> item("error") { EndRow(found.error, model::retry) }
                    waits && own.isEmpty() && rest.isEmpty() -> item("wait") { ListSkeleton(5, 94.dp) }
                    waits && found.items.isNotEmpty() && found.query == query -> item("more") { EndRow() }
                    !waits && own.isEmpty() && rest.isEmpty() -> item("none") {
                        EmptyState(t("movies.search.empty", "q" to query), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, icon = Lucide.Search)
                    }
                }
            }
        }
    }
    logging?.let { (film, mark) -> LogSheet(film, mark, { logging = null }) }
}

private const val OWN_FIRST = 5

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(start = 4.dp, top = 6.dp).semantics { heading() }, style = Sb.type.label, color = Sb.colors.muted)

@Composable
private fun FoundRow(film: Film, mark: Mark, onOpen: () -> Unit, onWatchlist: () -> Unit, onSeen: () -> Unit, modifier: Modifier) {
    val haptics = rememberHaptics()
    val named = film.title + (film.year?.let { " ($it)" } ?: "")
    FilmRow(
        film, onOpen, modifier, meta = listOfNotNull(film.year?.toString(), film.directors.firstOrNull()).joinToString(" · "),
        detail = {
            if (film.originalTitle.isNotEmpty() && film.originalTitle != film.title) Text(
                film.originalTitle, style = Sb.type.small.copy(fontStyle = if (Rules.isLatin(film.originalTitle)) FontStyle.Italic else FontStyle.Normal),
                color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (mark.isWatched || mark.onWatchlist) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (mark.isWatched) Pill(t("movies.badge.watched"), color = Sb.colors.accent)
                if (mark.onWatchlist) Pill(t("movies.badge.watchlist"))
            }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!mark.isWatched || mark.onWatchlist) SbIconButton(
                if (mark.onWatchlist) Lucide.BookmarkCheck else Lucide.BookmarkPlus,
                t(if (mark.onWatchlist) "movies.search.removeWatchlist" else "movies.search.addWatchlist", "title" to named),
                {
                    haptics.tick()
                    onWatchlist()
                },
                tint = if (mark.onWatchlist) Sb.colors.onAccent else Sb.colors.text, fill = if (mark.onWatchlist) Sb.colors.accent else Sb.colors.raised,
            )
            SbIconButton(Lucide.Check, t("movies.search.logWatched", "title" to named), onSeen, tint = Sb.colors.accent, fill = Sb.colors.raised)
        }
    }
}
