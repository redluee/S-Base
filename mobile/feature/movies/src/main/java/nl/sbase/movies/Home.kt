package nl.sbase.movies

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

enum class Tab(val key: String) {
    ForYou("voor-jou"), Watchlist("watchlist"), Seen("gezien"), Favourites("favorieten");

    val icon get() = when (this) {
        ForYou -> Glyphs.forYou
        Watchlist -> Glyphs.watchlist
        Seen -> Glyphs.seen
        Favourites -> Glyphs.favourites
    }

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: ForYou
    }
}

@Composable
fun MoviesHome(start: String?) = MovTheme {
    val navigate = LocalNavigate.current
    val model = libraryModel()
    val library by model.library.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.of(start)) }
    var asked by rememberSaveable { mutableStateOf(start) }
    LaunchedEffect(start) {
        if (start != asked) {
            asked = start
            tab = Tab.of(start)
        }
    }
    BackHandler(tab != Tab.ForYou) { tab = Tab.ForYou }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.commitAll() }
    NoticeRoom(NAV_HEIGHT)
    val calm = Sb.reducedMotion
    val kept = rememberSaveableStateHolder()
    SbScreen(
        t("movies.nav.${tab.key}"), large = true,
        actions = { SbIconButton(Lucide.Search, t("movies.nav.search"), { navigate("/movies/search") }) },
        fab = { SbFab(Lucide.Plus, t("movies.logMovieLabel"), { navigate("/movies/search?log=1") }) },
        bottom = { MoviesNav(tab) { tab = it } },
    ) { padding ->
        AnimatedContent(
            tab,
            transitionSpec = {
                if (calm) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                else {
                    val side = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(spring(0.8f, 500f)) { side * it / 8 } + fadeIn(tween(180))) togetherWith fadeOut(tween(90))
                }
            },
            label = "tab",
        ) { shown ->
            kept.SaveableStateProvider(shown.key) {
                Box(Modifier.fillMaxSize()) {
                    val inner = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding())
                    when (shown) {
                        Tab.ForYou -> ForYou(library, inner)
                        Tab.Watchlist -> WatchlistTab(library, model, inner) { tab = it }
                        Tab.Seen -> SeenTab(library, inner) { tab = it }
                        Tab.Favourites -> FavouritesTab(library, inner) { tab = it }
                    }
                }
            }
        }
    }
}

private val NAV_HEIGHT = 84.dp

/** Keeps messages above the bar at the bottom of this screen. */
@Composable
fun NoticeRoom(height: Dp) {
    val notices = LocalNotices.current
    DisposableEffect(height) {
        notices.room = height
        onDispose { if (notices.room == height) notices.room = 0.dp }
    }
}

@Composable
private fun MoviesNav(current: Tab, onSelect: (Tab) -> Unit) {
    val haptics = rememberHaptics()
    val name = t("movies.navigation")
    Box(
        Modifier.fillMaxWidth().background(Sb.colors.background).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().height(68.dp).background(Sb.colors.raised, CircleShape).padding(6.dp)
                .semantics { contentDescription = name },
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (tab in Tab.entries) {
                val active = tab == current
                val ink by animateColorAsState(if (active) Sb.colors.accent else Sb.colors.muted, label = "tabInk")
                val fill by animateColorAsState(if (active) Sb.colors.background else Sb.colors.raised, label = "tabFill")
                Column(
                    Modifier.weight(1f).height(56.dp).tap(role = androidx.compose.ui.semantics.Role.Tab, shape = CircleShape) {
                        if (!active) haptics.tick()
                        onSelect(tab)
                    }.background(fill, CircleShape).semantics { selected = active },
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(tab.icon, null, Modifier.size(20.dp), tint = ink)
                    Text(t("movies.nav.${tab.key}"), style = Sb.type.tiny, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
