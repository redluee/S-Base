package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Ellipsis
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.tap

@Composable
internal fun FavouritesTab(library: Library, padding: PaddingValues, go: Go) {
    val actions = rememberMovieActions()
    val open = rememberOpenFilm()
    val refresh = { actions.refresh(Docs.favourites) }
    val scroll = rememberLazyListState()
    val visit = rememberVisit(library.favourites != null)
    PullRefresh(library.refreshing, refresh) {
        Loaded(library.state(library.favourites), refresh, skeleton = { Box(Modifier.padding(padding)) { LoadingLine() } }) { items ->
            LazyColumn(Modifier.fillMaxSize(), scroll, padding) {
                item("head") { PageHead(Rules.count(items.size), t("movies.favourites.caption")) }
                if (items.isEmpty()) item("empty") {
                    Box(Modifier.padding(top = 24.dp)) {
                        EmptyPanel(
                            t("movies.favourites.empty"), t("movies.favourites.emptyAction"), head = { Heart(false, Modifier.padding(top = 16.dp), 32.dp, Mov.pink) },
                        ) { go.to(Tab.Seen) }
                    }
                }
                itemsIndexed(items, { _, item -> item.tconst }) { index, film ->
                    Box(Modifier.padding(top = if (index == 0) 24.dp else 12.dp).moves(this).staggered(visit, index)) {
                        FilmRow(film, { open(film) }, detail = { RatingDots(film.rating) }) {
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
}

/** The favourites on Gezien: a row of posters. */
@Composable
internal fun FavouritesRow(films: List<Favourite>?, onOpen: (Film) -> Unit, onAll: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (films.isNullOrEmpty()) 0.dp else 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(t("movies.favourites.title"), Modifier.alignByBaseline().semantics { heading() }, style = Say.step)
        if (!films.isNullOrEmpty()) {
            Text(films.size.toString(), Modifier.weight(1f).alignByBaseline(), style = Say.stat.copy(fontSize = 13.sp, letterSpacing = 0.em), color = Sb.colors.muted)
            Box(Modifier.alignByBaseline().heightIn(min = 44.dp).offset(x = 8.dp).tap(shape = CircleShape, onTap = onAll).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Text(t("movies.favourites.all"), style = Say.note.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.subtle)
            }
        }
    }
    when {
        films == null -> Skeleton(Modifier.fillMaxWidth().height(196.dp), 24.dp)
        films.isEmpty() -> Row(
            Modifier.fillMaxWidth().background(Sb.colors.surface, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Heart(false, color = Mov.pink)
            Text(t("movies.favourites.empty"), style = Say.note, color = Sb.colors.muted)
        }
        else -> {
            val scroll = rememberLazyListState()
            LazyRow(
                Modifier.bleed(20.dp), scroll, PaddingValues(start = 20.dp, end = 20.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                flingBehavior = rememberSnapFlingBehavior(scroll, SnapPosition.Start),
            ) {
                items(films.take(12), { it.tconst }) { film ->
                    Column(Modifier.width(112.dp).tap(shape = RoundedCornerShape(16.dp)) { onOpen(film) }, Arrangement.spacedBy(8.dp)) {
                        FilmArt(film, Modifier.fillMaxWidth().aspectRatio(2f / 3).clip(RoundedCornerShape(16.dp)))
                        Text(
                            film.title, Modifier.padding(horizontal = 2.dp), style = Say.note.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.25.em),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
