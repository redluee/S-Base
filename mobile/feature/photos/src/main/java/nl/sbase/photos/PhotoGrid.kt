package nl.sbase.photos

import androidx.compose.runtime.key
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.util.IdentityHashMap
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import nl.sbase.core.ui.Haptics
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics

/** About how many photos fit next to each other; three is what the web shows. The choice is kept for next time. */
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

/** The rows of photos for the width of the grid. */
@Stable
class GridLayout(val width: Float, columns: Int) {
    val target = targetRowHeight(width) * 3f / columns
    private val made = IdentityHashMap<List<Asset>, List<TileRow>>()
    internal val byKey = HashMap<String, TileRow>()

    fun rowsOf(assets: List<Asset>): List<TileRow> {
        if (made.size > 200) made.clear()
        return made.getOrPut(assets) { justify(assets, width, target).onEach { byKey[it.key] = it } }
    }

    fun expected(count: Int) = expectedRows(count, width, target)

    /** Which photo is at [x] dp from the start of a row. */
    internal fun assetAt(key: String, x: Float): Asset? {
        var end = SIDE
        return byKey[key]?.tiles?.firstOrNull { tile ->
            end += tile.width + GRID_GAP
            x < end
        }?.asset
    }

    companion object {
        const val SIDE = 16f
    }
}

/** Handles a long press that goes on as a drag over the grid, as in the gallery of the phone. */
@Stable
class DragSelect(private val state: LazyListState, private val selection: Selection, private val haptics: Haptics, private val density: Float) {
    var layout: GridLayout? = null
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
        val y = at.y.toInt() + info.viewportStartOffset
        val key = info.visibleItemsInfo.firstOrNull { y in it.offset..it.offset + it.size }?.key as? String ?: return null
        if (!key.startsWith(TILE)) return null
        val id = layout?.assetAt(key.removePrefix(TILE), at.x / density)?.id ?: return null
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

@Composable
fun rememberGridLayout(maxWidth: Dp, size: GridSize): GridLayout {
    val width = maxWidth.value - 2 * GridLayout.SIDE
    return remember(width, size.columns) { GridLayout(width, size.columns) }
}

class PhotoGridScope internal constructor(
    private val list: LazyListScope,
    private val selection: Selection?,
    private val drag: DragSelect,
    private val layout: GridLayout,
    private val onFavorite: (Asset) -> Unit,
    private val onOpen: (Asset) -> Unit,
) {
    /** One thing over the whole width. It keeps its own distance from the sides. */
    fun full(key: String, type: String = "full", content: @Composable LazyItemScope.() -> Unit) = list.item(key, type, content)

    fun photos(assets: List<Asset>, badge: (Asset) -> String? = { null }) {
        val rows = layout.rowsOf(assets)
        list.items(rows.size, { TILE + rows[it].key }, { "photos" }) { index ->
            val row = rows[index]
            Row(
                Modifier.padding(start = GridLayout.SIDE.dp, end = GridLayout.SIDE.dp, bottom = if (index < rows.lastIndex) GRID_GAP.dp else 0.dp).height(row.height.dp),
                Arrangement.spacedBy(GRID_GAP.dp),
            ) {
                for (tile in row.tiles) key(tile.asset.id) { GridTile(tile.asset, Modifier.width(tile.width.dp).fillMaxHeight(), selection, drag, badge(tile.asset), onFavorite, onOpen) }
            }
        }
    }

    /** Photos of which only the number is known, until they are loaded. */
    fun waiting(count: Int, name: String) = list.items(layout.expected(count), { "$name:$it" }, { "waiting" }) {
        Box(Modifier.padding(start = GridLayout.SIDE.dp, end = GridLayout.SIDE.dp, bottom = GRID_GAP.dp).fillMaxWidth().height(layout.target.dp).clip(RoundedCornerShape(4.dp)).background(Sb.colors.surface))
    }
}

@Composable
private fun GridTile(
    asset: Asset, modifier: Modifier, selection: Selection?, drag: DragSelect, badge: String?, onFavorite: (Asset) -> Unit, onOpen: (Asset) -> Unit,
) {
    val selecting = selection?.isActive == true
    val isSelected = selection != null && asset.id in selection
    val label = PhotoText.describe(asset)
    Box(modifier) {
        PhotoTile(
            asset,
            Modifier.fillMaxSize().semantics {
                contentDescription = label
                if (selecting) selected = isSelected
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
            selected = if (selecting) isSelected else null, badge = badge,
        )
        if (!selecting) FavoriteStar(asset, Modifier.align(Alignment.TopEnd)) { onFavorite(asset) }
    }
}

@Composable
fun PhotoGrid(
    assets: List<Asset>,
    onOpen: (Asset) -> Unit,
    modifier: Modifier = Modifier,
    selection: Selection? = null,
    state: LazyListState = rememberLazyListState(),
    size: GridSize = rememberGridSize(),
    padding: PaddingValues = PaddingValues(),
    given: GridLayout? = null,
    pinch: Boolean = true,
    onEnd: () -> Unit = {},
    content: PhotoGridScope.() -> Unit,
) = BoxWithConstraints(modifier.fillMaxSize()) {
    val haptics = rememberHaptics()
    val photos = rememberPhotoActions()
    val density = LocalDensity.current.density
    val picks = selection ?: remember { Selection() }
    val layout = given ?: rememberGridLayout(maxWidth, size)
    val drag = remember(state, picks) { DragSelect(state, picks, haptics, density) }
    drag.assets = assets
    drag.layout = layout
    LaunchedEffect(drag, drag.isHeld) {
        while (drag.isHeld && isActive) {
            withFrameNanos { }
            if (drag.speed != 0f) {
                state.scrollBy(drag.speed.coerceIn(-1f, 1f) * 34f)
                drag.reach()
            }
        }
    }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            info.totalItemsCount to ((info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 20)
        }.collect { (count, near) -> if (near && count > 0) end() }
    }
    LazyColumn(
        Modifier.fillMaxSize().then(if (pinch) Modifier.pinchColumns(size, haptics) else Modifier).then(
            if (selection == null) Modifier else Modifier.pointerInput(drag) {
                detectDragGesturesAfterLongPress(onDragStart = drag::start, onDragEnd = drag::end, onDragCancel = drag::end) { change, _ ->
                    change.consume()
                    drag.move(change.position)
                }
            },
        ),
        state, padding, userScrollEnabled = !drag.isHeld,
    ) {
        PhotoGridScope(this, selection, drag, layout, { asset ->
            haptics.confirm()
            photos.favorite(listOf(asset), !asset.favorite)
        }, onOpen).content()
    }
}
