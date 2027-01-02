package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import kotlin.Unit
import kotlinx.serialization.json.put
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.FinDark
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.currentModule
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

/** One film: what it is about, and everything the user keeps about it. */
@Composable
fun DetailScreen(tconst: String) = MovTheme {
    if (!Rules.isTconst(tconst)) return@MovTheme SbScreen(moduleTitle()) { Box(Modifier.padding(20.dp)) { EmptyPanel(t("movies.notFound")) } }
    val actions = rememberMovieActions()
    val state by rememberDoc(remember(tconst) { Docs.detail(tconst) })
    val library by libraryModel().library.collectAsStateWithLifecycle()
    val detail = state.data
    val film: Film? = detail ?: library.films[tconst] ?: Opened.get(tconst)
    // The film stays on screen when it leaves the last list that it was known from.
    LaunchedEffect(film) { film?.let(Opened::put) }
    val refresh = { actions.refresh(Docs.detail(tconst)) }
    when {
        film != null -> {
            val known = library.mark(tconst)
            Page(film, detail, if (detail != null) detail.entry.mark(detail.match?.percent ?: known.match) else known, state.refreshing, state.error != null, actions, refresh)
        }
        state.isLoading || !library.settled -> SbScreen(moduleTitle()) {
            Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Skeleton(Modifier.fillMaxWidth().height(284.dp), 0.dp)
                repeat(3) { Skeleton(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(60.dp), 24.dp) }
            }
        }
        else -> SbScreen(moduleTitle()) { FailureState(state.error, refresh) }
    }
}

@Composable
private fun moduleTitle() = currentModule()?.title.orEmpty()

@Composable
private fun Page(film: Film, detail: Detail?, mark: Mark, refreshing: Boolean, failed: Boolean, actions: MovieActions, refresh: () -> Unit) {
    val haptics = rememberHaptics()
    val scroll = rememberScrollState()
    var logging by rememberSaveable { mutableStateOf(false) }
    NoticeRoom(BAR_HEIGHT)
    SbScreen(moduleTitle()) {
        PullRefresh(refreshing, refresh) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth()) {
                    FilmArt(film, Modifier.fillMaxWidth().height(340.dp), "w1280", banner = true)
                    // On a light page dark ink needs the page itself under the year, so the fade is done there.
                    val full = if (Sb.colors.isLight) 0.6f else 1f
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(144.dp).background(Brush.verticalGradient(0f to Sb.colors.background.copy(alpha = 0f), full to Sb.colors.background)))
                    TopButtons(film, mark, actions)
                }
                Column(Modifier.pulledUp(56.dp).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Title(film, detail?.language, Modifier.arrive(Entrance.Rise))
                    if (mark.dismissed) Notice(t("movies.detail.dismissed"))
                    detail?.match?.let { MatchCard(it.percent, Modifier.arrive(Entrance.Rise, delay = 60)) }
                    detail?.streaming?.let { StreamingServices(it, Modifier.arrive(Entrance.Rise, delay = 80)) }
                    Story(film, detail, refreshing, failed, Modifier.arrive(Entrance.Rise, delay = 120))
                    if (detail != null) {
                        Names(t("movies.detail.cast"), detail.cast)
                        Names(t("movies.detail.writers"), detail.writers)
                    }
                    if (mark.isWatched) {
                        RatingCard(mark.rating) { actions.submit(Changes.rate(film, mark, it)) }
                        val entry = detail?.entry
                        if (entry != null) History(film, entry, actions)
                        else if (!refreshing) Notice(t("movies.detail.historyOffline"))
                    }
                    Spacer(Modifier.navigationBarsPadding().height(BAR_HEIGHT + 20.dp))
                }
            }
        }
        // The page fades out under the buttons.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(32.dp).background(Brush.verticalGradient(listOf(Sb.colors.background.copy(alpha = 0f), Sb.colors.background))))
            Row(
                Modifier.fillMaxWidth().background(Sb.colors.background).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
                Arrangement.spacedBy(10.dp),
            ) {
                SbButton(
                    t(if (mark.onWatchlist && !isLargeText) "movies.detail.onWatchlist" else "movies.detail.watchlist"),
                    {
                        haptics.tick()
                        actions.submit(Changes.watchlist(film, mark, !mark.onWatchlist))
                    },
                    Modifier.weight(1f).height(56.dp), if (mark.onWatchlist) ButtonKind.Primary else ButtonKind.Default,
                )
                LightButton(t(if (mark.isWatched) "movies.detail.watchAgain" else "movies.detail.markWatched"), Modifier.weight(1.3f)) { logging = true }
            }
        }
    }
    if (logging) LogSheet(film, mark, { logging = false })
}

private val BAR_HEIGHT = 84.dp

/** The heading lies over the lower end of the picture. */
private fun Modifier.pulledUp(by: Dp) = layout { measurable, limits ->
    val placed = measurable.measure(limits)
    layout(placed.width, placed.height - by.roundToPx()) { placed.place(0, -by.roundToPx()) }
}

@Composable
private fun TopButtons(film: Film, mark: Mark, actions: MovieActions) {
    val core = LocalCore.current
    val context = LocalContext.current
    val haptics = rememberHaptics()
    // They lie on the picture, which stays dark.
    SbTheme(FinDark) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
            RoundButton(t("movies.detail.share"), {
                val year = film.year?.let { " ($it)" }.orEmpty()
                core.files.shareText(context, "${film.title}$year\nhttps://www.imdb.com/title/${film.tconst}/")
            }, fill = Mov.chip) { Icon(Lucide.Share2, null, Modifier.size(18.dp), tint = Sb.colors.text) }
            if (mark.isWatched) HeartButton(t("movies.favourite.label"), mark.favourite, Mov.chip, 22.dp) { actions.submit(Changes.favourite(film, mark, !mark.favourite)) }
            else RoundButton(t(if (mark.dismissed) "movies.detail.undismiss" else "movies.detail.dismiss"), {
                haptics.tick()
                actions.submit(if (mark.dismissed) Changes.undismiss(film, mark) else Changes.dismiss(film, mark))
            }, fill = Mov.chip) { Icon(if (mark.dismissed) Glyphs.show else Glyphs.hide, null, Modifier.size(20.dp), tint = Sb.colors.text) }
        }
    }
}

@Composable
private fun Title(film: Film, language: String?, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
    film.year?.let { Eyebrow(it.toString(), color = FinColors.soft) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(film.title, Modifier.semantics { heading() }, style = Say.film.copy(lineBreak = LineBreak.Heading), color = FinColors.strong)
        if (film.originalTitle.isNotEmpty() && film.originalTitle != film.title) Text(
            film.originalTitle, style = Sb.type.text.copy(fontStyle = if (Rules.isLatin(film.originalTitle)) FontStyle.Italic else FontStyle.Normal), color = Sb.colors.subtle,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (chip in Rules.chips(film, language)) Box(Modifier.heightIn(min = 30.dp).background(Sb.colors.surface, CircleShape).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Text(chip, style = Say.tiny.copy(fontWeight = FontWeight.Medium))
        }
    }
}

@Composable
private fun Story(film: Film, detail: Detail?, refreshing: Boolean, failed: Boolean, modifier: Modifier) {
    val story = detail?.overview ?: (film as? Movie)?.overview
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow(t("movies.detail.story"), Modifier.semantics { heading() })
        when {
            story != null -> Text(story, style = Sb.type.text)
            detail != null -> Text(t("movies.detail.storyMissing"), style = Sb.type.text, color = Sb.colors.muted)
            failed && !refreshing -> Text(t("movies.detail.storyOffline"), style = Sb.type.text, color = Sb.colors.muted)
            else -> {
                val loading = t("movies.loading")
                Column(Modifier.semantics { contentDescription = loading }, Arrangement.spacedBy(8.dp)) {
                    Skeleton(Modifier.fillMaxWidth().height(14.dp))
                    Skeleton(Modifier.fillMaxWidth().height(14.dp))
                    Skeleton(Modifier.fillMaxWidth(0.6f).height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun Names(title: String, names: List<String>) {
    if (names.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow(title, Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (name in names) Tag(name) }
    }
}
