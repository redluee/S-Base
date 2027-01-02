package nl.sbase.todo

import nl.sbase.core.ui.Look
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import nl.sbase.core.ui.icons.Flag
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Settings
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Origin
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOriginAnchor

/** The day, which also turns while the screen stays open. */
@Composable
internal fun rememberToday(): LocalDate = produceState(Dates.today()) {
    while (true) {
        delay(60_000)
        value = Dates.today()
    }
}.value

/** The task list. [openTask] opens that task, [add] the sheet for a new one with [text] in it, [manage] that of the categories. */
@Composable
fun TodoScreen(openTask: Long? = null, add: Boolean = false, text: String = "", manage: Managing? = null) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val state by rememberDoc(TodoDocs.snapshot)
    val live = rememberActions()
    val actions = rememberTodoActions()
    val today = rememberToday()
    var filterText by rememberSaveable { mutableStateOf("") }
    // Another shortcut or link to this screen starts again with what it asks for.
    var adding by rememberSaveable(add, text) { mutableStateOf(add) }
    var givenText by rememberSaveable(add, text) { mutableStateOf(text) }
    var openId by rememberSaveable(openTask) { mutableStateOf(openTask) }
    var completingId by remember { mutableStateOf<Long?>(null) }
    val places = remember { HashMap<Long, Rect>() }
    val bursts = remember { mutableStateListOf<Burst>() }
    val origin = remember { arrayOf(Offset.Zero) }
    val keys = remember(core) { StableKeys(core.store) }
    val list = rememberLazyListState()
    val work = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    val motion = remember(openId) { CardMotion(work, calm) }
    val plus = rememberOriginAnchor()
    var addFrom by remember { mutableStateOf<Origin?>(null) }
    var managing by rememberSaveable(manage, stateSaver = Managing.Saver) { mutableStateOf(manage) }
    DisposableEffect(Unit) {
        listBehind = true
        onDispose { listBehind = false }
    }

    val data = state.data
    val filter = remember(data, filterText) {
        TodoFilter.decoded(filterText).let { if (data == null) it else it.valid(data, core.store::currentId) }
    }
    val light = Look.isLight
    val lines = remember(data, filter, today, light) { data?.let { taskLines(it, filter, today) }.orEmpty() }
    val lineKeys = remember(lines) { keys.of(lines.map { it.task.id }) }
    val real = openId?.let { id -> remember(id) { core.store.realId(id) }.collectAsState(core.store.currentId(id)).value }

    val events = remember(actions) {
        TaskListEvents(
            onAdd = {
                addFrom = it
                adding = true
            },
            onOpen = { openId = it },
            onComplete = {
                if (completingId == it.task.id) completingId = null
                actions.complete(it.task, it.category)
            },
            onDelete = { actions.delete(it.task) },
            onMove = { task, move -> actions.submit(TodoChanges.move(task, move)) },
            onBurst = { at, color ->
                bursts += Burst((bursts.lastOrNull()?.id ?: 0) + 1, at.topLeft - origin[0], at.width, at.height, color)
            },
            onPlace = { id, rect -> places[id] = rect },
        )
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin[0] = it.positionInRoot() }) {
        SbScreen(
            t("todo.title"),
            Modifier.graphicsLayer {
                val blur = 20.dp.toPx() * motion.veil
                renderEffect = if (blur > 0.5f) BlurEffect(blur, blur) else null
            }.then(if (openId != null) Modifier.clearAndSetSemantics { } else Modifier),
            actions = {
                Counter(data?.completedCount ?: 0) {
                    val inside = filter as? TodoFilter.In
                    navigate(
                        "/todo/history" + listOfNotNull(inside?.categoryId?.let { "category=$it" }, inside?.projectId?.let { "project=$it" })
                            .joinToString("&").let { if (it.isEmpty()) "" else "?$it" },
                    )
                }
                SbIconButton(Lucide.Settings, t("todo.header.manage"), { managing = Managing.List }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            },
            fab = {
                val accent = Sb.colors.accent
                GlowFab(t("todo.add"), adding, plus) {
                    addFrom = plus.take(28.dp, accent)
                    adding = true
                }
            },
        ) { bottom ->
            Loaded(
                state, { live.refresh(TodoDocs.snapshot) },
                skeleton = { Text(t("todo.loading"), Modifier.fillMaxWidth().padding(top = 48.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center) },
            ) { snapshot ->
                PullRefresh(state.refreshing, { live.refresh(TodoDocs.snapshot) }) {
                    TaskList(snapshot, lines, lineKeys, filter.encoded(), completingId, events, bottom, list) { Filters(snapshot, filter) { filterText = it.encoded() } }
                }
            }
        }

        for (burst in bursts) key(burst.id) {
            val density = LocalDensity.current
            with(density) {
                DustBurst(
                    1, burst.color,
                    Modifier.offset { IntOffset(burst.at.x.roundToInt(), burst.at.y.roundToInt()) }.size(burst.width.toDp(), burst.height.toDp()),
                )
            }
            LaunchedEffect(Unit) {
                delay(800)
                bursts.removeAll { it.id == burst.id }
            }
        }

        if (openId != null && data != null) key(openId) {
            val task = data.tasks.firstOrNull { it.id == real }
            if (task == null) LaunchedEffect(Unit) {
                // Gone, or not on the phone yet when a link opened it.
                delay(if (motion.veil > 0f) 0 else 3_000)
                openId = null
            } else TaskCard(
                task, data, motion, { places[task.id]?.translate(-origin[0])?.takeIf { lineKeys[task.id]?.let(list::shows) == true } },
                onClosed = { after ->
                    openId = null
                    if (after == AfterClose.Delete) actions.delete(task)
                    if (after == AfterClose.Complete) {
                        if (lineKeys[task.id]?.let(list::shows) == true) completingId = task.id
                        else actions.complete(task, data.categories.firstOrNull { it.id == task.categoryId })
                    }
                },
            )
        }
    }
    if (adding) TodoQuickAddSheet(
        {
            adding = false
            givenText = ""
            addFrom = null
        },
        givenText, filter, addFrom,
    )
    managing?.let { ManageSheet(it, { view -> managing = view }, { managing = null }) }
}

private fun LazyListState.shows(key: Long) = layoutInfo.visibleItemsInfo.any { (it.key as? String)?.substringAfter('|') == key.toString() }

/** The word fits beside the title from this width on. */
private const val WIDE = 480

@Composable
private fun Counter(value: Int, onClick: () -> Unit) {
    val accent = Sb.colors.accent
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.clickable(source, null, role = Role.Button, onClick = onClick).heightIn(min = 44.dp)
            .clearAndSetSemantics {
                contentDescription = t("todo.header.history") + ": " + t("todo.header.counter", "count" to value)
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.pressable(source, 0.96f).background(accent.copy(alpha = 0.1f), CircleShape).ring(CircleShape, 0.25f, accent)
                .heightIn(min = 36.dp).padding(start = 10.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(BoldCheck, null, Modifier.size(14.dp), tint = accent)
            RollingNumber(value.toString(), style = Sb.type.text.copy(fontFeatureSettings = "tnum"))
            if (LocalConfiguration.current.screenWidthDp >= WIDE) Text(t("todo.header.done"), style = Sb.type.text, color = Sb.colors.muted)
            Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = accent)
        }
    }
}

@Composable
private fun Filters(data: TodoSnapshot, filter: TodoFilter, onFilter: (TodoFilter) -> Unit) {
    val byCategory = remember(data.tasks) { data.tasks.groupingBy { it.categoryId }.eachCount() }
    val byProject = remember(data.tasks) { data.tasks.groupingBy { it.projectId }.eachCount() }
    val shown = remember(data.categories, byCategory) {
        data.categories.filter { !it.isSystem } + data.categories.filter { it.isSystem && it.id in byCategory }
    }
    val inside = filter as? TodoFilter.In
    CategoryStrip(
        shown, data.projects, Selection(inside?.categoryId, inside?.projectId),
        { chosen -> onFilter(chosen.categoryId?.let { TodoFilter.In(it, chosen.projectId) } ?: TodoFilter.All) },
        categoryCount = { byCategory[it] ?: 0 }, projectCount = { byProject[it] ?: 0 },
        leading = {
            val flagged = filter == TodoFilter.Flagged
            TodoChip(
                null, flagged, { onFilter(if (flagged) TodoFilter.All else TodoFilter.Flagged) },
                icon = if (flagged) FilledFlag else Lucide.Flag, label = t("todo.filter.flagged"),
            )
        },
    )
}
