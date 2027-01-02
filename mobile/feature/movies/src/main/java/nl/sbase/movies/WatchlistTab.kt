package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

@Composable
internal fun WatchlistTab(library: Library, model: LibraryModel, padding: PaddingValues, go: Go) {
    val actions = rememberMovieActions()
    val open = rememberOpenFilm()
    val scroll = rememberLazyListState()
    var sort by rememberSaveable { mutableStateOf(Rules.Sort.added) }
    val refresh = { actions.refresh(Docs.watchlist) }
    val visit = rememberVisit(library.watchlist != null)
    DisposableEffect(model) { onDispose(model::commit) }

    PullRefresh(library.refreshing, refresh) {
        Loaded(library.state(library.watchlist), refresh, skeleton = { Box(Modifier.padding(padding)) { LoadingLine() } }) { all ->
            val leaving = model.leaving.toList()
            val items = remember(all, sort, leaving) { Rules.sorted(all.filter { it.tconst !in leaving }, sort) }
            var sorted by rememberSaveable { mutableStateOf(sort) }
            LaunchedEffect(sort) {
                if (sorted != sort) scroll.scrollToItem(0)
                sorted = sort
            }
            LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = padding) {
                item("head") {
                    val saved = Rules.runtime(items.sumOf { it.runtime ?: 0 })
                    PageHead(Rules.count(items.size), if (saved.isEmpty()) null else t("movies.watchlist.saved", "runtime" to saved))
                }
                item("sort") {
                    Segments(
                        Rules.Sort.entries.map { it to t("movies.watchlist.sort.${it.name}") }, sort, { sort = it }, Modifier.padding(top = 24.dp),
                        accent = false, name = { t("movies.watchlist.sort.${it.name}Full") },
                    )
                }
                model.removed?.let { item("undo") { UndoBar(it, model::undo) } }
                if (items.isEmpty()) item("empty") {
                    Box(Modifier.padding(top = 24.dp)) { EmptyPanel(t("movies.watchlist.empty"), t("movies.watchlist.emptyAction")) { go.to(Tab.ForYou) } }
                }
                itemsIndexed(items, { _, item -> item.tconst }, { _, _ -> "film" }) { index, item ->
                    Box(Modifier.padding(top = if (index == 0) 24.dp else 12.dp).moves(this).staggered(visit, index)) {
                        WatchlistRow(item, { open(item) }, { model.remove(item) }, { go.log(item, library.mark(item.tconst)) }) {
                            val was = Mark(onWatchlist = true, addedAt = item.addedAt, match = item.match)
                            actions.submitWithUndo(Changes.dismiss(item, was), t("movies.detail.dismiss")) {
                                Changes.watchlist(item, Mark(dismissed = true, match = item.match), true)
                            }
                        }
                    }
                }
                if (items.isNotEmpty()) item("hint") {
                    Text(
                        t("movies.watchlist.swipeHint"), Modifier.fillMaxWidth().padding(top = 24.dp),
                        style = Say.tiny, color = Sb.colors.muted, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun UndoBar(item: WatchlistItem, onUndo: () -> Unit) = Row(
    Modifier.padding(top = 24.dp).fillMaxWidth().background(Sb.colors.raised, RoundedCornerShape(16.dp)).padding(start = 16.dp, top = 6.dp, end = 6.dp, bottom = 6.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Text(
        t("movies.watchlist.removed", "title" to item.title), Modifier.weight(1f), style = Say.note, color = FinColors.soft,
        maxLines = if (isLargeText) 2 else 1, overflow = TextOverflow.Ellipsis,
    )
    Box(Modifier.heightIn(min = 44.dp).tap(shape = CircleShape, onTap = onUndo).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text(t("movies.watchlist.undo"), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.accent)
    }
}

@Composable
private fun WatchlistRow(item: WatchlistItem, onOpen: () -> Unit, onRemove: () -> Unit, onSeen: () -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    var menu by remember { mutableStateOf(false) }
    SwipeFilm(
        toRight = Swipe(t("movies.watchlist.markWatched"), Sb.colors.accent, Sb.colors.onAccent, onSeen),
        toLeft = Swipe(t("movies.watchlist.remove"), Sb.colors.danger, FinColors.dangerInk, onRemove),
    ) {
        FilmRow(
            item, onOpen,
            onLongPress = {
                haptics.lift()
                menu = true
            },
            detail = item.match?.let { { MatchLine(it) } },
        ) {
            RoundButton(t("movies.watchlist.removeLabel", "title" to item.title), onRemove, fill = Sb.colors.surface) {
                Icon(Lucide.Trash2, null, Modifier.size(18.dp), tint = Sb.colors.muted)
            }
            RoundButton(t("movies.watchlist.markWatchedLabel", "title" to item.title), onSeen) { Icon(Glyphs.tick, null, Modifier.size(20.dp), tint = Sb.colors.accent) }
        }
        SbMenu(menu, { menu = false }, listOf(
            MenuItem(t("movies.log.eyebrow"), Lucide.Check, onClick = onSeen),
            MenuItem(t("movies.detail.dismiss"), Lucide.EyeOff, onClick = onDismiss),
            MenuItem(t("movies.watchlist.remove"), Lucide.Trash2, danger = true, onClick = onRemove),
        ))
    }
}
