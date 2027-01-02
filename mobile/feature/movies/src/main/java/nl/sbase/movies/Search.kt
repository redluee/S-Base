package nl.sbase.movies

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import java.net.URLEncoder
import kotlin.Unit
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
import nl.sbase.core.net.encode
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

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

/**
 * Finds films, at once on the phone and a moment later in the whole catalogue, and logs them in the same sheet: "Gezien" shows the form, and
 * saving goes back to the results where they were.
 */
@Composable
internal fun FindSheet(library: Library, forLog: Boolean, onClose: () -> Unit) {
    val core = LocalCore.current
    val toasts = LocalToasts.current
    val model = viewModel { SearchModel(core) }
    var wantsFocus by rememberSaveable { mutableStateOf(true) }
    var picked by remember { mutableStateOf<Pair<Film, Mark>?>(null) }
    val draft = remember(picked) { LogDraft(picked?.second?.favourite == true) }
    val scroll = rememberLazyListState()
    val log = rememberLogger()
    LaunchedEffect(Unit) { if (wantsFocus) model.text.value = "" }
    DisposableEffect(toasts) {
        toasts.inSheet = true
        onDispose { toasts.inSheet = false }
    }
    SbSheet(
        onClose, title = t(if (picked == null && !forLog) "movies.search.title" else "movies.log.title"),
        unsaved = picked != null && draft.isTouched, scrolls = picked != null,
    ) {
        val now = picked
        if (now == null) Results(model, library, scroll, wantsFocus, { wantsFocus = false }) { film, mark -> picked = film to mark }
        else {
            BackHandler { picked = null }
            LogForm(now.first, draft, { picked = null }) {
                log(now.first, now.second, draft)
                picked = null
            }
        }
    }
}

@Composable
private fun ColumnScope.Results(model: SearchModel, library: Library, scroll: LazyListState, wantsFocus: Boolean, onFocus: () -> Unit, onSeen: (Film, Mark) -> Unit) {
    val open = rememberOpenFilm()
    val actions = rememberMovieActions()
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    val text by model.text.collectAsStateWithLifecycle()
    val found by model.found.collectAsStateWithLifecycle()
    val query = Rules.query(text)
    // With a connection the catalogue has the rest of them, in its own order.
    val all = found.error != null
    val own = remember(query, library, all) { library.search(query).let { if (all) it else it.take(OWN_FIRST) } }
    val films = remember(found, own, query) { if (query.isEmpty()) emptyList() else (own + found.items).distinctBy { it.tconst } }
    var shownFor by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(Unit) {
        if (wantsFocus) field.requestFocus()
        onFocus()
    }
    LaunchedEffect(query) {
        if (query != shownFor) scroll.scrollToItem(0)
        shownFor = query
    }
    LaunchedEffect(scroll) { snapshotFlow { scroll.isScrollInProgress }.filter { it }.collect { focus.clearFocus() } }
    LoadMoreAtEnd(scroll, found.hasMore && !found.loading && found.query == query, model::loadMore)

    Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box {
            SearchBox(text, { model.text.value = it.take(Rules.QUERY_MAX) }, Modifier.focusRequester(field))
            val room = with(LocalDensity.current) { TOAST_ROOM.roundToPx() }
            Popup(remember(room) { AboveBottom(room) }) {
                ToastPill(LocalToasts.current, Modifier.padding(horizontal = 16.dp))
            }
        }
        val waits = found.loading || found.query != query
        val status = when {
            query.isEmpty() -> t("movies.search.hint")
            found.error != null && found.query == query -> null
            films.isNotEmpty() -> null
            waits -> t("movies.search.loading")
            else -> t("movies.search.empty", "q" to query)
        }
        if (status != null) Text(status, Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.small, color = Sb.colors.muted)
        if (query.isNotEmpty()) found.error?.takeIf { found.query == query }?.let { problem ->
            Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(problem, Modifier.weight(1f), style = Sb.type.small, color = if (found.isOffline) Sb.colors.muted else Sb.colors.danger)
                SbButton(t("movies.retry"), model::retry, compact = true)
            }
        }
        if (films.isNotEmpty()) LazyColumn(Modifier.weight(1f, fill = false), scroll, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(films, { it.tconst }, { "film" }) { film ->
                val mark = when {
                    film is SearchResult && !library.isComplete ->
                        Mark(watchCount = if (film.watched) 1 else 0, onWatchlist = film.onWatchlist, favourite = film.favourite)
                    else -> library.mark(film.tconst)
                }
                FoundRow(film, mark, { open(film) }, { actions.submit(Changes.watchlist(film, mark, !mark.onWatchlist)) }) { onSeen(film, mark) }
            }
            if (waits && found.items.isNotEmpty() && found.query == query) item("more") { EndRow() }
        }
    }
}

private const val OWN_FIRST = 5

/** In the middle of the window, [room] from the bottom. */
private class AboveBottom(private val room: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
        IntOffset((windowSize.width - popupContentSize.width) / 2, windowSize.height - popupContentSize.height - room)
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    val accent = Sb.colors.accent
    val name = t("movies.search.label")
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = name }, singleLine = true, interactionSource = source,
        textStyle = Say.name.copy(fontSize = 16.sp, color = Sb.colors.text), cursorBrush = SolidColor(accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { field ->
            Row(
                Modifier.padding(horizontal = 0.dp).drawBehind {
                    if (!focused) return@drawBehind
                    val out = 3.dp.toPx()
                    drawRoundRect(accent, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(17.dp.toPx()), Stroke(2.dp.toPx()))
                }.fillMaxWidth().heightIn(min = 56.dp).background(Sb.colors.raised, RoundedCornerShape(14.dp)).padding(start = 16.dp, end = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Search, null, Modifier.size(20.dp), tint = Sb.colors.muted)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(t("movies.search.placeholder"), style = Say.name.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Sb.colors.muted, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) RoundButton(t("movies.search.clear"), { onChange("") }, fill = Color.Transparent) {
                    Icon(Lucide.X, null, Modifier.size(20.dp), tint = Sb.colors.muted)
                }
            }
        },
    )
}

@Composable
private fun FoundRow(film: Film, mark: Mark, onOpen: () -> Unit, onWatchlist: () -> Unit, onSeen: () -> Unit) {
    val haptics = rememberHaptics()
    val named = film.title + (film.year?.let { " ($it)" } ?: "")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(start = 6.dp, top = 6.dp, end = 4.dp, bottom = 6.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).tap(shape = RoundedCornerShape(16.dp), scale = 1f, onTap = onOpen), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            FilmArt(film, Modifier.size(42.dp, 60.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(film.title, style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (film.originalTitle.isNotEmpty() && film.originalTitle != film.title) Text(
                    film.originalTitle, style = Sb.type.small.copy(fontStyle = if (Rules.isLatin(film.originalTitle)) FontStyle.Italic else FontStyle.Normal),
                    color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(film.year?.toString(), film.directors.firstOrNull()).joinToString(" · ")
                if (meta.isNotEmpty()) Text(meta, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (mark.isWatched || mark.onWatchlist) Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp)) {
                    if (mark.isWatched) Badge(t("movies.badge.watched"), true)
                    if (mark.onWatchlist) Badge(t("movies.badge.watchlist"), false)
                }
            }
        }
        RoundButton(
            t(if (mark.isWatched && !mark.onWatchlist) "movies.search.alreadyWatched" else if (mark.onWatchlist) "movies.search.removeWatchlist" else "movies.search.addWatchlist", "title" to named),
            {
                haptics.tick()
                onWatchlist()
            },
            enabled = !mark.isWatched || mark.onWatchlist,
        ) { Icon(if (mark.onWatchlist) Lucide.BookmarkCheck else Lucide.Bookmark, null, Modifier.size(20.dp), tint = if (mark.onWatchlist) Sb.colors.accent else Sb.colors.subtle) }
        RoundButton(t("movies.search.logWatched", "title" to named), onSeen) { Icon(Glyphs.tick, null, Modifier.size(20.dp), tint = Sb.colors.accent) }
    }
}
