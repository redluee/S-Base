package nl.sbase.movies

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Search
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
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

/** A sheet that a tab can ask for. */
enum class Ask { Search, Log, Round }

/** What a tab can ask of the page around it. */
@Stable
internal class Go(val to: (Tab) -> Unit, val ask: (Ask) -> Unit, val log: (Film, Mark) -> Unit)

@Composable
fun MoviesHome(start: String?, ask: Ask? = null) = MovTheme {
    val model = libraryModel()
    val library by model.library.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(Tab.of(start)) }
    var asked by rememberSaveable { mutableStateOf(start) }
    var open by rememberSaveable { mutableStateOf(ask) }
    var logging by remember { mutableStateOf<Pair<Film, Mark>?>(null) }
    LaunchedEffect(start) {
        if (start != asked) {
            asked = start
            tab = Tab.of(start)
        }
    }
    BackHandler(tab != Tab.ForYou) { tab = Tab.ForYou }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { model.commit() }
    NoticeRoom(NAV_ROOM)
    val go = remember { Go({ tab = it }, { open = it }, { film, mark -> logging = film to mark }) }
    val isNarrow = LocalConfiguration.current.screenWidthDp < 400 || isLargeText
    SbScreen(
        if (tab == Tab.ForYou && !isNarrow) t("movies.voorJou.eyebrow", "date" to Rules.todayLabel()) else t("movies.nav.${tab.key}"),
        actions = {
            Row(Modifier.padding(end = 12.dp), Arrangement.spacedBy(8.dp)) {
                RoundButton(t("movies.searchLabel"), { open = Ask.Search }, fill = Sb.colors.surface) { Icon(Glyphs.search, null, Modifier.size(20.dp), tint = Sb.colors.text) }
                RoundButton(t("movies.logMovieLabel"), { open = Ask.Log }, fill = Sb.colors.surface) { Icon(Glyphs.plus, null, Modifier.size(22.dp), tint = Sb.colors.text) }
            }
        },
    ) { padding ->
        Tabs(tab) {
            val inner = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = padding.calculateBottomPadding() + NAV_ROOM)
            when (it) {
                Tab.ForYou -> ForYou(library, inner, go)
                Tab.Watchlist -> WatchlistTab(library, model, inner, go)
                Tab.Seen -> SeenTab(library, inner, go)
                Tab.Favourites -> FavouritesTab(library, inner, go)
            }
        }
        NavPill(tab, { tab = it }, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 20.dp))
    }
    when (open) {
        Ask.Search, Ask.Log -> FindSheet(library, open == Ask.Log) { open = null }
        Ask.Round -> OnboardingSheet { open = null }
        null -> Unit
    }
    logging?.let { (film, mark) -> LogSheet(film, mark, { logging = null }) }
}

/** The screen of a tab slides in from the side where its button is; the one before it is gone at once. */
@Composable
private fun Tabs(tab: Tab, content: @Composable (Tab) -> Unit) {
    val holder = rememberSaveableStateHolder()
    val before = remember { mutableStateOf(tab) }
    val side = remember(tab) { (if (tab.ordinal >= before.value.ordinal) 1 else -1).also { before.value = tab } }
    key(tab) {
        Box(Modifier.fillMaxSize().arrive(Entrance.Screen.copy(x = Entrance.Screen.x * side))) { holder.SaveableStateProvider(tab) { content(tab) } }
    }
}

private val NAV_ROOM = 84.dp

/** Keeps messages above the bar at the bottom of this screen. */
@Composable
fun NoticeRoom(height: Dp) {
    val notices = LocalNotices.current
    DisposableEffect(height) {
        notices.room = height
        onDispose { if (notices.room == height) notices.room = 0.dp }
    }
}

/** `BottomNav`: a pill that floats over the page. */
@Composable
private fun NavPill(current: Tab, onSelect: (Tab) -> Unit, modifier: Modifier) {
    val haptics = rememberHaptics()
    val name = t("movies.navigation")
    // Four labels next to each other have no room to grow with the text size of the phone.
    val size = with(LocalDensity.current) { minOf(11.sp.toDp(), 12.5.dp).toSp() }
    Row(
        modifier.widthIn(max = 480.dp).fillMaxWidth().height(64.dp)
            .dropShadow(CircleShape, Shadow(radius = 40.dp, color = Color.Black.copy(alpha = if (Sb.colors.isLight) 0.16f else 0.5f), offset = DpOffset(0.dp, 16.dp)))
            .background(Sb.colors.raised, CircleShape).border(1.dp, FinColors.divider, CircleShape).padding(6.dp).semantics { contentDescription = name },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (tab in Tab.entries) {
            val isOn = tab == current
            val ink by animateColorAsState(if (isOn) Sb.colors.accent else Sb.colors.muted, tween(300, easing = Motion.Ease), label = "tabInk")
            val fill by animateColorAsState(if (isOn) Sb.colors.background else Sb.colors.background.copy(alpha = 0f), tween(200, easing = Motion.Ease), label = "tabFill")
            Column(
                Modifier.weight(1f).fillMaxHeight().tap(role = Role.Tab, shape = CircleShape) {
                    if (!isOn) haptics.tick()
                    onSelect(tab)
                }.background(fill, CircleShape).padding(horizontal = 4.dp).semantics { selected = isOn },
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, null, Modifier.size(20.dp), tint = ink)
                Text(
                    t("movies.nav.${tab.key}"), style = Sb.type.tiny.copy(fontSize = size, lineHeight = 1.em, fontWeight = FontWeight.SemiBold), color = ink,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
