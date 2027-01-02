package nl.sbase.todo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.X
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.long
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** What is loaded beyond the first page that is kept on the phone, or the answers to a search. */
@Stable
private class OlderTasks(private val core: Core, private val scope: Selection, private val search: String) {
    var items by mutableStateOf<List<TodoTask>>(emptyList())
        private set
    var started by mutableStateOf(false)
        private set
    var cursor by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<ApiException?>(null)
        private set

    /** Loads the next page. Without a search it goes on after [first], the page that is already there. */
    suspend fun load(first: TodoHistoryPage?) {
        if (loading) return
        val from = if (started) cursor else first?.nextCursor
        if (from == null && (started || search.isEmpty())) return
        loading = true
        error = null
        try {
            val page = core.api.get<TodoHistoryPage>(historyPath(scope, search, from))
            // The first page moves on when tasks are completed; keeping its rows here leaves no gap.
            val known = if (!started && search.isEmpty()) first?.items.orEmpty() else items
            items = (known + page.items).distinctBy { it.id }
            cursor = page.nextCursor
            started = true
        } catch (failure: ApiException) {
            error = failure
        } finally {
            loading = false
        }
    }

    fun hasMore(first: TodoHistoryPage?) = if (started) cursor != null else search.isEmpty() && first?.nextCursor != null
    fun remove(id: Long) {
        items = items.filter { it.id != id }
    }
}

/** Everything that was ever completed: a year in one line, search, filters and putting tasks back. */
@Composable
fun HistoryScreen(start: Selection = Selection()) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val live = rememberActions()
    val actions = rememberTodoActions()
    val work = rememberCoroutineScope()
    val today = rememberToday()
    var scopeText by rememberSaveable { mutableStateOf(start.categoryId?.let { TodoFilter.In(it, start.projectId).encoded() }.orEmpty()) }
    val scope = remember(scopeText) { (TodoFilter.decoded(scopeText) as? TodoFilter.In)?.let { Selection(it.categoryId, it.projectId) } ?: Selection() }
    var typed by rememberSaveable { mutableStateOf("") }
    var search by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(typed) {
        if (typed.trim() == search) return@LaunchedEffect
        delay(if (typed.isBlank()) 0 else 250)
        search = typed.trim()
    }

    val snapshot by rememberDoc(TodoDocs.snapshot)
    val state by rememberDoc(remember(scope) { TodoDocs.history(scope) })
    val pulse by rememberDoc(remember(scope) { TodoDocs.pulse(scope) })
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val older = remember(scope, search) { OlderTasks(core, scope, search) }
    val first = state.data
    LaunchedEffect(older, online) { if (search.isNotEmpty() && !older.started) older.load(null) }

    val items = remember(first, older.items, older.started, search) {
        val here = first?.items.orEmpty()
        val all = if (search.isEmpty()) here + older.items
        else if (older.started) older.items
        else here.filter { it.title.contains(search, ignoreCase = true) || it.notes.contains(search, ignoreCase = true) }
        all.distinctBy { it.id }.sortedByDescending { Dates.moment(it.completedAt) }
    }
    val days = remember(items, today) { historyDays(items, today) }
    val list = rememberLazyListState()
    LoadWhileScrolling(list, older, first, online)
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }

    fun restore(task: TodoTask) {
        haptics.confirm()
        older.remove(task.id)
        Entrances.add(task.id)
        actions.submit(TodoChanges.restore(task))
        notices.say(t("todo.history.restored"))
    }

    SbScreen(t("todo.history.title")) { bottom ->
        Loaded(state, { live.refresh(TodoDocs.history(scope)) }) { _ ->
            PullRefresh(state.refreshing, { live.refresh(TodoDocs.history(scope), TodoDocs.pulse(scope)) }) {
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = bottom) {
                    item("pulse") { PulseGraph(pulse.data.orEmpty(), Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp).height(48.dp)) }
                    item("search") { HistorySearch(typed, { typed = it }, Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) }
                    item("filters") {
                        CategoryStrip(snapshot.data?.categories.orEmpty(), snapshot.data?.projects.orEmpty(), scope, { chosen ->
                            scopeText = chosen.categoryId?.let { TodoFilter.In(it, chosen.projectId).encoded() }.orEmpty()
                        }, Modifier.padding(vertical = 12.dp))
                    }
                    if (search.isNotEmpty() && !online && !older.started) item("offline") {
                        Text(t("todo.history.offlineSearch"), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
                    }
                    if (items.isEmpty() && !older.loading) item("empty") {
                        Text(
                            t(if (search.isEmpty() && scope.categoryId == null) "todo.history.empty" else "todo.history.noResults"),
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp), style = Body, color = Sb.colors.muted, textAlign = TextAlign.Center,
                        )
                    }
                    days.forEachIndexed { index, day ->
                        item("day:${day.date}", "day") {
                            Text(
                                day.label, Modifier.padding(start = 16.dp, top = if (index == 0) 8.dp else 24.dp, bottom = 8.dp),
                                style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted,
                            )
                        }
                        items(day.items, { it.id }, { "task" }) { task ->
                            HistoryRow(task, openId == task.id, { openId = if (openId == task.id) null else task.id }, { restore(task) })
                        }
                    }
                    item("more") { MoreRow(older, first, online) { work.launch { older.load(first) } } }
                }
            }
        }
    }
}

@Composable
private fun LoadWhileScrolling(list: LazyListState, older: OlderTasks, first: TodoHistoryPage?, online: Boolean) {
    LaunchedEffect(list, older, first?.nextCursor, online, older.items.size) {
        if (!online || older.error != null) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 12 } }
            .distinctUntilChanged().filter { it && older.hasMore(first) }.collect { older.load(first) }
    }
}

private val Body @Composable get() = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 24.sp)

@Composable
private fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, start: Dp = 12.dp, enabled: Boolean = true) {
    Box(
        modifier.tap(enabled = enabled, onTap = onClick).heightIn(min = 44.dp).padding(start = start, end = 12.dp).graphicsLayer { alpha = if (enabled) 1f else 0.5f },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Sb.type.text, color = Sb.colors.muted, maxLines = 1) }
}

@Composable
private fun HistorySearch(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    val style = Body.copy(color = Sb.colors.text)
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = t("todo.history.search") },
        singleLine = true, textStyle = style, cursorBrush = SolidColor(Sb.colors.accent), interactionSource = source,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { field ->
            Row(
                Modifier.background(Sb.colors.text.copy(alpha = 0.045f), shape).ring(shape, if (focused) 0.45f else 0.15f).heightIn(min = 44.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(t("todo.history.search"), style = style, color = Sb.colors.muted, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) SbIconButton(Lucide.X, t("app.clear"), { onChange("") }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp)
            }
        },
    )
}

@Composable
private fun MoreRow(older: OlderTasks, first: TodoHistoryPage?, online: Boolean, onLoad: () -> Unit) {
    if (!older.hasMore(first) && !older.loading) return
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        if (online) QuietButton(t("todo.history.loadMore"), onLoad, enabled = !older.loading)
        else Text(t("todo.history.offline"), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
}

/** A year of completions as one calm line: `todo/pulse-graph.tsx`. */
@Composable
private fun PulseGraph(points: List<TodoPulsePoint>, modifier: Modifier = Modifier) {
    val values = remember(points) { movingAverage(points.map { it.count }) }
    val color = Sb.colors.accent
    Canvas(modifier.semantics { contentDescription = t("todo.history.pulse") }) {
        if (values.size < 2) return@Canvas
        val top = maxOf(values.max(), 1f)
        val edge = 2.dp.toPx()
        val line = calmPath(values.mapIndexed { at, value -> Offset(size.width * at / (values.size - 1), edge + (size.height - 2 * edge) * (1 - value / top)) })
        drawPath(line, color.copy(alpha = 0.7f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Catmull-Rom as curves, the way `todo/history-helpers.ts` draws it. */
private fun calmPath(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    for (at in 0 until points.lastIndex) {
        val from = points[at]
        val to = points[at + 1]
        val one = from + (to - points[maxOf(at - 1, 0)]) / 6f
        val two = to - (points[minOf(at + 2, points.lastIndex)] - from) / 6f
        cubicTo(one.x, one.y, two.x, two.y, to.x, to.y)
    }
}

@Composable
private fun HistoryRow(task: TodoTask, open: Boolean, onToggle: () -> Unit, onRestore: () -> Unit, modifier: Modifier = Modifier) {
    val color = todoColor(task.categoryColor)
    SwipeRow(modifier, toRight = SwipeAction(Lucide.Undo2, color, t("todo.history.restore"), run = onRestore), radius = 0.dp) {
        Column(Modifier.fillMaxWidth().background(Sb.colors.background).padding(start = 16.dp, end = 4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = t("todo.history.details"), onClick = onToggle)
                        .heightIn(min = 44.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    TaskCheck(color, true)
                    Text(task.title, style = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                QuietButton(t("todo.history.restore"), onRestore)
            }
            if (open) Details(task, onToggle)
        }
    }
}

@Composable
private fun Details(task: TodoTask, onClose: () -> Unit) {
    val muted = Sb.colors.muted
    Column(Modifier.padding(start = 36.dp, top = 4.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val moment = Dates.moment(task.completedAt)
        val day = Dates.day(task.completedAt)
        if (day != null) Text(
            listOfNotNull(t("todo.history.completedOn", "date" to "${Dates.long(day)} ${day.year}"), moment?.let(Dates::time)).joinToString(" · "), style = Sb.type.text, color = muted,
        )
        if (task.categoryName != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(todoColor(task.categoryColor), CircleShape))
            Text(task.categoryName, style = Sb.type.text)
        }
        if (task.subtasks.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (step in task.subtasks) Text(
                (if (step.done) "✓ " else "○ ") + step.title, color = if (step.done) muted else Sb.colors.text,
                style = Sb.type.text.copy(textDecoration = if (step.done) TextDecoration.LineThrough else null),
            )
        }
        if (task.notes.isNotBlank()) NoteText(task.notes, color = muted)
        QuietButton(t("todo.history.close"), onClose, start = 0.dp)
    }
}
