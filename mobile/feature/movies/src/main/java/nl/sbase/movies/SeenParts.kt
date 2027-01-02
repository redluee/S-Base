package nl.sbase.movies

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.tap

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
    fun tile(value: String, unit: String, label: String) = Column(
        Modifier.weight(1f).fillMaxHeight().background(Sb.colors.surface, RoundedCornerShape(24.dp)).padding(16.dp), Arrangement.spacedBy(8.dp),
    ) {
        Text(
            buildAnnotatedString {
                append(value)
                withStyle(SpanStyle(Sb.colors.muted, 18.sp, letterSpacing = 0.sp)) { append(unit) }
            },
            style = Say.figure, maxLines = 1,
        )
        Eyebrow(label)
    }
    tile(stats.hours.toString(), " " + t("movies.gezien.hoursUnit"), t(if (year) "movies.gezien.hoursYear" else "movies.gezien.hoursAll"))
    tile(Rules.average(stats.average), " /5", t("movies.gezien.average"))
}

@Composable
internal fun GenreCard(stats: Rules.Stats, year: Boolean, onYear: (Boolean) -> Unit, chosen: String?, onPick: (String) -> Unit) = Column(
    Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(24.dp)).padding(20.dp), Arrangement.spacedBy(18.dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t("movies.gezien.byGenre"), Modifier.weight(1f).semantics { heading() }, style = Say.step)
        Segments(listOf(true to t("movies.gezien.period.year"), false to t("movies.gezien.period.all")), year, onYear, Modifier.width(150.dp))
    }
    if (stats.genres.isEmpty()) Text(
        t("movies.gezien.noGenres"), Modifier.fillMaxWidth().padding(vertical = 24.dp), style = Say.note, color = Sb.colors.muted, textAlign = TextAlign.Center,
    )
    else GenreBars(stats.genres, chosen, onPick)
}

/** A tap on a bar narrows the list below down to that genre. */
@Composable
private fun GenreBars(genres: List<Rules.GenreCount>, chosen: String?, onPick: (String) -> Unit) {
    val most = genres.maxOfOrNull { it.count } ?: 1
    val bars = Mov.bars
    val summary = t("movies.gezien.genreChart", "list" to genres.joinToString { "${Rules.genre(it.genre)} ${it.count}" })
    Row(Modifier.fillMaxWidth().heightIn(min = 160.dp).semantics { contentDescription = summary }, Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        genres.forEachIndexed { index, bar ->
            key(bar.genre) {
                val share = animateFloatAsState(
                    (bar.count.toFloat() / most).coerceAtLeast(0.08f), if (Sb.reducedMotion) snap() else tween(800, easing = Motion.Bounce), label = "bar",
                )
                val color by animateColorAsState(bars[index % 5].copy(alpha = if (chosen != null && chosen != bar.genre) 0.35f else 1f), tween(200), label = "barColor")
                Column(
                    Modifier.weight(1f).tap(shape = RoundedCornerShape(12.dp), label = t("movies.list.filter"), scale = 1f) { onPick(bar.genre) },
                    Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                ) {
                    Text(bar.count.toString(), style = Say.stat.copy(fontSize = 14.sp, lineHeight = 1.43.em, letterSpacing = 0.em))
                    Box(Modifier.fillMaxWidth().height(104.dp).drawBehind {
                        val height = (size.height * share.value).coerceAtLeast(0f)
                        drawRoundRect(color, Offset(0f, size.height - height), Size(size.width, height), CornerRadius(12.dp.toPx()))
                    })
                    Micro(Rules.genre(bar.genre), Modifier.fillMaxWidth(), size = 9, spacing = 0.06f)
                }
            }
        }
        repeat(5 - genres.size) { Box(Modifier.weight(1f)) }
    }
}

@Composable
internal fun HiddenRow(count: Int, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().tap(shape = RoundedCornerShape(24.dp), scale = 1f, onTap = onOpen).background(Sb.colors.surface).heightIn(min = 64.dp)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(40.dp).background(Sb.colors.raised, CircleShape), contentAlignment = Alignment.Center) { Icon(Lucide.EyeOff, null, Modifier.size(18.dp), tint = Sb.colors.subtle) }
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(t("movies.gezien.hidden"), style = Say.name)
        Text(t("movies.gezien.hiddenHint"), style = Say.tiny, color = Sb.colors.muted)
    }
    Text(count.toString(), style = Say.stat, color = Sb.colors.subtle)
    Icon(Lucide.ChevronRight, null, Modifier.size(20.dp), tint = Sb.colors.muted)
}

/** Films that the user does not want as a tip. */
@Composable
internal fun HiddenSheet(library: Library, onClose: () -> Unit) {
    val actions = rememberMovieActions()
    val films = library.hidden.orEmpty()
    SbSheet(onClose, title = t("movies.verborgen.title"), caption = t("movies.verborgen.caption"), scrolls = false) {
        if (films.isEmpty()) EmptyNote(t("movies.verborgen.empty"))
        else LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(films, { it.tconst }) { film ->
                Row(
                    Modifier.moves(this).fillMaxWidth().background(Sb.colors.raised, RoundedCornerShape(20.dp)).padding(start = 8.dp, top = 8.dp, end = 10.dp, bottom = 8.dp),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    FilmArt(film, Modifier.size(40.dp, 56.dp).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                        Text(film.title, style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Rules.meta(film), style = Say.tiny, color = Sb.colors.muted)
                    }
                    SbButton(t("movies.verborgen.restore"), { actions.submit(Changes.undismiss(film, library.mark(film.tconst))) }, kind = ButtonKind.Ghost, compact = true)
                }
            }
        }
    }
}
