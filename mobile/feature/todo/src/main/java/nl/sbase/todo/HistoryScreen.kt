package nl.sbase.todo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Undo2
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SearchField
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.smoothPath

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
                    item("pulse") { PulseGraph(pulse.data.orEmpty(), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(56.dp)) }
                    item("search") { SearchField(typed, { typed = it }, t("todo.history.search"), Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                    item("filters") {
                        CategoryStrip(snapshot.data?.categories.orEmpty(), snapshot.data?.projects.orEmpty(), scope, { chosen ->
                            scopeText = chosen.categoryId?.let { TodoFilter.In(it, chosen.projectId).encoded() }.orEmpty()
                        })
                    }
                    if (search.isNotEmpty() && !online && !older.started) item("offline") {
                        Text(t("todo.history.offlineSearch"), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
                    }
                    if (items.isEmpty() && !older.loading) item("empty") {
                        EmptyState(t(if (search.isEmpty() && scope.categoryId == null) "todo.history.empty" else "todo.history.noResults"), icon = Lucide.History)
                    }
                    for (day in days) {
                        stickyHeader("day:${day.date}", "day") {
                            Text(
                                day.label.replaceFirstChar { it.uppercase() },
                                Modifier.fillMaxWidth().background(Sb.colors.background).padding(start = 16.dp, top = 14.dp, bottom = 6.dp),
                                style = Sb.type.label, color = Sb.colors.muted,
                            )
                        }
                        items(day.items, { it.id }, { "task" }) { task ->
                            HistoryRow(task, openId == task.id, { openId = if (openId == task.id) null else task.id }, { restore(task) }, Modifier.animateItem())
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

@Composable
private fun MoreRow(older: OlderTasks, first: TodoHistoryPage?, online: Boolean, onLoad: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(8.dp), contentAlignment = Alignment.Center) {
        when {
            older.loading -> CircularProgressIndicator(Modifier.size(22.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
            !older.hasMore(first) -> Unit
            !online -> Text(t("todo.history.offline"), style = Sb.type.small, color = Sb.colors.subtle, textAlign = TextAlign.Center)
            older.error != null -> SbButton(t("todo.history.loadMore"), onLoad, kind = ButtonKind.Ghost)
        }
    }
}

/** A year of completions as one calm line. */
@Composable
private fun PulseGraph(points: List<TodoPulsePoint>, modifier: Modifier = Modifier) {
    val values = remember(points) { movingAverage(points.map { it.count }) }
    val color = Sb.colors.accent
    Canvas(modifier.semantics { contentDescription = t("todo.history.pulse") }) {
        if (values.size < 2) return@Canvas
        val top = maxOf(values.max(), 1f)
        val edge = 2.dp.toPx()
        val line = smoothPath(values.mapIndexed { at, value -> Offset(size.width * at / (values.size - 1), size.height - edge - (size.height - 2 * edge) * value / top) })
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.16f), Color.Transparent)))
        drawPath(line, color.copy(alpha = 0.75f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun HistoryRow(task: TodoTask, open: Boolean, onToggle: () -> Unit, onRestore: () -> Unit, modifier: Modifier = Modifier) {
    val color = todoColor(task.categoryColor)
    SwipeRow(modifier, toRight = SwipeAction(Lucide.Undo2, color, t("todo.history.restore"), run = onRestore), radius = 0.dp) {
        Column(Modifier.fillMaxWidth().background(Sb.colors.background)) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = t("todo.history.details"), onClick = onToggle)
                    .heightIn(min = 54.dp).padding(start = 16.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                TaskCheck(color, { 1f })
                Column(Modifier.weight(1f)) {
                    Text(task.title, style = Sb.type.text, maxLines = if (open) 6 else 1, overflow = TextOverflow.Ellipsis)
                    val time = Dates.moment(task.completedAt)?.let(Dates::time)
                    Text(listOfNotNull(time, task.categoryName).joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
                }
            }
            AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { Details(task, onRestore) }
        }
    }
}

@Composable
private fun Details(task: TodoTask, onRestore: () -> Unit) {
    Column(Modifier.padding(start = 53.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val day = Dates.day(task.completedAt)
        if (day != null) Text(t("todo.history.completedOn", "date" to "${Dates.long(day)} ${day.year}"), style = Sb.type.small, color = Sb.colors.muted)
        if (task.subtasks.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (step in task.subtasks) Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                TaskCheck(todoColor(task.categoryColor), { if (step.done) 1f else 0f }, Modifier.padding(top = 2.dp), size = 15.dp)
                Text(
                    step.title, color = if (step.done) Sb.colors.muted else Sb.colors.text,
                    style = Sb.type.small.copy(textDecoration = if (step.done) TextDecoration.LineThrough else null),
                )
            }
        }
        if (task.notes.isNotBlank()) NoteText(task.notes, color = Sb.colors.muted)
        SbButton(t("todo.history.restore"), onRestore, icon = Lucide.Undo2, compact = true)
    }
}
