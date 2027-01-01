package nl.sbase.todo

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.delay
import nl.sbase.core.store.Ids
import nl.sbase.core.store.Store
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberHaptics
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Keeps the identity of a row while its temporary id is replaced by the real one, so it does not blink. */
internal class StableKeys(private val store: Store) {
    private val temporary = LinkedHashSet<Long>()

    fun of(ids: List<Long>): Map<Long, Long> {
        ids.filterTo(temporary, Ids::isTemporary)
        val back = temporary.associateBy { store.currentId(it) }
        return ids.associateWith { back[it] ?: it }
    }
}

/** The order while a row is dragged, and until the data has caught up. */
@Stable
internal class DragOrder {
    var ids by mutableStateOf<List<Long>?>(null)
    var dragging by mutableStateOf(false)

    fun swap(from: Long, to: Long, current: List<Long>) {
        val order = (ids ?: current).toMutableList()
        val target = order.indexOf(to)
        if (target < 0 || !order.remove(from)) return
        order.add(target, from)
        ids = order
    }

    fun <T> sorted(items: List<T>, idOf: (T) -> Long): List<T> {
        val order = ids ?: return items
        val place = order.withIndex().associate { it.value to it.index }
        return items.sortedBy { place[idOf(it)] ?: -1 }
    }
}

@Composable
internal fun rememberDragOrder(actual: List<Long>): DragOrder {
    val order = remember { DragOrder() }
    LaunchedEffect(actual, order.dragging) {
        if (order.dragging || order.ids == null) return@LaunchedEffect
        if (order.ids != actual) delay(700)
        order.ids = null
    }
    return order
}

internal class TaskListEvents(
    val onAdd: () -> Unit,
    val onOpen: (Long) -> Unit,
    val onComplete: (TaskLine) -> Unit,
    val onDelete: (TaskLine) -> Unit,
    val onMove: (TodoTask, TodoMove) -> Unit,
    val onBurst: (androidx.compose.ui.geometry.Rect, androidx.compose.ui.graphics.Color) -> Unit,
    val onPlace: (Long, androidx.compose.ui.geometry.Rect) -> Unit,
)

@Composable
internal fun TaskList(
    data: TodoSnapshot,
    lines: List<TaskLine>,
    keys: Map<Long, Long>,
    openId: Long?,
    completingId: Long?,
    events: TaskListEvents,
    bottom: PaddingValues,
    state: LazyListState = rememberLazyListState(),
) {
    val haptics = rememberHaptics()
    val ids = remember(lines) { lines.map { it.task.id } }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(lines) { it.task.id }
    val byKey = remember(keys) { keys.entries.associate { (id, key) -> key to id } }
    val reorder = rememberReorderableLazyListState(state) { from, to ->
        val moving = byKey[from.key as? Long] ?: return@rememberReorderableLazyListState
        val target = byKey[to.key as? Long] ?: return@rememberReorderableLazyListState
        order.swap(moving, target, ids)
        haptics.tick()
    }
    val newest = lines.firstOrNull()?.task?.id
    LaunchedEffect(newest) { if (newest != null && Entrances.isNew(newest) && state.firstVisibleItemIndex > 0) state.animateScrollToItem(0) }

    val radius = Sb.colors.cardRadius
    LazyColumn(
        Modifier.fillMaxSize(), state,
        PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottom.calculateBottomPadding()),
    ) {
        if (lines.isEmpty()) {
            item("empty") { NothingToDo(data, events.onAdd, Modifier.animateItem()) }
            return@LazyColumn
        }
        item("add", "add") {
            AddRow(listSummary(lines.map { it.task }), events.onAdd, Modifier.clip(RoundedCornerShape(topStart = radius, topEnd = radius)))
        }
        itemsIndexed(shown, { _, line -> keys[line.task.id] ?: line.task.id }, { _, _ -> "task" }) { index, line ->
            val task = line.task
            ReorderableItem(reorder, keys[task.id] ?: task.id) { lifted ->
                val lift by animateDpAsState(if (lifted) 10.dp else 0.dp, label = "lift")
                fun drop() {
                    order.dragging = false
                    val move = order.ids?.let { moveOf(it, task.id) } ?: return
                    if (order.ids != ids) events.onMove(task, move)
                }
                Column(
                    Modifier.graphicsLayer {
                        scaleX = 1f + 0.02f * (lift / 10.dp)
                        scaleY = scaleX
                    }.shadow(lift, RoundedCornerShape(if (lifted) radius else 0.dp)).longPressDraggableHandle(
                        onDragStarted = {
                            order.dragging = true
                            haptics.lift()
                        },
                        onDragStopped = ::drop,
                    ),
                ) {
                    Box(Modifier.background(Sb.colors.surface).padding(start = 16.dp)) { HairLine() }
                    TaskRow(
                        line, hidden = openId == task.id, completing = completingId == task.id,
                        onOpen = { events.onOpen(task.id) },
                        onComplete = { events.onComplete(line) },
                        onDelete = { events.onDelete(line) },
                        onBurst = events.onBurst,
                        onPlace = { events.onPlace(task.id, it) },
                        onUp = if (index == 0) null else ({ events.onMove(task, TodoMove(null, shown[index - 1].task.id)) }),
                        onDown = if (index == shown.lastIndex) null else ({ events.onMove(task, TodoMove(shown[index + 1].task.id, null)) }),
                    )
                }
            }
        }
        item("end", "end") {
            Box(
                Modifier.animateItem().fillMaxWidth().height(8.dp)
                    .background(Sb.colors.surface, RoundedCornerShape(bottomStart = radius, bottomEnd = radius)),
            )
        }
    }
}

@Composable
private fun AddRow(summary: ListSummary, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val (danger, accent) = Sb.colors.danger to Sb.colors.accent
    Row(
        modifier.fillMaxWidth().background(Sb.colors.surface).clickable(role = Role.Button, onClickLabel = t("todo.add"), onClick = onAdd)
            .heightIn(min = 56.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(23.dp).border(1.5.dp, Sb.colors.subtle.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Lucide.Plus, null, Modifier.size(13.dp), tint = Sb.colors.muted)
            }
        }
        Text(t("todo.add.placeholder"), Modifier.padding(start = 4.dp, end = 10.dp), style = Sb.type.text, color = Sb.colors.muted, maxLines = 1)
        Text(
            buildAnnotatedString {
                append(t("todo.summary.open", "count" to summary.open))
                if (summary.overdue > 0) {
                    append(" · ")
                    withStyle(SpanStyle(danger)) { append(t("todo.summary.overdue", "count" to summary.overdue)) }
                }
                if (summary.today > 0) {
                    append(" · ")
                    withStyle(SpanStyle(accent)) { append(t("todo.summary.today", "count" to summary.today)) }
                }
            },
            Modifier.weight(1f), style = Sb.type.small.copy(textAlign = TextAlign.End), color = Sb.colors.muted, maxLines = 1,
            autoSize = TextAutoSize.StepBased(10.sp, Sb.type.small.fontSize, 0.5.sp),
        )
    }
}

@Composable
private fun NothingToDo(data: TodoSnapshot, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val filtered = data.tasks.isNotEmpty()
    Column(modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).background(Sb.colors.accent.copy(alpha = 0.1f), CircleShape).border(1.dp, Sb.colors.accent.copy(alpha = 0.3f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Check, null, Modifier.size(28.dp), tint = Sb.colors.accent) }
        Gap(18.dp)
        Text(t(if (filtered) "todo.empty.filtered" else "todo.empty"), style = Sb.type.heading, textAlign = TextAlign.Center)
        Gap(4.dp)
        Text(
            t(if (filtered) "todo.empty.filteredHint" else "todo.empty.hint"), Modifier.padding(horizontal = 32.dp),
            style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center,
        )
        Gap(20.dp)
        SbButton(t("todo.add"), onAdd, icon = Lucide.Plus, kind = ButtonKind.Default)
        if (!filtered && data.recentCompleted.isNotEmpty()) RecentlyDone(data)
    }
}

@Composable
private fun RecentlyDone(data: TodoSnapshot) {
    Column(Modifier.fillMaxWidth().padding(top = 36.dp)) {
        Text(t("todo.recent"), Modifier.padding(start = 4.dp, bottom = 8.dp), style = Sb.type.label, color = Sb.colors.muted)
        Column(Modifier.clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.surface)) {
            data.recentCompleted.forEachIndexed { index, task ->
                if (index > 0) Box(Modifier.padding(start = 16.dp)) { HairLine() }
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { TaskCheck(taskColor(task, data.categories), { 1f }) }
                    Text(
                        task.title, Modifier.padding(start = 4.dp), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = Sb.type.text.copy(textDecoration = TextDecoration.LineThrough),
                    )
                }
            }
        }
    }
}
