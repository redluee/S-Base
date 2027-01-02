package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.ListFilter
import com.composables.icons.lucide.Lucide
import kotlin.Unit
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

/** Rows of the history with the year above the first film of every year. */
internal sealed interface SeenRow {
    data class Year(val name: String) : SeenRow
    data class Film(val item: WatchedItem) : SeenRow
}

internal fun seenRows(items: List<WatchedItem>, thisYear: Int): List<SeenRow> = buildList {
    var last: String? = thisYear.toString()
    for (item in items) {
        val year = item.lastWatchedOn?.take(4)
        if (year != last) add(SeenRow.Year(year ?: t("movies.list.undated")))
        last = year
        add(SeenRow.Film(item))
    }
}

@Composable
internal fun SeenTab(library: Library, padding: PaddingValues, go: Go) {
    val actions = rememberMovieActions()
    val open = rememberOpenFilm()
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    val year by rememberDoc(Docs.year)
    var thisYearOnly by rememberSaveable { mutableStateOf(true) }
    var filter by rememberSaveable(stateSaver = SeenFilter.saver) { mutableStateOf(SeenFilter()) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var hiddenOpen by rememberSaveable { mutableStateOf(false) }
    val now = remember { Dates.today().year }
    val refresh = { actions.refresh(Docs.watched(0), Docs.favourites, Docs.hidden, Docs.year) }
    val visit = rememberVisit(library.watched != null)

    PullRefresh(library.refreshing, refresh) {
        Loaded(library.state(library.watched), refresh, skeleton = { Box(Modifier.padding(padding)) { LoadingLine() } }) { all ->
            val stats = remember(all, thisYearOnly, year.data) { Rules.stats(all, if (thisYearOnly) now else null, year.data?.hours) }
            val added = remember(all) { all.count { it.lastWatchedOn?.startsWith("$now-") == true } }
            val items = remember(all, filter) { all.filter(filter::accepts) }
            val rows = remember(items) { seenRows(items, now) }
            LazyColumn(Modifier.fillMaxSize(), scroll, padding) {
                item("head") { PageHead(Rules.count(all.size), if (added > 0) t("movies.gezien.thisYear", "n" to added) else null, accent = true) }
                item("favourites") { Box(Modifier.padding(top = 24.dp)) { FavouritesRow(library.favourites, { open(it) }, { go.to(Tab.Favourites) }) } }
                item("tiles") { Box(Modifier.padding(top = 24.dp)) { Tiles(stats, thisYearOnly) } }
                item("genres") {
                    Box(Modifier.padding(top = 12.dp)) {
                        GenreCard(stats, thisYearOnly, { thisYearOnly = it }, filter.genre) { genre ->
                            filter = filter.copy(genre = if (filter.genre == genre) null else genre)
                            // To the list, past the cards above it.
                            scope.launch { scroll.animateScrollToItem(RECENT) }
                        }
                    }
                }
                item("hidden") { Box(Modifier.padding(top = 12.dp)) { HiddenRow(library.hidden?.size ?: 0) { hiddenOpen = true } } }
                item("recent") {
                    Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("movies.gezien.recent"), Modifier.weight(1f).semantics { heading() }, style = Say.step)
                            if (all.size > 1) RoundButton(t("movies.list.filter"), { filtering = !filtering }, Modifier.offset(x = 12.dp), Color.Transparent) {
                                Icon(Lucide.ListFilter, null, Modifier.size(18.dp), tint = if (filter.isOn) Sb.colors.accent else Sb.colors.muted)
                            }
                        }
                        if (all.size > 1 && (filtering || filter.isOn)) Box(Modifier.padding(bottom = 12.dp)) { SeenFilters(all, filter, items.size) { filter = it } }
                    }
                }
                if (all.isEmpty()) item("empty") {
                    Box(Modifier.padding(top = 12.dp)) { EmptyPanel(t("movies.gezien.empty"), t("movies.logMovie")) { go.ask(Ask.Log) } }
                } else if (items.isEmpty()) item("none") {
                    Box(Modifier.padding(top = 12.dp)) { EmptyPanel(t("movies.list.noneFiltered"), t("movies.list.clearFilters")) { filter = SeenFilter() } }
                }
                itemsIndexed(rows, { _, row -> if (row is SeenRow.Film) row.item.tconst else "year-" + (row as SeenRow.Year).name }, { _, row -> row is SeenRow.Film }) { index, row ->
                    Box(Modifier.padding(top = if (index == 0) 0.dp else 10.dp).moves(this).staggered(visit, index)) {
                        when (row) {
                            is SeenRow.Year -> Eyebrow(row.name, Modifier.padding(top = 8.dp, bottom = 2.dp).semantics { heading() })
                            is SeenRow.Film -> SeenFilm(row.item, { open(row.item) }) {
                                actions.submit(Changes.favourite(row.item, library.mark(row.item.tconst), !row.item.favourite))
                            }
                        }
                    }
                }
            }
        }
    }
    if (hiddenOpen) HiddenSheet(library) { hiddenOpen = false }
}

/** The place of "Recent gezien" in the list. */
private const val RECENT = 5

/** `RecentRow` */
@Composable
private fun SeenFilm(item: WatchedItem, onOpen: () -> Unit, onFavourite: () -> Unit) {
    val day = Rules.dayMonth(item.lastWatchedOn)
    SwipeFilm(toRight = Swipe(t(if (item.favourite) "movies.change.offFavourites" else "movies.favourite.label"), Mov.pink, Mov.lightInk, onFavourite)) {
        Row(
            Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(24.dp), onTap = onOpen).background(Sb.colors.surface)
                .heightIn(min = 64.dp).padding(start = 8.dp, top = 10.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.widthIn(min = 44.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                Text(day?.first ?: "–", style = Say.stat.copy(lineHeight = 1.em), maxLines = 1)
                Micro(day?.second ?: t("movies.gezien.undated"))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, Modifier.weight(1f, fill = false), style = Say.name, maxLines = if (isLargeText) 2 else 1, overflow = TextOverflow.Ellipsis)
                    if (item.favourite) {
                        val marker = t("movies.favourites.marker")
                        Heart(true, Modifier.semantics { contentDescription = marker }, 14.dp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    RatingDots(item.rating)
                    if (item.watchCount > 1) Text(t("movies.gezien.rewatches", "n" to item.watchCount), style = Say.tiny, color = Sb.colors.muted)
                }
            }
            item.genres.firstOrNull()?.let { Text(Rules.genre(it), style = Say.tiny, color = Sb.colors.muted, maxLines = 1) }
        }
    }
}
