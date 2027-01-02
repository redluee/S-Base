package nl.sbase.dashboard.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.core.ui.Haptics
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.dashboard.PlacedTile
import nl.sbase.dashboard.move
import nl.sbase.dashboard.placeTiles

private val COMPACT_ROW = 60.dp

internal fun gap(columns: Int) = if (columns == 4) 16.dp else 12.dp

private fun row(columns: Int) = if (columns == 4) 176.dp else 152.dp

/** How tiles make room, land and change size. */
private const val GLIDE = 420

/** A hold in edit mode picks a tile up; short enough to feel direct, long enough to scroll past. */
private const val GRAB_MS = 130L

internal data class GridPlan(val rects: Map<String, Rect>, val height: Dp)

@Composable
internal fun rememberGridPlan(tiles: List<PlacedTile>, columns: Int, width: Dp): GridPlan {
    val density = LocalDensity.current
    return remember(tiles, columns, width, density) {
        with(density) {
            val text = fontScale.coerceIn(1f, 1.6f)
            val gap = gap(columns).toPx()
            val unit = (width.toPx() - gap * (columns - 1)) / columns
            val cells = placeTiles(tiles, columns)
            val compact = tiles.filter { it.isCompact }.map { it.id }.toSet()
            val rows = cells.filterKeys { it !in compact }.values.maxOfOrNull { it.row + it.rows } ?: 0
            val row = row(columns).toPx() * text
            val compactRow = COMPACT_ROW.toPx() * text
            val open = rows * (row + gap)
            val rects = cells.mapValues { (id, cell) ->
                val step = if (id in compact) compactRow else row
                val top = (if (id in compact) open else 0f) + cell.row * (step + gap)
                val left = cell.column * (unit + gap)
                Rect(left, top, left + cell.columns * unit + (cell.columns - 1) * gap, top + cell.rows * step + (cell.rows - 1) * gap)
            }
            GridPlan(rects, (rects.values.maxOfOrNull { it.bottom } ?: 0f).toDp())
        }
    }
}

/** The tile that is being dragged, in the coordinates of the grid. */
@Stable
internal class TileDrag(private val scope: CoroutineScope) {
    var id by mutableStateOf<String?>(null)
        private set
    private var pointer by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero

    /** Tile under the finger that already gave way; it must be left before it can move again. */
    private var passed: String? = null
    private var landing: Job? = null
    var held by mutableStateOf(false)
        private set
    lateinit var plan: () -> GridPlan
    lateinit var compact: (String) -> Boolean

    fun place(rect: Rect): Offset = pointer - Offset(minOf(grab.x, rect.width - 24f), minOf(grab.y, rect.height - 24f))

    fun start(tile: String, at: Offset) {
        landing?.cancel()
        pointer = at
        grab = at - plan().rects.getValue(tile).topLeft
        passed = null
        id = tile
        held = true
    }

    fun moveBy(step: Offset) {
        pointer += step
    }

    /** The tile that has to make room now. */
    fun target(): String? {
        val over = plan().rects.entries.firstOrNull { (other, rect) -> other != id && compact(other) == compact(id!!) && rect.contains(pointer) }?.key
        if (over == passed) return null
        passed = over
        return over
    }

    fun end() {
        held = false
        landing = scope.launch {
            val dragged = id ?: return@launch
            val rect = plan().rects[dragged]
            if (rect != null) {
                Animatable(place(rect) - rect.topLeft, Offset.VectorConverter).animateTo(Offset.Zero, tween(GLIDE, easing = Motion.EaseOut)) {
                    grab = Offset.Zero
                    pointer = rect.topLeft + value
                }
            }
            id = null
        }
    }
}

/**
 * The tiles at their place in [plan]. They glide and resize whenever the plan changes. A long press picks a tile up (in
 * [editing] a short hold is enough), after which the others make room for it.
 */
@Composable
internal fun TileGrid(
    tiles: List<PlacedTile>,
    plan: GridPlan,
    editing: Boolean,
    scroll: ScrollState,
    onEdit: () -> Unit,
    onMove: (String, String) -> Unit,
    onDrop: () -> Unit,
    modifier: Modifier = Modifier,
    tile: @Composable (PlacedTile, Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val drag = remember { TileDrag(scope) }
    val shownPlan by rememberUpdatedState(plan)
    val shownTiles by rememberUpdatedState(tiles)
    val isEditing by rememberUpdatedState(editing)
    val edit by rememberUpdatedState(onEdit)
    val move by rememberUpdatedState(onMove)
    val drop by rememberUpdatedState(onDrop)
    drag.plan = { shownPlan }
    drag.compact = { id -> shownTiles.any { it.id == id && it.isCompact } }
    val top = remember { floatArrayOf(0f) }

    AutoScroll(drag, scroll, top, haptics) { target -> drag.id?.let { move(it, target) } }

    Box(
        modifier.height(plan.height).onGloballyPositioned { top[0] = it.positionInRoot().y }.pointerInput(drag) {
            awaitEachGesture {
                // Buttons on a tile keep their own touches in edit mode; before that a hold anywhere picks the tile up.
                val down = awaitFirstDown(requireUnconsumed = isEditing)
                val id = shownPlan.rects.entries.firstOrNull { it.value.contains(down.position) }?.key ?: return@awaitEachGesture
                val onGrip = isEditing && gripOf(shownTiles.first { it.id == id }, shownPlan.rects.getValue(id)).contains(down.position)
                if (onGrip) down.consume()
                else if (!holds(down, if (isEditing) GRAB_MS else viewConfiguration.longPressTimeoutMillis)) return@awaitEachGesture
                if (!isEditing) edit()
                haptics.lift()
                drag.start(id, down.position)
                try {
                    follow(down) { step ->
                        drag.moveBy(step)
                        drag.target()?.let {
                            haptics.tick()
                            move(id, it)
                        }
                    }
                } finally {
                    drag.end()
                    drop()
                }
            }
        },
    ) {
        for (placed in tiles) key(placed.id) { TileFrame(placed, plan, drag) { tile(placed, drag.id == placed.id) } }
    }
}

private fun Density.gripOf(tile: PlacedTile, rect: Rect): Rect {
    val inset = gripInset(tile.size).toPx()
    val side = GRIP.toPx()
    val top = if (tile.isCompact) rect.center.y - side / 2 else rect.top + inset
    return Rect(Offset(rect.left + inset, top), Size(side, side))
}

/** False when the finger goes up, moves on or is taken over by the page before [time] is over. */
private suspend fun AwaitPointerEventScope.holds(down: PointerInputChange, time: Long): Boolean {
    val ended = withTimeoutOrNull(time) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null || !change.pressed || event.changes.size > 1) break
            // A button also consumes the very first touch; only what it does after that counts.
            if ((change.previousPressed && change.isConsumed) || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
        }
        true
    }
    return ended == null
}

/** Reads the finger before anything else does, so neither the page nor a button reacts to it. */
private suspend fun AwaitPointerEventScope.follow(down: PointerInputChange, onStep: (Offset) -> Unit) {
    while (true) {
        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return
        val step = change.position - change.previousPosition
        change.consume()
        if (!change.pressed) return
        if (step != Offset.Zero) onStep(step)
    }
}

/** Scrolls the page while a tile is held near its top or bottom. */
@Composable
private fun AutoScroll(drag: TileDrag, scroll: ScrollState, top: FloatArray, haptics: Haptics, onMove: (String) -> Unit) {
    val height by rememberUpdatedState(LocalWindowInfo.current.containerSize.height)
    val move by rememberUpdatedState(onMove)
    val zone = with(LocalDensity.current) { 110.dp.toPx() }

    /** From -1 (up) to 1 (down); 0 when the tile is not near an edge. */
    fun speed(): Float {
        val rect = drag.id?.let { drag.plan().rects[it] } ?: return 0f
        val upper = top[0] + drag.place(rect).y
        val lower = upper + minOf(rect.height, zone * 2)
        return (if (upper < zone) (upper - zone) / zone else if (lower > height - zone) (lower - height + zone) / zone else 0f).coerceIn(-1f, 1f)
    }
    LaunchedEffect(drag.held) {
        if (drag.held) snapshotFlow { speed() != 0f }.collectLatest { near ->
            while (near) {
                withFrameNanos { }
                val moved = scroll.dispatchRawDelta(speed() * zone * 0.14f)
                // At the end of the page there is nothing to do until the tile moves again.
                if (moved == 0f) break
                drag.moveBy(Offset(0f, moved))
                drag.target()?.let {
                    haptics.tick()
                    move(it)
                }
            }
        }
    }
}

@Composable
private fun TileFrame(placed: PlacedTile, plan: GridPlan, drag: TileDrag, content: @Composable () -> Unit) {
    val target = plan.rects.getValue(placed.id)
    val calm = Sb.reducedMotion
    val rect = remember { Animatable(target, Rect.VectorConverter) }
    val dragged = drag.id == placed.id
    LaunchedEffect(target) { if (calm) rect.snapTo(target) else rect.animateTo(target, tween(GLIDE, easing = Motion.EaseOut)) }
    // Picked up at once; it only settles slowly.
    val lift = animateFloatAsState(if (dragged && drag.held) 1f else 0f, if (dragged && drag.held) snap() else tween(GLIDE, easing = Motion.EaseOut), label = "lift")
    Box(
        Modifier
            .zIndex(if (dragged) 1f else 0f)
            .offset { (if (dragged) drag.place(rect.value) else rect.value.topLeft).round() }
            .layout { measurable, _ ->
                val size = rect.value.size
                val placeable = measurable.measure(Constraints.fixed(size.width.roundToInt().coerceAtLeast(0), size.height.roundToInt().coerceAtLeast(0)))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                scaleX = 1 + 0.03f * lift.value
                scaleY = 1 + 0.03f * lift.value
            }
            .drawBehind { if (lift.value > 0) shadow(lift.value) },
    ) { content() }
}

/** `0 24px 48px` of black at 60%, which the elevation of Android cannot make. */
private fun DrawScope.shadow(strength: Float) = drawIntoCanvas {
    val paint = android.graphics.Paint().apply {
        color = android.graphics.Color.argb((153 * strength).toInt(), 0, 0, 0)
        maskFilter = BlurMaskFilter(24.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
    }
    it.nativeCanvas.drawRoundRect(0f, 24.dp.toPx(), size.width, size.height + 24.dp.toPx(), 40.dp.toPx(), 40.dp.toPx(), paint)
}
