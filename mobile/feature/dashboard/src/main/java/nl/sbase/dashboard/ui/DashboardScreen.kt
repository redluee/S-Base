package nl.sbase.dashboard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import kotlinx.coroutines.delay
import nl.sbase.core.app.AppModule
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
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
import nl.sbase.todo.TodoQuickAddSheet
import nl.sbase.workout.ui.RunningCard
import nl.sbase.workout.ui.SportSheet

private enum class Sheet { Search, AddTask, Sports, Cover }

/** The tiles come in one after another only when the app starts, not on every way back to this page. */
private object Entrance {
    var played = false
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
    val haptics = rememberHaptics()
    val notices = LocalNotices.current
    val now by rememberNow()
    val today = now.atZone(Dates.zone).toLocalDate()
    var sheet by remember { mutableStateOf<Sheet?>(null) }

    /** The arrangement while it is being changed. */
    var draft by remember { mutableStateOf<DashboardLayout?>(null) }
    val editing = draft != null
    val saved = layoutState.data ?: DashboardLayout()
    val layout = draft ?: saved
    val tiles = remember(modules, layout) { arrangeTiles(modules.map { it.id }, layout) }
    val byId = remember(modules) { modules.associateBy { it.id } }
    var moved by remember { mutableStateOf<String?>(null) }

    val todo = if ("todo" in byId) rememberTodo(glancesState.data, today) else null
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
    fun open(module: AppModule) = if (module.external) core.files.browse(context, module.href) else navigate(module.href)

    val current by rememberUpdatedState(layout)
    val saveNow by rememberUpdatedState(::save)
    val stepNow by rememberUpdatedState(::step)
    val actions = remember(core) {
        object : TileActions {
            override fun open(module: AppModule) = if (module.external) core.files.browse(context, module.href) else navigate(module.href)
            override fun openTask(id: Long) = navigate("/todo?task=${core.store.currentId(id)}")
            override fun addTask() { sheet = Sheet.AddTask }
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
        notices.room = if (editing) 130.dp else 76.dp
        if (!editing) moved = null
        onDispose { notices.room = 0.dp }
    }
    val entrance = remember { Animatable(if (Entrance.played) 1f else 0f) }
    val loading = layoutState.isLoading || glancesState.isLoading
    LaunchedEffect(loading) {
        if (loading) return@LaunchedEffect
        Entrance.played = true
        entrance.animateTo(1f, tween(620, easing = LinearEasing))
    }

    val scroll = rememberScrollState()
    val covers = remember(core, core.session.owner) { CoverStore(core) }
    val signals = remember(glances) { signalsFrom(glances) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), Alignment.TopCenter) {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val direction = LocalLayoutDirection.current
        val room = maxWidth - insets.calculateStartPadding(direction) - insets.calculateEndPadding(direction)
        val columns = if (room >= 700.dp) 4 else 2
        val edge = if (columns == 4) 24.dp else 16.dp
        val width = minOf(room - edge * 2, 1240.dp)
        val low = maxHeight < 500.dp
        val plan = rememberGridPlan(tiles, columns, width)
        CoverView(
            covers,
            Modifier.fillMaxWidth().height(if (low) 250.dp else 350.dp).graphicsLayer {
                translationY = -scroll.value * 0.55f
                alpha = (1f - scroll.value / size.height).coerceIn(0f, 1f)
            },
        )
        PullRefresh(glancesState.refreshing, { submit.refresh(DashboardDocs.glances, DashboardDocs.layout, *(if (todo != null) arrayOf(TodoDocs.snapshot) else emptyArray())) }) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                val page = Modifier.width(width)
                Box(page) { TopRow({ draft = saved }, { sheet = Sheet.Cover }, { navigate("/settings") }) }
                Box(page.padding(top = if (low) 8.dp else 52.dp)) {
                    Greeting(t(greetingKey(now), "name" to capital(account.username)), dateLine(today, glancesState.fetchedAt))
                }
                if (signals.isNotEmpty()) Box(Modifier.width(width + edge * 2).padding(top = 10.dp)) { Signals(signals, edge) { id -> byId[id]?.let(::open) } }
                Column(page.padding(top = if (signals.isEmpty()) 24.dp else 12.dp)) {
                    glances.workout?.active?.let { RunningCard(it, Modifier.padding(bottom = GAP)) }
                    if (modules.isEmpty()) EmptyState(t("dashboard.noModules"))
                    TileGrid(
                        tiles, plan, editing, scroll, { if (draft == null) draft = saved },
                        { id, target -> draft = current.move(arrangeTiles(modules.map { it.id }, current), id, target) },
                        { draft?.let { if (it != saved) submit.submit(DashboardDocs.saveLayout(it)) } },
                        Modifier.fillMaxWidth(),
                    ) { placed, _ ->
                        val module = byId.getValue(placed.id)
                        val order = tiles.indexOf(placed)
                        Box(
                            Modifier.graphicsLayer {
                                val shown = ((entrance.value * 620f - order * 38f) / 240f).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }
                                alpha = shown
                                translationY = (1f - shown) * 22.dp.toPx()
                            },
                        ) {
                            val rows = placed.rows(columns)
                            val size = if (rows > 1 && placed.columns(columns) > 1) TileSize.Large else placed.size
                            val look = remember(size, rows, layout, editing) { TileLook(size, rows, layout.visibilityOf(placed.id), editing) }
                            if (loading) Skeleton(Modifier.fillMaxSize(), 24.dp)
                            else Tile(module, placed, look, glances.of(placed.id), todo.takeIf { placed.id == "todo" }, actions)
                        }
                    }
                }
                Box(Modifier.navigationBarsPadding().height(if (editing) 170.dp else 104.dp))
            }
        }
        BottomBar(
            editing, low, moved ?: t("dashboard.app.hint"), { sheet = Sheet.Search }, { save(layout.reset()) }, { draft = null },
        )
    }

    val close = { sheet = null }
    when (sheet) {
        Sheet.Search -> SearchSheet(modules, close) { command -> if (command.module?.external == true) open(command.module) else navigate(command.href) }
        Sheet.AddTask -> TodoQuickAddSheet(close)
        Sheet.Sports -> SportSheet(close)
        Sheet.Cover -> CoverSheet(covers, close)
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
private fun rememberTodo(glances: Glances?, today: java.time.LocalDate): TodoTileState? {
    val snapshot by rememberDoc(TodoDocs.snapshot)
    return remember(snapshot.data, glances?.todo, today) {
        snapshot.data?.let { data -> todoLines(data, today).let { TodoTileState(todoGlance(data, it, today), it) } }
            ?: glances?.todo?.let { glance -> TodoTileState(glance, glance.tasks.map { it.line() }) }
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
