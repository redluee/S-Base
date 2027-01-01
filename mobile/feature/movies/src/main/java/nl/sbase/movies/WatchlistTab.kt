package nl.sbase.movies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberHaptics

@Composable
fun WatchlistTab(library: Library, model: LibraryModel, padding: PaddingValues, goTo: (Tab) -> Unit) {
    val actions = rememberMovieActions()
    val notices = LocalNotices.current
    val open = rememberOpenFilm()
    val haptics = rememberHaptics()
    val scroll = rememberLazyListState()
    var sort by rememberSaveable { mutableStateOf(Rules.Sort.added) }
    var logging by remember { mutableStateOf<WatchlistItem?>(null) }
    val refresh = { actions.refresh(Docs.watchlist) }

    PullRefresh(library.refreshing, refresh) {
        Loaded(library.state(library.watchlist), refresh) { all ->
            val leaving = model.leaving.toList()
            val items = remember(all, sort, leaving) { Rules.sorted(all.filter { it.tconst !in leaving }, sort) }
            var sorted by rememberSaveable { mutableStateOf(sort) }
            LaunchedEffect(sort) {
                if (sorted != sort) scroll.scrollToItem(0)
                sorted = sort
            }
            LazyColumn(Modifier.fillMaxSize(), scroll, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("total") {
                    val saved = Rules.runtime(items.sumOf { it.runtime ?: 0 })
                    Caption(Rules.count(items.size) + if (saved.isEmpty()) "" else " · " + t("movies.watchlist.saved", "runtime" to saved))
                }
                if (items.size > 1) item("sort") {
                    Segmented(Rules.Sort.entries.map { it to t("movies.watchlist.sort.${it.name}") }, sort, { sort = it })
                }
                if (items.isEmpty()) item("empty") {
                    EmptyState(t("movies.watchlist.empty"), Modifier.animateItem(), icon = Glyphs.watchlist) {
                        SbButton(t("movies.watchlist.emptyAction"), { goTo(Tab.ForYou) })
                    }
                }
                items(items, { it.tconst }, { "film" }) { item ->
                    var menu by remember { mutableStateOf(false) }
                    val remove = { model.remove(item, notices) }
                    Box(Modifier.animateItem()) {
                        SwipeRow(
                            toRight = SwipeAction(Lucide.Check, Sb.colors.accent, t("movies.watchlist.markWatched"), leaves = false) { logging = item },
                            toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("movies.watchlist.remove"), run = remove),
                        ) {
                            FilmRow(
                                item, { open(item) },
                                onLongPress = {
                                    haptics.lift()
                                    menu = true
                                },
                                detail = item.match?.let { { MatchText(it) } },
                            ) {
                                SbIconButton(
                                    Lucide.Check, t("movies.watchlist.markWatchedLabel", "title" to item.title), { logging = item },
                                    tint = Sb.colors.accent, fill = Sb.colors.raised,
                                )
                            }
                        }
                        SbMenu(menu, { menu = false }, listOf(
                            MenuItem(t("movies.log.eyebrow"), Lucide.Check) { logging = item },
                            MenuItem(t("movies.detail.dismiss"), Lucide.EyeOff) {
                                val was = Mark(onWatchlist = true, addedAt = item.addedAt, match = item.match)
                                actions.submitWithUndo(Changes.dismiss(item, was), t("movies.detail.dismiss")) {
                                    Changes.watchlist(item, Mark(dismissed = true, match = item.match), true)
                                }
                            },
                            MenuItem(t("movies.watchlist.remove"), Lucide.Trash2, danger = true, onClick = remove),
                        ))
                    }
                }
                if (items.isNotEmpty()) item("hint") {
                    Text(
                        t("movies.watchlist.swipeHint"), Modifier.fillMaxWidth().padding(8.dp),
                        style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    logging?.let { item -> LogSheet(item, library.mark(item.tconst), { logging = null }) }
}
