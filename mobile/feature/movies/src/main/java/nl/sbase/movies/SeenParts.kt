package nl.sbase.movies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented

/** What the list of watched films is narrowed down to. Rating 0 stands for none given, year 0 for day unknown. */
internal data class SeenFilter(val genre: String? = null, val rating: Int? = null, val year: Int? = null) {
    val isOn get() = genre != null || rating != null || year != null

    fun accepts(item: WatchedItem) = (genre == null || genre in item.genres) && (rating == null || rating == (item.rating ?: 0)) &&
        (year == null || year == (item.lastWatchedOn?.take(4)?.toIntOrNull() ?: 0))

    companion object {
        val saver = listSaver<SeenFilter, Any?>({ listOf(it.genre, it.rating, it.year) }, { SeenFilter(it[0] as String?, it[1] as Int?, it[2] as Int?) })
    }
}

@Composable
internal fun SeenFilters(all: List<WatchedItem>, filter: SeenFilter, left: Int, onChange: (SeenFilter) -> Unit) {
    val genres = remember(all) { all.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val ratings = remember(all) { all.map { it.rating ?: 0 }.distinct().sortedDescending() }
    val years = remember(all) { all.map { it.lastWatchedOn?.take(4)?.toIntOrNull() ?: 0 }.distinct().sortedDescending() }
    fun rating(value: Int) = if (value == 0) t("movies.list.noRating") else Rules.word(value)
    fun year(value: Int) = if (value == 0) t("movies.list.undated") else value.toString()
    Row(verticalAlignment = Alignment.CenterVertically) {
        ChipRow(Modifier.weight(1f), PaddingValues(0.dp)) {
            FilterChip(t("movies.voorJou.genre"), filter.genre, genres, Rules::genre) { onChange(filter.copy(genre = it)) }
            FilterChip(t("movies.list.rating"), filter.rating, ratings, ::rating) { onChange(filter.copy(rating = it)) }
            FilterChip(t("movies.list.year"), filter.year, years, ::year) { onChange(filter.copy(year = it)) }
            if (filter.isOn) SbChip(Rules.count(left), false, { onChange(SeenFilter()) }, icon = Lucide.X)
        }
    }
}

@Composable
private fun <T : Any> FilterChip(name: String, value: T?, options: List<T>, label: (T) -> String, onPick: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SbChip(value?.let(label) ?: name, value != null, { open = true }, icon = Lucide.ChevronDown)
        SbMenu(open, { open = false }, listOfNotNull(if (value == null) null else MenuItem(t("movies.voorJou.all")) { onPick(null) }) + options.map { MenuItem(label(it)) { onPick(it) } })
    }
}

@Composable
internal fun Tiles(stats: Rules.Stats, year: Boolean) = Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
    @Composable
    fun tile(value: String, unit: String, label: String) = SbCard(Modifier.weight(1f).fillMaxHeight()) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RollingNumber(value, style = Sb.type.figure)
            Text(unit, Modifier.padding(bottom = 4.dp), style = Sb.type.number, color = Sb.colors.muted)
        }
        Space(4.dp)
        Text(label, style = Sb.type.small, color = Sb.colors.muted)
    }
    tile(stats.hours.toString(), t("movies.gezien.hoursUnit"), t(if (year) "movies.gezien.hoursYear" else "movies.gezien.hoursAll"))
    tile(Rules.average(stats.average), "/5", t("movies.gezien.average"))
}

@Composable
internal fun GenreCard(stats: Rules.Stats, year: Boolean, onYear: (Boolean) -> Unit, chosen: String?, onPick: (String) -> Unit) = SbCard(padding = PaddingValues(18.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(t("movies.gezien.byGenre"), Modifier.weight(1f).semantics { heading() }, style = Sb.type.heading)
        Box(Modifier.width(160.dp)) {
            Segmented(listOf(true to t("movies.gezien.period.year"), false to t("movies.gezien.period.all")), year, onYear, Modifier.clip(RoundedCornerShape(24.dp)))
        }
    }
    Space(14.dp)
    if (stats.genres.isEmpty()) Text(t("movies.gezien.noGenres"), Modifier.padding(vertical = 24.dp), style = Sb.type.text, color = Sb.colors.muted)
    else GenreBars(stats.genres, chosen, onPick)
}

/** A height that is read while measuring, so its animation does not recompose. */
internal fun Modifier.barHeight(share: () -> Float) = layout { measurable, limits ->
    val height = (104.dp.toPx() * share()).roundToInt().coerceAtLeast(0)
    val placed = measurable.measure(limits.copy(minHeight = height, maxHeight = height))
    layout(placed.width, placed.height) { placed.place(0, 0) }
}

/** Films that the user does not want as a tip. */
@Composable
internal fun HiddenSheet(library: Library, onClose: () -> Unit) {
    val actions = rememberMovieActions()
    val films = library.hidden.orEmpty()
    SbSheet(onClose, title = t("movies.verborgen.title"), scrolls = false) {
        Text(t("movies.verborgen.caption"), style = Sb.type.text, color = Sb.colors.muted)
        if (films.isEmpty()) EmptyState(t("movies.verborgen.empty"), icon = Lucide.EyeOff)
        else LazyColumn(Modifier.heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(films, { it.tconst }) { film ->
                Row(Modifier.animateItem().fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    FilmArt(film, Modifier.size(40.dp, 56.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(film.title, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Rules.meta(film), style = Sb.type.small, color = Sb.colors.muted)
                    }
                    SbButton(t("movies.verborgen.restore"), { actions.submit(Changes.undismiss(film, library.mark(film.tconst))) }, kind = ButtonKind.Ghost, compact = true)
                }
            }
        }
    }
}
