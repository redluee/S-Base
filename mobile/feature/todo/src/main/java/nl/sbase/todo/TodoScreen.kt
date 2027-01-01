package nl.sbase.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Settings
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap

/** The day, which also turns while the screen stays open. */
@Composable
internal fun rememberToday(): LocalDate = produceState(Dates.today()) {
    while (true) {
        delay(60_000)
        value = Dates.today()
    }
}.value

/** The task list. [openTask] opens that task, [add] the sheet for a new one with [text] in it. */
@Composable
fun TodoScreen(openTask: Long? = null, add: Boolean = false, text: String = "") {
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
    val morph = remember { Animatable(0f) }

    LaunchedEffect(openId) { if (openId == null) morph.snapTo(0f) }

    val data = state.data
    val filter = remember(data, filterText) {
        TodoFilter.decoded(filterText).let { if (data == null) it else it.valid(data, core.store::currentId) }
    }
    val lines = remember(data, filter, today) { data?.let { taskLines(it, filter, today) }.orEmpty() }
    val lineKeys = remember(lines) { keys.of(lines.map { it.task.id }) }
    val real = openId?.let { id -> remember(id) { core.store.realId(id) }.collectAsState(core.store.currentId(id)).value }

    val events = remember(actions) {
        TaskListEvents(
            onAdd = { adding = true },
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
                val blur = 14.dp.toPx() * morph.value.coerceIn(0f, 1f)
                renderEffect = if (blur > 0.5f) BlurEffect(blur, blur) else null
            }.then(if (openId != null) Modifier.clearAndSetSemantics { } else Modifier),
            large = true,
            actions = {
                Counter(data?.completedCount ?: 0) {
                    val inside = filter as? TodoFilter.In
                    navigate(
                        "/todo/history" + listOfNotNull(inside?.categoryId?.let { "category=$it" }, inside?.projectId?.let { "project=$it" })
                            .joinToString("&").let { if (it.isEmpty()) "" else "?$it" },
                    )
                }
                SbIconButton(Lucide.Settings, t("todo.header.manage"), { navigate("/todo/categories") }, tint = Sb.colors.muted)
            },
            fab = { SbFab(Lucide.Plus, t("todo.add"), { adding = true }) },
        ) { bottom ->
            Loaded(state, { live.refresh(TodoDocs.snapshot) }) { snapshot ->
                Column {
                    Filters(snapshot, filter) { filterText = it.encoded() }
                    PullRefresh(state.refreshing, { live.refresh(TodoDocs.snapshot) }) {
                        TaskList(snapshot, lines, lineKeys, real, completingId, events, bottom, list)
                    }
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
                delay(if (morph.value > 0f) 0 else 3_000)
                openId = null
            } else TaskCard(
                task, data, morph, { places[task.id]?.translate(-origin[0]) },
                onClosed = { after ->
                    openId = null
                    if (after == AfterClose.Delete) actions.delete(task)
                    if (after == AfterClose.Complete) {
                        if (list.layoutInfo.visibleItemsInfo.any { it.key == lineKeys[task.id] }) completingId = task.id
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
        },
        givenText, filter,
    )
}

@Composable
private fun Counter(value: Int, onClick: () -> Unit) {
    val accent = Sb.colors.accent
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.tap(shape = CircleShape, onTap = onClick).background(accent.copy(alpha = 0.12f), CircleShape)
                .heightIn(min = 38.dp).padding(horizontal = 12.dp)
                .clearAndSetSemantics { contentDescription = t("todo.header.history") + ": " + t("todo.header.counter", "count" to value) },
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Check, null, Modifier.size(15.dp), tint = accent)
            RollingNumber(value.toString(), style = Sb.type.label.copy(fontFeatureSettings = "tnum"))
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
                icon = Lucide.Flag, label = t("todo.filter.flagged"),
            )
        },
    )
}
