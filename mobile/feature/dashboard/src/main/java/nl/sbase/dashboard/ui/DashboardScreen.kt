package nl.sbase.dashboard.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import nl.sbase.dashboard.CoverPhoto
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.SystemIcons
import nl.sbase.core.ui.SignalPalette
import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import kotlinx.coroutines.delay
import nl.sbase.core.app.AppModule
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.long
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LocalModuleOpening
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Origin
import nl.sbase.core.ui.OriginAnchor
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.momentText
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.dashboard.CoverStore
import nl.sbase.dashboard.DashboardDocs
import nl.sbase.dashboard.DashboardLayout
import nl.sbase.dashboard.Glances
import nl.sbase.dashboard.PulseGlance
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.Visibility
import nl.sbase.dashboard.arrangeTiles
import nl.sbase.dashboard.capital
import nl.sbase.dashboard.greetingKey
import nl.sbase.dashboard.line
import nl.sbase.dashboard.move
import nl.sbase.dashboard.neighbour
import nl.sbase.dashboard.reopen
import nl.sbase.dashboard.reset
import nl.sbase.dashboard.resize
import nl.sbase.dashboard.show
import nl.sbase.dashboard.signalsFrom
import nl.sbase.dashboard.todoGlance
import nl.sbase.dashboard.todoLines
import nl.sbase.dashboard.visibilityOf
import nl.sbase.todo.TodoDocs
import nl.sbase.todo.TodoQuickAdd
import nl.sbase.workout.ui.RunningCard
import nl.sbase.workout.ui.SportSheet

private sealed interface Sheet {
    data object Search : Sheet
    data class AddTask(val from: Origin) : Sheet
    data object Sports : Sheet
}

@Composable
fun DashboardScreen() {
    val core = LocalCore.current
    val context = LocalContext.current
    val navigate by rememberUpdatedState(LocalNavigate.current)
    val credentials by core.session.credentials.collectAsStateWithLifecycle()
    val account = credentials.account ?: return
    val modules = remember(account.modules) { Modules.openTo(account) }
    val glancesState by rememberDoc(DashboardDocs.glances)
    val layoutState by rememberDoc(DashboardDocs.layout)
    val submit = rememberActions()
    val opening = LocalModuleOpening.current
    val haptics = rememberHaptics()
    val notices = LocalNotices.current
    val now by rememberNow()
    val today = now.atZone(Dates.zone).toLocalDate()
    /** Goes up on every return to the page and every refresh, as the web asks for everything again then. */
    var round by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        round++
        onPauseOrDispose { }
    }
    var sheet by remember { mutableStateOf<Sheet?>(null) }

    /** The arrangement while it is being changed. */
    var draft by remember { mutableStateOf<DashboardLayout?>(null) }
    val editing = draft != null
    val saved = layoutState.data ?: DashboardLayout()
    val layout = draft ?: saved
    val tiles = remember(modules, layout) { arrangeTiles(modules.map { it.id }, layout) }
    val byId = remember(modules) { modules.associateBy { it.id } }
    var moved by remember { mutableStateOf<String?>(null) }

    val todo = if ("todo" in byId) rememberTodo(glancesState.data, today, round) else null
    val pulse by rememberLivePulse(tiles.any { it.id == "pulse" && it.size == TileSize.Large })
    val glances = remember(glancesState, todo, pulse, today) {
        val asked = glancesState.fetchedAt?.let { Instant.ofEpochMilli(it).atZone(Dates.zone).toLocalDate() } ?: today
        glancesState.data.orEmpty().let { it.copy(todo = todo?.glance, minor = it.minor?.on(today, asked), pulse = pulse ?: it.pulse) }
    }

    fun save(next: DashboardLayout) {
        if (draft != null) draft = next
        submit.submit(DashboardDocs.saveLayout(next))
    }
    fun step(id: String, by: Int) {
        val target = neighbour(tiles, id, by) ?: return
        save(layout.move(tiles, id, target))
        moved = t("dashboard.layout.moved", "module" to byId[id]?.title.orEmpty(), "position" to tiles.indexOfFirst { it.id == target } + 1, "total" to tiles.size)
    }
    fun open(module: AppModule, from: Rect? = null) {
        if (module.external) return core.files.browse(context, module.href)
        from?.let { opening.begin(module, it) }
        navigate(module.href)
    }

    val current by rememberUpdatedState(layout)
    val saveNow by rememberUpdatedState(::save)
    val stepNow by rememberUpdatedState(::step)
    val openNow by rememberUpdatedState<(AppModule, Rect?) -> Unit>(::open)
    val accent by rememberUpdatedState(Sb.colors.accent)
    val actions = remember(core) {
        object : TileActions {
            override fun open(module: AppModule, from: Rect) = openNow(module, from)
            override fun openTask(id: Long) = navigate("/todo?task=${core.store.currentId(id)}")
            override fun addTask(from: OriginAnchor) { sheet = Sheet.AddTask(from.take(14.dp, accent)) }
            override fun sports() { sheet = Sheet.Sports }
            override fun show(id: String, visibility: Visibility) = saveNow(current.show(id, visibility))
            override fun resize(id: String, size: TileSize) {
                haptics.tick()
                saveNow(current.resize(id, size))
            }
            override fun reopen(id: String) {
                haptics.tick()
                saveNow(current.reopen(id))
            }
            override fun step(id: String, by: Int) = stepNow(id, by)
        }
    }

    BackHandler(editing) { draft = null }
    DisposableEffect(editing) {
        notices.room = if (editing) 72.dp else 0.dp
        if (!editing) moved = null
        onDispose { notices.room = 0.dp }
    }
    val loading = layoutState.isLoading || glancesState.isLoading
    val arrival = rememberArrival()
    val tilesArrival = rememberArrival(!loading)

    val scroll = rememberScrollState()
    val covers = remember(core, core.session.owner) { CoverStore(core) }
    val signals = remember(glances) { signalsFrom(glances) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Sb.colors.background), Alignment.TopCenter) {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val direction = LocalLayoutDirection.current
        val room = maxWidth - insets.calculateStartPadding(direction) - insets.calculateEndPadding(direction)
        val columns = if (room >= 700.dp) 4 else 2
        val edge = if (columns == 4) 24.dp else 16.dp
        val width = minOf(room - edge * 2, 1240.dp)
        val low = maxHeight < 500.dp
        val plan = rememberGridPlan(tiles, columns, width)
        val top = insets.calculateTopPadding()
        val refresh = {
            round++
            submit.refresh(DashboardDocs.glances, DashboardDocs.layout, *(if (todo != null) arrayOf(TodoDocs.snapshot) else emptyArray()))
        }
        val coverHeight = (if (low) 280.dp else 432.dp) + top
        val onPhoto = covers.cover.photo != CoverPhoto.None
        // In the light theme what lies on the photo stays dark, and so do the clock and icons of Android as long as they are on it.
        if (Sb.colors.isLight && onPhoto) {
            val until = with(LocalDensity.current) { (coverHeight - COVER_FADE - top).roundToPx() }
            val above by remember(scroll, until) { derivedStateOf { scroll.value < until } }
            if (above) SystemIcons(onLight = false, bottomOnLight = Look.isLight)
        }
        PullRefresh(glancesState.refreshing, refresh) {
            Box(Modifier.fillMaxSize().verticalScroll(scroll), Alignment.TopCenter) {
                CoverView(covers, Modifier.fillMaxWidth().height(coverHeight))
                Column(Modifier.padding(top = top).width(width)) {
                    // One theme for both cases: choosing a photo must not close the menu it is chosen in.
                    SbTheme(if (onPhoto) SignalDark else SignalPalette) {
                        Box(Modifier.arrives(arrival, Entrance.Heading, 0)) {
                            TopRow(account, modules.isNotEmpty(), editing, covers, { sheet = Sheet.Search }, { draft = if (editing) null else saved })
                        }
                        Greeting(arrival, t(greetingKey(now), "name" to capital(account.username)), dateLine(today, glancesState.fetchedAt), width, if (low) 0.dp else 160.dp, 24.dp) {
                            if (signals.isNotEmpty()) Signals(signals, Modifier.arrives(arrival, Entrance.Heading, 80), edge) { id, from -> byId[id]?.let { open(it, from) } }
                        }
                    }
                    glances.workout?.active?.let { RunningCard(it, Modifier.padding(bottom = 12.dp)) }
                    if (modules.isEmpty()) EmptyState(t("dashboard.noModules"))
                    TileGrid(
                        tiles, plan, editing, scroll, { if (draft == null) draft = saved },
                        { id, target -> draft = current.move(arrangeTiles(modules.map { it.id }, current), id, target) },
                        { draft?.let { if (it != saved) submit.submit(DashboardDocs.saveLayout(it)) } },
                        Modifier.fillMaxWidth(),
                    ) { placed, dragged ->
                        val module = byId.getValue(placed.id)
                        val rows = placed.rows(columns)
                        val size = if (rows > 1 && placed.columns(columns) > 1) TileSize.Large else placed.size
                        val look = remember(size, rows, layout, editing, columns) { TileLook(size, rows, layout.visibilityOf(placed.id), editing, columns == 4) }
                        if (loading) return@TileGrid Box(Modifier.clip(TileShape)) { Skeleton(Modifier.fillMaxSize(), 0.dp) }
                        val entrance = remember { TileEntrance(tilesArrival, tileDelay(tiles.indexOf(placed))) }
                        Box(Modifier.arrives(tilesArrival, Entrance.Tile, entrance.delay)) {
                            CompositionLocalProvider(LocalTileEntrance provides entrance) {
                                Tile(module, placed, look, glances.of(placed.id), todo.takeIf { placed.id == "todo" }, dragged, actions)
                            }
                        }
                    }
                    Spacer(Modifier.navigationBarsPadding().height(if (editing) 112.dp else 48.dp))
                }
            }
        }
        if (editing) EditBar(room >= 640.dp, moved, { save(layout.reset()) }, { draft = null })
    }

    val close = { sheet = null }
    when (val shown = sheet) {
        Sheet.Search -> CommandMenu(modules, close) { command -> if (command.module?.external == true) open(command.module) else navigate(command.href) }
        is Sheet.AddTask -> SbSheet(close, origin = shown.from) { TodoQuickAdd() }
        Sheet.Sports -> SportSheet(close)
        null -> {}
    }
}

private fun Glances?.orEmpty() = this ?: Glances()

/** The date, and without a connection also how old the figures are. */
@Composable
private fun dateLine(today: java.time.LocalDate, fetchedAt: Long?): String {
    val date = capital(Dates.long(today))
    if (rememberOnline() || fetchedAt == null || fetchedAt <= 0) return date
    return date + " · " + t("dashboard.app.lastKnown", "time" to momentText(Instant.ofEpochMilli(fetchedAt)))
}

/** The task list that is on the phone when there is one, because it is complete; else what the server told about it. */
@Composable
private fun rememberTodo(glances: Glances?, today: java.time.LocalDate, round: Int): TodoTileState? {
    val snapshot by rememberDoc(TodoDocs.snapshot)
    return remember(snapshot.data, glances?.todo, today, round) {
        snapshot.data?.let { data -> todoLines(data, today).let { TodoTileState(todoGlance(data, it, today), it, round) } }
            ?: glances?.todo?.let { glance -> TodoTileState(glance, glance.tasks.map { it.line() }, round) }
    }
}

/** The time, on the minute and at once when the app comes back. */
@Composable
private fun rememberNow(): State<Instant> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(Instant.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = Instant.now()
                delay(60_000 - System.currentTimeMillis() % 60_000)
            }
        }
    }
}

/** The meters of a large Pulse tile follow the server, as long as they are on the screen. */
@Composable
private fun rememberLivePulse(active: Boolean): State<PulseGlance?> {
    val api = LocalCore.current.api
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val online = rememberOnline()
    return produceState<PulseGlance?>(null, active, online) {
        if (active && online) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(PULSE_MS)
                try {
                    value = api.get<PulseGlance>("/pulse/glance")
                } catch (_: ApiException) {
                    // The next round tries again.
                }
            }
        }
    }
}

private const val PULSE_MS = 3_000L
