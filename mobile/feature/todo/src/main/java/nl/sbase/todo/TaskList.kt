package nl.sbase.todo

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlinx.coroutines.delay
import nl.sbase.core.store.Ids
import nl.sbase.core.store.Store
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Origin
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.core.ui.tap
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
    val onAdd: (Origin?) -> Unit,
    val onOpen: (Long) -> Unit,
    val onComplete: (TaskLine) -> Unit,
    val onDelete: (TaskLine) -> Unit,
    val onMove: (TodoTask, TodoMove) -> Unit,
    val onBurst: (Rect, Color) -> Unit,
    val onPlace: (Long, Rect) -> Unit,
)

private const val STAGGER = 28
private const val STAGGER_MAX = 10
private const val SETTLED = 700L
private const val KNOWN = 1_000L

/** Which rows come in how: all of them one after another for another filter, one by one when they are new. */
@Stable
private class Arrivals(keys: Collection<Long>) {
    private val known = HashSet(keys)

    fun isNew(key: Long) = key !in known
    fun know(keys: Collection<Long>) {
        known += keys
    }
}

private val Nudged = tween<IntOffset>(220, easing = CubicBezierEasing(0.34f, 1.4f, 0.64f, 1f))

@Composable
internal fun TaskList(
    data: TodoSnapshot,
    lines: List<TaskLine>,
    keys: Map<Long, Long>,
    filter: String,
    completingId: Long?,
    events: TaskListEvents,
    bottom: PaddingValues,
    state: LazyListState = rememberLazyListState(),
    header: @Composable () -> Unit,
) {
    val haptics = rememberHaptics()
    val ids = remember(lines) { lines.map { it.task.id } }
    val order = rememberDragOrder(ids)
    val shown = order.sorted(lines) { it.task.id }
    val byKey = remember(keys) { keys.entries.associate { (id, key) -> key to id } }
    fun idOf(key: Any) = (key as? String)?.substringAfter('|')?.toLongOrNull()?.let(byKey::get)
    val reorder = rememberReorderableLazyListState(state) { from, to ->
        order.swap(idOf(from.key) ?: return@rememberReorderableLazyListState, idOf(to.key) ?: return@rememberReorderableLazyListState, ids)
        haptics.tick()
    }
    val newest = lines.firstOrNull()?.task?.id
    LaunchedEffect(newest) { if (newest != null && Entrances.isNew(newest) && state.firstVisibleItemIndex > 0) state.animateScrollToItem(0) }

    var version by rememberSaveable { mutableIntStateOf(0) }
    var before by rememberSaveable { mutableStateOf(filter) }
    if (before != filter) {
        before = filter
        version++
    }
    var settled by rememberSaveable(version) { mutableStateOf(version == 0) }
    LaunchedEffect(version) {
        delay(SETTLED)
        settled = true
    }
    val arrivals = remember(version) { Arrivals(keys.values) }
    LaunchedEffect(arrivals, keys) {
        delay(KNOWN)
        arrivals.know(keys.values)
    }

    LazyColumn(Modifier.fillMaxSize().cardBehind(state), state, PaddingValues(bottom = bottom.calculateBottomPadding())) {
        item("filters", "filters") { Box(Modifier.padding(top = 4.dp, bottom = 16.dp)) { header() } }
        if (lines.isEmpty()) {
            item("empty$version") { NothingToDo(data, events.onAdd, Modifier.padding(horizontal = 16.dp)) }
            return@LazyColumn
        }
        item("add", "add") { AddRow(listSummary(lines.map { it.task }), events.onAdd, Modifier.padding(horizontal = 16.dp).cardTop()) }
        itemsIndexed(shown, { _, line -> "$version|${keys[line.task.id] ?: line.task.id}" }, { _, _ -> "task" }) { index, line ->
            val task = line.task
            val stable = keys[task.id] ?: task.id
            val isNew = remember { settled && arrivals.isNew(stable) }
            ReorderableItem(
                reorder, "$version|$stable", Modifier.padding(horizontal = 16.dp),
                // Only while dragging: a row that collapses takes the ones below it along by itself.
                animateItemModifier = if (reorder.isAnyItemDragging) Modifier.animateItem(fadeInSpec = null, placementSpec = Nudged, fadeOutSpec = null) else Modifier,
            ) { lifted ->
                fun drop() {
                    order.dragging = false
                    val move = order.ids?.let { moveOf(it, task.id) } ?: return
                    if (order.ids != ids) events.onMove(task, move)
                }
                val calm = Sb.reducedMotion
                Box(
                    Modifier.graphicsLayer {
                        scaleX = if (lifted && !calm) 1.02f else 1f
                        scaleY = scaleX
                    }.cardBody(lifted).longPressDraggableHandle(
                        onDragStarted = {
                            order.dragging = true
                            haptics.lift()
                        },
                        onDragStopped = ::drop,
                    ),
                ) {
                    val entrance = remember { if (settled) null else Entrance(280, Motion.EaseOut, y = 6.dp) }
                    TaskRow(
                        line, isNew, completing = completingId == task.id,
                        onOpen = { events.onOpen(task.id) },
                        onComplete = { events.onComplete(line) },
                        onDelete = { events.onDelete(line) },
                        onBurst = events.onBurst,
                        onPlace = { events.onPlace(task.id, it) },
                        modifier = if (entrance == null) Modifier else Modifier.enter(entrance, remember { minOf(index, STAGGER_MAX) * STAGGER }),
                        onUp = if (index == 0) null else ({ events.onMove(task, TodoMove(null, shown[index - 1].task.id)) }),
                        onDown = if (index == shown.lastIndex) null else ({ events.onMove(task, TodoMove(shown[index + 1].task.id, null)) }),
                    )
                }
            }
        }
        item("end", "end") { CardEnd(Modifier.padding(horizontal = 16.dp)) }
    }
}

private val CARD = 18.dp
private const val RING = 0.06f

/** Shows where a dragged row leaves its place empty. */
@Composable
private fun Modifier.cardBehind(state: LazyListState): Modifier {
    val surface = Sb.colors.surface
    return drawBehind {
        val items = state.layoutInfo.visibleItemsInfo
        if (items.none { it.contentType == "task" }) return@drawBehind
        val top = items.firstOrNull { it.key == "add" }?.offset?.toFloat() ?: -CARD.toPx()
        val bottom = items.firstOrNull { it.key == "end" }?.offset?.toFloat() ?: (size.height + CARD.toPx())
        drawRoundRect(surface, Offset(16.dp.toPx(), top), Size(size.width - 32.dp.toPx(), bottom - top), CornerRadius(CARD.toPx()))
    }
}

/** The card is one surface over many rows of a lazy list, so every part draws its own piece of it. */
@Composable
private fun Modifier.cardTop(): Modifier {
    val (surface, ring) = Sb.colors.surface to Sb.colors.text.copy(alpha = RING)
    return clip(RoundedCornerShape(topStart = CARD, topEnd = CARD)).drawBehind {
        drawRect(surface)
        val line = 1.dp.toPx()
        drawRoundRect(ring, Offset(line / 2, line / 2), Size(size.width - line, size.height + 2 * CARD.toPx()), CornerRadius(CARD.toPx() - line / 2), Stroke(line))
    }
}

@Composable
private fun Modifier.cardBody(lifted: Boolean): Modifier {
    val (surface, raised, text) = Triple(Sb.colors.surface, Sb.colors.raised, Sb.colors.text)
    val shape = RoundedCornerShape(14.dp)
    if (lifted) return clip(shape).background(raised).border(1.dp, text.copy(alpha = 0.1f), shape)
    val ring = text.copy(alpha = RING)
    return drawBehind {
        drawRect(surface)
        val line = 1.dp.toPx()
        drawRect(ring, size = Size(line, size.height))
        drawRect(ring, Offset(size.width - line, 0f), Size(line, size.height))
        if (size.height > line) drawRect(ring, Offset(16.dp.toPx(), 0f), Size(size.width - 32.dp.toPx(), line))
    }
}

/** Cuts the bottom corners out of whatever row is last. */
@Composable
private fun CardEnd(modifier: Modifier) {
    val (background, ring) = Sb.colors.background to Sb.colors.text.copy(alpha = RING)
    Canvas(modifier.fillMaxWidth().height(1.dp)) {
        val radius = CARD.toPx()
        val line = size.height
        val corners = Path().apply {
            addRect(Rect(0f, -radius, size.width, line))
            op(this, Path().apply { addRoundRect(RoundRect(Rect(0f, -3 * radius, size.width, line), CornerRadius(radius))) }, PathOperation.Difference)
        }
        drawPath(corners, background)
        clipRect(top = -radius, bottom = line) {
            drawRoundRect(ring, Offset(line / 2, -3 * radius), Size(size.width - line, 3 * radius + line / 2), CornerRadius(radius - line / 2), Stroke(line))
        }
    }
}

@Composable
private fun AddRow(summary: ListSummary, onAdd: (Origin?) -> Unit, modifier: Modifier = Modifier) {
    val (danger, accent) = Tw.red400 to Sb.colors.accent
    val anchor = rememberOriginAnchor()
    Row(
        Modifier.then(modifier).fillMaxWidth().anchor(anchor)
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = t("todo.add")) { onAdd(anchor.take(0.dp)) }
            .heightIn(min = 56.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val edge = Sb.colors.text.copy(alpha = 0.2f)
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(22.dp).drawBehind {
                    val dash = 4.dp.toPx()
                    drawCircle(edge, size.width / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.71f))))
                },
                contentAlignment = Alignment.Center,
            ) { Icon(BoldPlus, null, Modifier.size(12.dp), tint = Sb.colors.muted) }
        }
        Text(
            t("todo.add.placeholder"), Modifier.padding(start = 8.dp, end = 12.dp),
            style = Sb.type.text.copy(fontSize = 15.sp), color = Sb.colors.muted, maxLines = 1,
        )
        Text(
            buildAnnotatedString {
                append(t("todo.summary.open", "count" to summary.open))
                if (summary.overdue > 0) {
                    append("  ·  ")
                    withStyle(SpanStyle(danger)) { append(t("todo.summary.overdue", "count" to summary.overdue)) }
                }
                if (summary.today > 0) {
                    append("  ·  ")
                    withStyle(SpanStyle(accent)) { append(t("todo.summary.today", "count" to summary.today)) }
                }
            },
            Modifier.weight(1f), style = Sb.type.small.copy(textAlign = TextAlign.End, fontFeatureSettings = "tnum"), color = Sb.colors.muted, maxLines = 1,
            autoSize = TextAutoSize.StepBased(8.sp, Sb.type.small.fontSize, 0.5.sp),
        )
    }
}

@Composable
private fun NothingToDo(data: TodoSnapshot, onAdd: (Origin?) -> Unit, modifier: Modifier = Modifier) {
    val filtered = data.tasks.isNotEmpty()
    val anchor = rememberOriginAnchor()
    val accent = Sb.colors.accent
    Column(
        modifier.fillMaxWidth().enter(Entrance(300, Motion.EaseOut, y = 6.dp)).padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).background(accent.copy(alpha = 0.1f), CircleShape).ring(CircleShape, 0.25f, accent), contentAlignment = Alignment.Center) {
            Icon(remember { Lucide.Check.drawn(2.5f) }, null, Modifier.size(28.dp), tint = accent)
        }
        Gap(20.dp)
        Text(t(if (filtered) "todo.empty.filtered" else "todo.empty"), style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 28.sp, textAlign = TextAlign.Center))
        Gap(4.dp)
        Text(
            t(if (filtered) "todo.empty.filteredHint" else "todo.empty.hint"), Modifier.widthIn(max = 270.dp),
            style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center,
        )
        Gap(24.dp)
        Row(
            Modifier.anchor(anchor).tap(shape = CircleShape) { onAdd(anchor.take(22.dp)) }
                .background(Sb.colors.text.copy(alpha = 0.06f), CircleShape).ring(CircleShape, 0.1f).heightIn(min = 44.dp).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.Plus, null, Modifier.size(16.dp))
            Text(t("todo.add"), style = Sb.type.text)
        }
        if (!filtered && data.recentCompleted.isNotEmpty()) RecentlyDone(data)
    }
}

@Composable
private fun RecentlyDone(data: TodoSnapshot) {
    Column(Modifier.fillMaxWidth().padding(top = 40.dp)) {
        Text(t("todo.recent"), Modifier.padding(start = 4.dp, bottom = 8.dp), style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)
        val shape = RoundedCornerShape(CARD)
        Column(Modifier.clip(shape).background(Sb.colors.surface).ring(shape)) {
            data.recentCompleted.forEachIndexed { index, task ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Sb.colors.text.copy(alpha = RING)))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { TaskCheck(taskColor(task, data.categories), true) }
                    Text(
                        task.title, Modifier.padding(start = 8.dp), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = Sb.type.text.copy(textDecoration = TextDecoration.LineThrough),
                    )
                }
            }
        }
    }
}
