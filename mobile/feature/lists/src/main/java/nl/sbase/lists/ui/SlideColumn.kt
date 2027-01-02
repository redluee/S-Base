package nl.sbase.lists.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.ui.Haptics
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics

private val Nudge = CubicBezierEasing(0.34f, 1.4f, 0.64f, 1f)
private const val NUDGE = 220
private const val SLIDE = 360

/** Where the row at [from] lands when its middle is at [middle]. `motion/reorder-helpers.ts` */
internal fun slotFor(middles: List<Float>, from: Int, middle: Float): Int = middles.withIndex().count { (at, other) -> at != from && other < middle }

/** What a dragged row of [height] does to the one at [index]. */
internal fun shiftFor(index: Int, from: Int, to: Int, height: Int): Int = when {
    index == from -> 0
    from < to && index in from + 1..to -> -height
    from > to && index in to until from -> height
    else -> 0
}

private class Slot {
    var y = 0
    var height = 0
    var placed = false
    var shift by mutableStateOf(Animatable(0f))
    val slide = Animatable(1f)
    var away = 0f
    /** Set while measuring; the animation itself can only start after that. */
    var waiting = false

    fun offset(held: Boolean, drag: Float): Float {
        val left = 1 - Motion.EaseOut.transform(slide.value)
        return if (held) drag else shift.value + if (waiting) away else away * left
    }
}

@Stable
internal class SlideState(private val scope: CoroutineScope, private val haptics: Haptics) {
    private val slots = HashMap<Any, Slot>()
    private var order: List<Any> = emptyList()
    private var from = 0
    private var to = 0
    private var drag by mutableFloatStateOf(0f)
    var held by mutableStateOf<Any?>(null)
        private set
    var calm = false
    var onMove: (from: Int, to: Int) -> Unit = { _, _ -> }

    fun start(key: Any) {
        from = order.indexOf(key).takeIf { it >= 0 } ?: return
        to = from
        drag = 0f
        held = key
        haptics.lift()
    }

    fun move(by: Float) {
        val slot = slots[held ?: return] ?: return
        drag += by
        val next = slotFor(order.map { key -> slots[key]?.let { it.y + it.height / 2f } ?: 0f }, from, slot.y + slot.height / 2f + drag)
        if (next == to) return
        to = next
        haptics.tick()
        order.forEachIndexed { index, key ->
            val other = slots[key] ?: return@forEachIndexed
            val target = shiftFor(index, from, to, slot.height).toFloat()
            if (other.shift.targetValue != target) scope.launch { if (calm) other.shift.snapTo(target) else other.shift.animateTo(target, tween(NUDGE, easing = Nudge)) }
        }
    }

    /** Rows glide from where the finger left them to their new place. */
    fun end(keep: Boolean) {
        val key = held ?: return
        val now = order.map { it to (slots[it]?.offset(it == key, drag) ?: 0f) }
        val moved = keep && from != to
        held = null
        drag = 0f
        for ((id, offset) in now) slots[id]?.let { slot ->
            slot.shift = Animatable(0f)
            slide(slot, offset + if (moved) slot.y - landing(order.indexOf(id)) else 0f)
        }
        if (moved) {
            skips = true
            onMove(from, to)
        }
    }

    private var skips = false

    private fun landing(index: Int): Float {
        val next = order.toMutableList().apply { add(to, removeAt(from)) }
        return next.takeWhile { it != order[index] }.sumOf { slots[it]?.height ?: 0 }.toFloat()
    }

    private fun slide(slot: Slot, from: Float) {
        if (calm || abs(from) < 1f) {
            slot.away = 0f
            return
        }
        slot.away = from
        slot.waiting = true
        scope.launch {
            slot.slide.snapTo(0f)
            slot.waiting = false
            slot.slide.animateTo(1f, tween(SLIDE, easing = LinearEasing))
        }
    }

    fun measured(keys: List<Any>, heights: List<Int>, slides: Boolean) {
        val changed = keys != order
        val glides = changed && slides && order.isNotEmpty() && held == null && !skips
        var y = 0
        keys.forEachIndexed { index, key ->
            val slot = slots.getOrPut(key) { Slot() }
            if (glides && slot.placed && slot.y != y) slide(slot, slot.y + slot.offset(false, 0f) - y)
            slot.y = y
            slot.height = heights[index]
            slot.placed = true
            y += heights[index]
        }
        if (changed) {
            slots.keys.retainAll(keys.toSet())
            order = keys
            skips = false
        }
    }

    fun place(key: Any) = slots[key]?.y ?: 0
    fun offset(key: Any) = slots[key]?.offset(held == key, drag) ?: 0f
}

/** Gives a row its handle. */
internal class SlideHandle(private val state: SlideState, private val key: Any) {
    /** Holding it picks the row up; [atOnce] is for a grip. */
    fun handle(atOnce: Boolean = false): Modifier = Modifier.pointerInput(key, atOnce) {
        val start: (Offset) -> Unit = { state.start(key) }
        val move: (PointerInputChange, Offset) -> Unit = { change, by ->
            change.consume()
            state.move(by.y)
        }
        if (atOnce) detectVerticalDragGestures(start, { state.end(true) }, { state.end(false) }) { change, by -> move(change, Offset(0f, by)) }
        else detectDragGesturesAfterLongPress(start, { state.end(true) }, { state.end(false) }, move)
    }
}

/**
 * Rows under each other that can be dragged to another place, and that slide when their order changes.
 * `motion/use-reorder.ts` and `motion/use-list-flip.ts`, for the short lists in a sheet or card.
 */
@Composable
internal fun <T> SlideColumn(
    items: List<T>,
    keyOf: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    slides: Boolean = true,
    row: @Composable SlideHandle.(index: Int, item: T, lifted: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val state = remember { SlideState(scope, haptics) }
    state.calm = Sb.reducedMotion
    state.onMove = onMove
    val keys = items.map(keyOf)
    Layout(
        {
            items.forEachIndexed { index, item ->
                val id = keys[index]
                key(id) {
                    val handle = remember(id) { SlideHandle(state, id) }
                    Box { handle.row(index, item, state.held == id) }
                }
            }
        },
        modifier,
    ) { measurables, constraints ->
        val rows = measurables.map { it.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }
        state.measured(keys, rows.map { it.height }, slides)
        layout(constraints.maxWidth, rows.sumOf { it.height }) {
            rows.forEachIndexed { index, placeable ->
                val id = keys[index]
                placeable.placeWithLayer(0, state.place(id), if (state.held == id) 1f else 0f) {
                    translationY = state.offset(id)
                    val scale = if (state.held == id && !state.calm) 1.02f else 1f
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    }
}
