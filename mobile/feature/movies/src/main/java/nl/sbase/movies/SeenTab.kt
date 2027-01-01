package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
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
fun SeenTab(library: Library, padding: PaddingValues, goTo: (Tab) -> Unit) {
    val actions = rememberMovieActions()
    val navigate = LocalNavigate.current
    val open = rememberOpenFilm()
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    val year by rememberDoc(Docs.year)
    var thisYearOnly by rememberSaveable { mutableStateOf(true) }
    var filter by rememberSaveable(stateSaver = SeenFilter.saver) { mutableStateOf(SeenFilter()) }
    var hiddenOpen by rememberSaveable { mutableStateOf(false) }
    val now = remember { Dates.today().year }
    val refresh = { actions.refresh(Docs.watched(0), Docs.favourites, Docs.hidden, Docs.year) }

    PullRefresh(library.refreshing, refresh) {
        Loaded(library.state(library.watched), refresh) { all ->
            val stats = remember(all, thisYearOnly, year.data) { Rules.stats(all, if (thisYearOnly) now else null, year.data?.hours) }
            val added = remember(all) { all.count { it.lastWatchedOn?.startsWith("$now-") == true } }
            val items = remember(all, filter) { all.filter(filter::accepts) }
            val rows = remember(items) { seenRows(items, now) }
            LazyColumn(Modifier.fillMaxSize(), scroll, padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("total") {
                    Row(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(10.dp)) {
                        Text(Rules.count(all.size), style = Sb.type.text, color = Sb.colors.subtle)
                        if (added > 0) Text(t("movies.gezien.thisYear", "n" to added), style = Sb.type.title, color = Sb.colors.accent)
                    }
                }
                item("favourites") { FavouritesRow(library.favourites, { open(it) }, { goTo(Tab.Favourites) }) }
                item("tiles") { Tiles(stats, thisYearOnly) }
                item("genres") {
                    GenreCard(stats, thisYearOnly, { thisYearOnly = it }, filter.genre) { genre ->
                        filter = filter.copy(genre = if (filter.genre == genre) null else genre)
                        // To the list, past the cards above it.
                        scope.launch { scroll.animateScrollToItem(5) }
                    }
                }
                item("hidden") { HiddenRow(library.hidden?.size ?: 0) { hiddenOpen = true } }
                item("recent") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(t("movies.gezien.recent"), Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() }, style = Sb.type.heading)
                        if (all.size > 1) SeenFilters(all, filter, items.size) { filter = it }
                    }
                }
                if (all.isEmpty()) item("empty") {
                    EmptyState(t("movies.gezien.empty"), icon = Glyphs.seen) {
                        SbButton(t("movies.logMovie"), { navigate("/movies/search?log=1") }, kind = ButtonKind.Primary)
                    }
                } else if (items.isEmpty()) item("none") {
                    EmptyState(t("movies.list.noneFiltered")) { SbButton(t("movies.list.clearFilters"), { filter = SeenFilter() }) }
                }
                items(rows, { if (it is SeenRow.Film) it.item.tconst else "year-" + (it as SeenRow.Year).name }, { it is SeenRow.Film }) { row ->
                    when (row) {
                        is SeenRow.Year -> Text(row.name, Modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() }, style = Sb.type.number, color = Sb.colors.muted)
                        is SeenRow.Film -> SeenFilm(row.item, { open(row.item) }, Modifier.animateItem()) {
                            actions.submit(Changes.favourite(row.item, library.mark(row.item.tconst), !row.item.favourite))
                        }
                    }
                }
            }
        }
    }
    if (hiddenOpen) HiddenSheet(library) { hiddenOpen = false }
}

@Composable
private fun SeenFilm(item: WatchedItem, onOpen: () -> Unit, modifier: Modifier, onFavourite: () -> Unit) {
    val day = Rules.dayMonth(item.lastWatchedOn)
    SwipeRow(
        modifier,
        toRight = SwipeAction(Glyphs.heart, Mov.pink, t(if (item.favourite) "movies.change.offFavourites" else "movies.favourite.offHint"), leaves = false, run = onFavourite),
    ) {
        Row(
            Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(Sb.colors.cardRadius), onTap = onOpen).background(Sb.colors.surface)
                .heightIn(min = 70.dp).padding(start = 8.dp, top = 10.dp, end = 16.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(day?.first ?: "–", style = Sb.type.number, maxLines = 1)
                Text(day?.second ?: t("movies.gezien.undated"), style = Sb.type.tiny, color = Sb.colors.muted, maxLines = 1)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, Modifier.weight(1f, fill = false), style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.favourite) {
                        val marker = t("movies.favourites.marker")
                        Heart(true, Modifier.semantics { contentDescription = marker }, 14.dp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RatingDots(item.rating)
                    if (item.watchCount > 1) Text(t("movies.gezien.rewatches", "n" to item.watchCount), style = Sb.type.small, color = Sb.colors.muted)
                }
            }
            item.genres.firstOrNull()?.let { Text(Rules.genre(it), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1) }
        }
    }
}

@Composable
private fun FavouritesRow(films: List<Favourite>?, onOpen: (Film) -> Unit, onAll: () -> Unit) {
    val items = films ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(t("movies.favourites.title"), Modifier.semantics { heading() }, style = Sb.type.heading)
            if (items.isNotEmpty()) Text(items.size.toString(), Modifier.weight(1f), style = Sb.type.number, color = Sb.colors.muted)
            if (items.isNotEmpty()) SbButton(t("movies.favourites.all"), onAll, kind = ButtonKind.Ghost, compact = true)
        }
        if (items.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface).padding(16.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Heart(false, off = Mov.pink)
                Text(t("movies.favourites.empty"), style = Sb.type.small, color = Sb.colors.muted)
            }
        } else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items.take(12), { it.tconst }) { film ->
                Column(Modifier.animateItem().width(112.dp).tap(shape = RoundedCornerShape(16.dp)) { onOpen(film) }, Arrangement.spacedBy(8.dp)) {
                    FilmArt(film, Modifier.fillMaxWidth().aspectRatio(2f / 3).clip(RoundedCornerShape(16.dp)))
                    Text(film.title, Modifier.padding(horizontal = 2.dp), style = Sb.type.label, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun HiddenRow(count: Int, onOpen: () -> Unit) = SbCard(onClick = onOpen, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallTile(Lucide.EyeOff)
        Column(Modifier.weight(1f)) {
            Text(t("movies.gezien.hidden"), style = Sb.type.title)
            Text(t("movies.gezien.hiddenHint"), style = Sb.type.small, color = Sb.colors.muted)
        }
        Text(count.toString(), style = Sb.type.number, color = Sb.colors.subtle)
        Icon(Lucide.ChevronRight, null, tint = Sb.colors.muted)
    }
}

@Composable
fun FavouritesTab(library: Library, padding: PaddingValues, goTo: (Tab) -> Unit) {
    val actions = rememberMovieActions()
    val open = rememberOpenFilm()
    val refresh = { actions.refresh(Docs.favourites) }
    val scroll = rememberLazyListState()
    PullRefresh(library.refreshing, refresh) {
        Loaded(library.state(library.favourites), refresh) { items ->
            LazyColumn(Modifier.fillMaxSize(), scroll, padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item("total") { Caption(Rules.count(items.size) + " · " + t("movies.favourites.caption")) }
                if (items.isEmpty()) item("empty") {
                    EmptyState(t("movies.favourites.empty"), icon = Glyphs.favourites) { SbButton(t("movies.favourites.emptyAction"), { goTo(Tab.Seen) }) }
                }
                items(items, { it.tconst }) { film ->
                    FilmRow(film, { open(film) }, Modifier.animateItem(), detail = { RatingDots(film.rating) }) {
                        HeartButton(t("movies.favourites.removeLabel", "title" to film.title), true) {
                            val was = library.mark(film.tconst)
                            actions.submitWithUndo(Changes.favourite(film, was, false), film.title) { Changes.favourite(film, was.copy(favourite = false), true) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GenreBars(genres: List<Rules.GenreCount>, chosen: String?, onPick: (String) -> Unit) {
    val most = genres.maxOfOrNull { it.count } ?: 1
    val summary = t("movies.gezien.genreChart", "list" to genres.joinToString { "${Rules.genre(it.genre)} ${it.count}" })
    Row(Modifier.fillMaxWidth().semantics { contentDescription = summary }, Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        genres.forEachIndexed { index, bar ->
            val share by androidx.compose.animation.core.animateFloatAsState(
                (bar.count.toFloat() / most).coerceAtLeast(0.08f),
                if (Sb.reducedMotion) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(0.7f, 200f), label = "bar",
            )
            val dim = chosen != null && chosen != bar.genre
            Column(
                Modifier.weight(1f).tap(shape = RoundedCornerShape(12.dp), label = t("movies.list.filter")) { onPick(bar.genre) },
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
            ) {
                Text(bar.count.toString(), style = Sb.type.number)
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 8.dp).then(Modifier.barHeight { share }).clip(RoundedCornerShape(12.dp))
                        .background(Mov.bars[index % 5].copy(alpha = if (dim) 0.35f else 1f)),
                )
                Text(
                    Rules.genre(bar.genre), Modifier.fillMaxWidth(), style = Sb.type.tiny, color = Sb.colors.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
