package nl.sbase.movies

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.BookmarkPlus
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Share2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.SyncHint
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

/** One film: what it is about, and everything the user keeps about it. */
@Composable
fun DetailScreen(tconst: String) = MovTheme {
    if (!Rules.isTconst(tconst)) return@MovTheme SbScreen("") { EmptyState(t("movies.notFound")) }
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
        state.isLoading || !library.settled -> SbScreen("") {
            Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(16.dp)) {
                Skeleton(Modifier.fillMaxWidth().height(240.dp), 24.dp)
                repeat(3) { Skeleton(Modifier.fillMaxWidth().height(60.dp)) }
            }
        }
        else -> SbScreen("") { FailureState(state.error, refresh) }
    }
}

@Composable
private fun Page(film: Film, detail: Detail?, mark: Mark, refreshing: Boolean, failed: Boolean, actions: MovieActions, refresh: () -> Unit) {
    val haptics = rememberHaptics()
    val scroll = rememberScrollState()
    var logging by rememberSaveable { mutableStateOf(false) }
    val calm = Sb.reducedMotion
    NoticeRoom(BAR_HEIGHT)
    Box(Modifier.fillMaxSize().background(Sb.colors.background), contentAlignment = Alignment.TopCenter) {
        PullRefresh(refreshing, refresh) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(340.dp).clipToBounds()) {
                    FilmArt(
                        film, Modifier.fillMaxSize().graphicsLayer {
                            if (calm) return@graphicsLayer
                            translationY = scroll.value * 0.45f
                        },
                        "w1280", banner = true,
                    )
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(170.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Sb.colors.background))))
                }
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().offset(y = (-56).dp).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    Title(film, detail?.language)
                    if (mark.dismissed) Notice(t("movies.detail.dismissed"))
                    detail?.match?.let { MatchCard(it.percent) }
                    if (mark.isWatched) {
                        RatingCard(mark.rating) { actions.submit(Changes.rate(film, mark, it)) }
                        val entry = detail?.entry
                        if (entry != null) History(film, entry, actions)
                        else if (!refreshing) Notice(t("movies.detail.historyOffline"))
                    }
                    detail?.streaming?.let { StreamingServices(it) }
                    Story(film, detail, refreshing, failed)
                    if (detail != null) {
                        Names(t("movies.detail.cast"), detail.cast)
                        Names(t("movies.detail.writers"), detail.writers)
                    }
                    Space(70.dp)
                    Box(Modifier.navigationBarsPadding())
                }
            }
        }
        // Keeps the buttons readable once the page slides under them.
        Box(
            Modifier.fillMaxWidth().graphicsLayer { alpha = (scroll.value / 240.dp.toPx() - 0.5f).coerceIn(0f, 1f) }
                .background(Brush.verticalGradient(0.6f to Sb.colors.background, 1f to Color.Transparent)).statusBarsPadding().height(84.dp),
        )
        TopButtons(film, mark, actions)
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.3f to Sb.colors.background)).navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.widthIn(max = 720.dp).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp), Arrangement.spacedBy(10.dp)) {
                SbButton(
                    t(if (mark.onWatchlist && !isLargeText) "movies.detail.onWatchlist" else "movies.detail.watchlist"),
                    {
                        haptics.tick()
                        actions.submit(Changes.watchlist(film, mark, !mark.onWatchlist))
                    },
                    Modifier.weight(1f).height(56.dp), if (mark.onWatchlist) ButtonKind.Primary else ButtonKind.Default,
                    if (mark.onWatchlist) Lucide.BookmarkCheck else Lucide.BookmarkPlus, compact = true,
                )
                LightButton(t(if (mark.isWatched) "movies.detail.watchAgain" else "movies.detail.markWatched"), Modifier.weight(1.2f)) { logging = true }
            }
        }
    }
    if (logging) LogSheet(film, mark, { logging = false })
}

private val BAR_HEIGHT = 88.dp

@Composable
private fun TopButtons(film: Film, mark: Mark, actions: MovieActions) {
    val back = LocalBack.current
    val core = LocalCore.current
    val context = LocalContext.current
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        SbIconButton(Lucide.ArrowLeft, t("movies.detail.back"), back, fill = Mov.chip)
        Box(Modifier.weight(1f))
        Box(Modifier.background(Mov.chip, CircleShape)) { SyncHint() }
        SbIconButton(Lucide.Share2, t("movies.detail.share"), {
            core.files.shareText(context, "${film.title}${film.year?.let { " ($it)" } ?: ""}\nhttps://www.imdb.com/title/${film.tconst}/")
        }, fill = Mov.chip, iconSize = 20.dp)
        if (mark.isWatched) HeartButton(t("movies.favourite.label"), mark.favourite, Mov.chip) { actions.submit(Changes.favourite(film, mark, !mark.favourite)) }
        else SbIconButton(
            if (mark.dismissed) Lucide.RotateCcw else Lucide.EyeOff, t(if (mark.dismissed) "movies.detail.undismiss" else "movies.detail.dismiss"),
            {
                haptics.tick()
                actions.submit(if (mark.dismissed) Changes.undismiss(film, mark) else Changes.dismiss(film, mark))
            },
            fill = Mov.chip, iconSize = 20.dp,
        )
    }
}

@Composable
private fun Title(film: Film, language: String?) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    film.year?.let { Text(it.toString(), style = Sb.type.number, color = Mov.soft) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(film.title, Modifier.semantics { heading() }, style = Sb.type.figure.copy(fontSize = 36.sp, lineHeight = 39.sp), color = Mov.strong)
        if (film.originalTitle.isNotEmpty() && film.originalTitle != film.title) Text(
            film.originalTitle, style = Sb.type.text.copy(fontStyle = if (Rules.isLatin(film.originalTitle)) FontStyle.Italic else FontStyle.Normal), color = Sb.colors.subtle,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (chip in Rules.chips(film, language)) Tag(chip)
    }
}

@Composable
private fun Story(film: Film, detail: Detail?, refreshing: Boolean, failed: Boolean) {
    val story = detail?.overview ?: (film as? Movie)?.overview
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(t("movies.detail.story"), Modifier.semantics { heading() })
        when {
            story != null -> Text(story, style = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 24.sp))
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Eyebrow(title, Modifier.semantics { heading() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (name in names) Tag(name) }
    }
}
