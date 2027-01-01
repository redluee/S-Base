package nl.sbase.photos

import android.content.Context
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import kotlinx.coroutines.isActive
import nl.sbase.core.ui.Haptics
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics

/** How many photos fit next to each other; the choice is kept for next time. */
@Stable
class GridSize(context: Context) {
    private val store = context.getSharedPreferences("photos", Context.MODE_PRIVATE)
    private var value by mutableIntStateOf(store.getInt("columns", 3))
    var columns: Int
        get() = value
        set(next) {
            value = next.coerceIn(2, 7)
            store.edit().putInt("columns", value).apply()
        }
}

@Composable
fun rememberGridSize(): GridSize {
    val context = LocalContext.current.applicationContext
    return remember(context) { GridSize(context) }
}

/** Two fingers make the photos larger or smaller, one step at a time. */
fun Modifier.pinchColumns(size: GridSize, haptics: Haptics): Modifier = pointerInput(size) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var zoom = 1f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.none { it.pressed }) break
            if (event.changes.count { it.pressed } < 2) continue
            zoom *= event.calculateZoom()
            event.changes.forEach { it.consume() }
            val step = if (zoom > 1.28f) -1 else if (zoom < 0.78f) 1 else 0
            if (step != 0) {
                if (size.columns + step in 2..7) {
                    size.columns += step
                    haptics.tick()
                }
                zoom = 1f
            }
        }
    }
}

const val TILE = "photo:"

/** Handles a long press that goes on as a drag over the grid, as in the gallery of the phone. */
@Stable
class DragSelect(private val state: LazyGridState, private val selection: Selection, private val haptics: Haptics) {
    var assets: List<Asset> = emptyList()
    var isHeld by mutableStateOf(false)
        private set
    internal var speed by mutableFloatStateOf(0f)
    private var before: Map<String, Asset> = emptyMap()
    private var from = -1
    private var adding = true
    private var finger = Offset.Zero
    private var last = -1

    private fun indexAt(at: Offset): Int? {
        val info = state.layoutInfo
        val point = IntOffset(at.x.toInt(), at.y.toInt() + info.viewportStartOffset)
        val key = info.visibleItemsInfo.firstOrNull {
            point.x in it.offset.x..it.offset.x + it.size.width && point.y in it.offset.y..it.offset.y + it.size.height
        }?.key as? String ?: return null
        if (!key.startsWith(TILE)) return null
        val id = key.removePrefix(TILE)
        return assets.indexOfFirst { it.id == id }.takeIf { it >= 0 }
    }

    fun start(at: Offset) {
        val index = indexAt(at) ?: return
        haptics.lift()
        isHeld = true
        before = selection.picked
        from = index
        last = index
        adding = assets[index].id !in selection
        selection.drag(before, assets, from, from, adding)
    }

    fun move(at: Offset) {
        if (!isHeld) return
        finger = at
        val height = state.layoutInfo.viewportSize.height
        val edge = height * 0.14f
        speed = when {
            at.y < edge -> -(edge - at.y) / edge
            at.y > height - edge -> (at.y - height + edge) / edge
            else -> 0f
        }
        reach()
    }

    internal fun reach() {
        val index = indexAt(finger) ?: return
        if (index == last) return
        last = index
        haptics.tick()
        selection.drag(before, assets, from, index, adding)
    }

    fun end() {
        isHeld = false
        speed = 0f
    }
}

class PhotoGridScope internal constructor(
    private val grid: LazyGridScope,
    private val selection: Selection?,
    private val drag: DragSelect,
    private val columns: Int,
    private val onOpen: (Asset) -> Unit,
) {
    fun full(key: String, content: @Composable LazyGridItemScope.() -> Unit) =
        grid.item(key, span = { GridItemSpan(maxLineSpan) }, contentType = "full", content = content)

    fun photos(assets: List<Asset>, badge: (Asset) -> String? = { null }) =
        grid.items(assets.size, { TILE + assets[it].id }, contentType = { "photo" }) { index ->
            val asset = assets[index]
            SelectableTile(asset, selection, drag, columns, badge(asset), Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null), onOpen)
        }

    /** Photos of which only the number is known: [assetAt] gives null until they are loaded. */
    fun places(count: Int, key: String, assetAt: (Int) -> Asset?) =
        grid.items(count, { index -> assetAt(index)?.let { TILE + it.id } ?: "$key:$index" }, contentType = { "photo" }) { index ->
            val asset = assetAt(index)
            if (asset == null) PlaceholderTile() else SelectableTile(asset, selection, drag, columns, null, Modifier, onOpen)
        }
}

@Composable
private fun PlaceholderTile() = Box(Modifier.aspectRatio(1f).background(Sb.colors.surface))

@Composable
private fun SelectableTile(asset: Asset, selection: Selection?, drag: DragSelect, columns: Int, badge: String?, modifier: Modifier, onOpen: (Asset) -> Unit) {
    val isSelected = selection != null && asset.id in selection
    val label = PhotoText.describe(asset)
    PhotoTile(
        asset,
        modifier.aspectRatio(1f).semantics {
            contentDescription = label
            if (selection?.isActive == true) selected = isSelected
            if (selection != null) onLongClick {
                selection.toggle(asset)
                true
            }
        }.clickable(remember { MutableInteractionSource() }, null) {
            when {
                // The end of a long press also arrives as a tap.
                drag.isHeld -> Unit
                selection?.isActive == true -> selection.toggle(asset)
                else -> onOpen(asset)
            }
        },
        selected = if (selection?.isActive == true) isSelected else null, compact = columns > 4, badge = badge,
    )
}

@Composable
fun PhotoGrid(
    assets: List<Asset>,
    onOpen: (Asset) -> Unit,
    modifier: Modifier = Modifier,
    selection: Selection? = null,
    state: LazyGridState = rememberLazyGridState(),
    size: GridSize = rememberGridSize(),
    padding: PaddingValues = PaddingValues(),
    gap: Dp = 2.dp,
    onEnd: () -> Unit = {},
    content: PhotoGridScope.() -> Unit,
) {
    val haptics = rememberHaptics()
    val picks = selection ?: remember { Selection() }
    val drag = remember(state, picks) { DragSelect(state, picks, haptics) }
    drag.assets = assets
    LaunchedEffect(drag, drag.isHeld) {
        while (drag.isHeld && isActive) {
            androidx.compose.runtime.withFrameNanos { }
            if (drag.speed != 0f) {
                state.scrollBy(drag.speed.coerceIn(-1f, 1f) * 34f)
                drag.reach()
            }
        }
    }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(state) {
        androidx.compose.runtime.snapshotFlow {
            val info = state.layoutInfo
            info.totalItemsCount to ((info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 60)
        }.collect { (count, near) -> if (near && count > 0) end() }
    }
    LazyVerticalGrid(
        GridCells.Fixed(size.columns),
        modifier.fillMaxSize().pinchColumns(size, haptics).then(
            if (selection == null) Modifier else Modifier.pointerInput(drag) {
                detectDragGesturesAfterLongPress(onDragStart = drag::start, onDragEnd = drag::end, onDragCancel = drag::end) { change, _ ->
                    change.consume()
                    drag.move(change.position)
                }
            },
        ),
        state, padding,
        horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap),
        userScrollEnabled = !drag.isHeld,
    ) { PhotoGridScope(this, selection, drag, size.columns, onOpen).content() }
}
