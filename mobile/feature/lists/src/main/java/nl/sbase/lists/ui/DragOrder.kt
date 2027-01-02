package nl.sbase.lists.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.ReorderableLazyListState
import sh.calvin.reorderable.rememberReorderableLazyListState

/** A row that can be dragged, and the section it is in. */
data class Placed(val id: String, val section: String? = null)

/**
 * The order of rows while one is dragged, and after that until the documents have the new one. Keys of draggable rows
 * are their ids.
 */
@Stable
class DragOrder internal constructor() {
    internal var order by mutableStateOf<List<Placed>?>(null)
    internal var source: List<Placed> = emptyList()

    /** The rows of [section] in the order to show. */
    fun <T : Any> rows(section: String?, all: Map<String, T>, usual: List<T>): List<T> =
        order?.filter { it.section == section }?.mapNotNull { all[it.id] } ?: usual

    internal fun move(from: Any, to: Any, crossing: Boolean) {
        val now = order ?: source
        val start = now.indexOfFirst { it.id == from }
        if (start >= 0 && to is String && to.startsWith(EMPTY)) {
            if (crossing) order = now - now[start] + now[start].copy(section = to.removePrefix(EMPTY).ifEmpty { null })
            return
        }
        val end = now.indexOfFirst { it.id == to }
        if (start < 0 || end < 0 || (!crossing && now[start].section != now[end].section)) return
        val moved = now[start].copy(section = now[end].section)
        order = now.toMutableList().apply {
            removeAt(start)
            add(end, moved)
        }
    }

    internal fun drop(id: String, onDrop: (id: String, section: String?, afterId: String?, beforeId: String?) -> Unit) {
        val now = order ?: return
        if (now == source) return
        val row = now.firstOrNull { it.id == id } ?: return
        val section = now.filter { it.section == row.section }
        val at = section.indexOf(row)
        onDrop(id, row.section, section.getOrNull(at - 1)?.id, section.getOrNull(at + 1)?.id)
    }
}

@Stable
class DragList internal constructor(val order: DragOrder, val state: ReorderableLazyListState, internal val onEnd: (String) -> Unit, private val onStart: () -> Unit) {
    /** Holding the row picks it up. */
    fun handle(scope: ReorderableCollectionItemScope, id: String): Modifier = with(scope) {
        Modifier.longPressDraggableHandle(onDragStarted = { onStart() }, onDragStopped = { onEnd(id) })
    }

    /** Picks the row up at once. */
    fun grip(scope: ReorderableCollectionItemScope, id: String): Modifier = with(scope) {
        Modifier.draggableHandle(onDragStarted = { onStart() }, onDragStopped = { onEnd(id) })
    }
}

private const val EMPTY = "none:"
private val Nudged = tween<IntOffset>(220, easing = CubicBezierEasing(0.34f, 1.4f, 0.64f, 1f))

/** A row that can be dragged. Others only slide while that happens: one that collapses takes the rows below it along. */
@Composable
internal fun LazyItemScope.DragRow(drag: DragList, id: String, content: @Composable ReorderableCollectionItemScope.(Boolean) -> Unit) {
    val calm = Sb.reducedMotion
    ReorderableItem(
        drag.state, id, animateItemModifier = if (drag.state.isAnyItemDragging && !calm) Modifier.animateItem(null, Nudged, null) else Modifier,
    ) { lifted ->
        Box(
            Modifier.graphicsLayer {
                scaleX = if (lifted && !calm) 1.02f else 1f
                scaleY = scaleX
            },
        ) { content(lifted) }
    }
}

/** What a section without rows shows; a row can be dropped on it. */
internal fun LazyListScope.emptySection(section: String?, drag: DragList, part: CardPart) {
    val key = EMPTY + section.orEmpty()
    item(key, part) {
        ReorderableItem(drag.state, key) {
            Text(t("lists.collection.plain.emptyGroup"), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), style = Sb.type.text, color = Sb.colors.muted)
        }
    }
}

/**
 * Dragging in a lazy list that may hold other things too. [rows] are all draggable rows in the order of the list; with
 * [crossing] a row can be dropped in another section.
 */
@Composable
fun rememberDragList(
    list: LazyListState,
    rows: List<Placed>,
    crossing: Boolean = false,
    onDrop: (id: String, section: String?, afterId: String?, beforeId: String?) -> Unit,
): DragList {
    val haptics = rememberHaptics()
    val order = remember { DragOrder() }
    val cross by rememberUpdatedState(crossing)
    val drop by rememberUpdatedState(onDrop)
    order.source = rows
    LaunchedEffect(rows) { order.order = null }
    val state = rememberReorderableLazyListState(list) { from, to ->
        order.move(from.key, to.key, cross)
        haptics.tick()
    }
    return remember(state) { DragList(order, state, { order.drop(it, drop) }, haptics::lift) }
}
