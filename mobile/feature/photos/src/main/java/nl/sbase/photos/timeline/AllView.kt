package nl.sbase.photos.timeline

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.photos.Asset
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.GridLayout
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.MonthCount
import nl.sbase.photos.Pages
import nl.sbase.photos.PhotoGridScope
import nl.sbase.photos.PhotoText
import nl.sbase.photos.Selection
import nl.sbase.photos.TextLink
import nl.sbase.photos.rememberPages
import nl.sbase.photos.viewer.Viewer

/** Where each month begins in the grid: a title and then as many rows as its count says. */
internal class MonthPlaces(val months: List<MonthCount>) {
    private val starts = months.runningFold(0) { at, month -> at + 1 + month.count }
    val total get() = starts.last()
    fun startOf(month: String): Int? = months.indexOfFirst { it.month == month }.takeIf { it >= 0 }?.let { starts[it] }
    fun indexAt(item: Int): Int {
        val found = starts.binarySearch(item)
        return (if (found >= 0) found else -found - 2).coerceIn(0, maxOf(0, months.lastIndex))
    }

    fun between(first: Int, last: Int): List<String> =
        if (months.isEmpty()) emptyList() else months.subList(indexAt(first), indexAt(last) + 1).map { it.month }
}

/**
 * The whole library in one grid. How many photos every month has is known, so the grid is about as long as it will be and
 * any month is one drag away; the photos themselves come when their month is near.
 */
@Stable
internal class Library(
    val state: DocState<List<MonthCount>>, val months: List<MonthCount>, val places: MonthPlaces, val pages: Map<String, Pages>, val shown: List<Asset>,
    val open: (String) -> Unit, private val viewer: @Composable () -> Unit,
) {
    @Composable
    fun Viewer() = viewer()
}

/** [only] is the chosen month, and [head] how many things are above the first one. */
@Composable
internal fun rememberLibrary(state: DocState<List<MonthCount>>, only: String?, layout: GridLayout, list: LazyListState, head: Int): Library {
    var near by remember { mutableStateOf(emptyList<String>()) }
    var pinned by remember { mutableStateOf(emptySet<String>()) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val months = state.data.orEmpty().filter { only == null || it.month == only }
    val known = months.mapTo(HashSet()) { it.month }

    val pages = HashMap<String, Pages>()
    for (month in (near + pinned).distinct()) if (month in known) key(month) {
        val page = rememberPages(AssetQuery(month = month))
        LaunchedEffect(page.assets.size, page.hasMore) { if (page.hasMore) page.loadMore() }
        pages[month] = page
    }
    val places = MonthPlaces(months.map { entry -> MonthCount(entry.month, pages[entry.month]?.takeIf { it.loaded }?.let { layout.rowsOf(it.assets).size } ?: layout.expected(entry.count)) })
    val current by rememberUpdatedState(places)
    val above by rememberUpdatedState(head)
    LaunchedEffect(list, known) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.let { (it.firstOrNull()?.index ?: 0) to (it.lastOrNull()?.index ?: 0) } }.collectLatest { (first, last) ->
            // While flying past there is no time to show them anyway.
            if (near.any { it in known }) delay(70)
            val wanted = current.between(maxOf(0, first - above - 20), maxOf(0, last - above + 20))
            near = (wanted + near).distinct().take(maxOf(8, wanted.size))
        }
    }
    val shown = near.filter { it in known }.sortedDescending().flatMap { pages[it]?.assets.orEmpty() }
    return Library(state, months, places, pages, shown, { opened = it }) {
        opened?.let { id ->
            val photos = pinned.sortedDescending().flatMap { pages[it]?.assets.orEmpty() }.ifEmpty { shown }
            if (photos.isNotEmpty()) Viewer(photos, id, {
                opened = null
                pinned = emptySet()
            }, onShow = { showing ->
                val month = photos.firstOrNull { it.id == showing }?.month
                val at = current.months.indexOfFirst { it.month == month }
                if (at >= 0) pinned = pinned + current.months.subList(maxOf(0, at - 1), minOf(current.months.size, at + 2)).map { it.month }
            })
        }
    }
}

internal fun PhotoGridScope.library(library: Library, selection: Selection, onRetry: () -> Unit) {
    when {
        library.state.data == null && library.state.isLoading -> full("loading") { Loading() }
        library.state.data == null -> full("failed") { LoadFailed(library.state.error, onRetry, Modifier.padding(horizontal = 16.dp)) }
        library.months.isEmpty() -> full("empty") { NoPhotos() }
    }
    for ((index, entry) in library.months.withIndex()) {
        val pages = library.pages[entry.month]
        full("month:${entry.month}", "month") { GroupTitle(PhotoText.month(entry.month).replaceFirstChar { it.uppercase() }, pages?.assets.orEmpty(), selection, first = index == 0) }
        if (pages?.loaded == true) photos(pages.assets) else waiting(entry.count, entry.month)
    }
}

/** The title of a group of photos. While selecting, it can select all of them; that is room it always has. */
@Composable
internal fun GroupTitle(text: String, photos: List<Asset>, selection: Selection, note: String = "", first: Boolean = false) = Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (first) 0.dp else 20.dp).height(if (first) 36.dp else 44.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Text(text, Modifier.semantics { heading() }, style = Sb.type.title.copy(fontSize = 15.2.sp, fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1)
    Text(note, Modifier.weight(1f), style = Sb.type.title.copy(fontWeight = FontWeight.Normal), color = Tw.zinc400, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (selection.isActive && photos.isNotEmpty()) TextLink(t("photos.select"), { selection.toggleAll(photos) })
}

/** The handle at the right: drag it to any month. */
@Composable
internal fun BoxScope.FastScroller(grid: LazyListState, places: MonthPlaces, head: Int) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val now by rememberUpdatedState(places)
    var height by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(grid.isScrollInProgress, dragging) {
        if (grid.isScrollInProgress || dragging != null) visible = true else {
            delay(1_200)
            visible = false
        }
    }
    val info = grid.layoutInfo
    val last = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
    if (places.total < 24) return
    val fraction = dragging ?: (grid.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
    val month = places.months.getOrNull(places.indexAt((fraction * last).toInt() - head))?.month
    LaunchedEffect(month) { if (dragging != null) haptics.tick() }
    AnimatedVisibility(visible, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = 8.dp, bottom = 96.dp), enter = fadeIn(tween(150, easing = Motion.InOut)), exit = fadeOut(tween(150, easing = Motion.InOut))) {
        Box(
            Modifier.fillMaxHeight().width(44.dp).onSizeChanged { height = it.height.toFloat() }.semantics { contentDescription = t("photos.jumpToMonth") }
                .pointerInput(grid) {
                    val knob = 52.dp.toPx()
                    fun go(y: Float) {
                        val at = ((y - knob / 2) / (height - knob)).coerceIn(0f, 1f)
                        dragging = at
                        scope.launch { grid.scrollToItem((at * (head + now.total - 1)).toInt()) }
                    }
                    detectVerticalDragGestures(onDragStart = { go(it.y) }, onDragEnd = { dragging = null }, onDragCancel = { dragging = null }) { change, _ -> go(change.position.y) }
                },
            contentAlignment = Alignment.TopEnd,
        ) {
            val space = with(LocalDensity.current) { (height - 52.dp.toPx()).coerceAtLeast(0f).toDp() }
            Row(Modifier.offset(y = space * fraction).height(52.dp).wrapContentWidth(Alignment.End, unbounded = true), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                if (dragging != null && month != null) Text(
                    PhotoText.month(month), Modifier.clip(CircleShape).background(Sb.colors.accent).padding(horizontal = 14.dp, vertical = 8.dp), style = Sb.type.label, color = Sb.colors.onAccent, softWrap = false,
                )
                Box(Modifier.padding(end = 4.dp).width(6.dp).height(44.dp).clip(CircleShape).background(if (dragging != null) Sb.colors.accent else Color.White.copy(alpha = 0.6f)))
            }
        }
    }
}
