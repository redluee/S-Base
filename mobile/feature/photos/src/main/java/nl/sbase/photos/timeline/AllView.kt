package nl.sbase.photos.timeline

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.AssetImage
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.MonthCount
import nl.sbase.photos.Pages
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoGrid
import nl.sbase.photos.PhotoText
import nl.sbase.photos.Selection
import nl.sbase.photos.photoShade
import nl.sbase.photos.rememberPages
import nl.sbase.photos.viewer.Viewer

/** Where each month begins in the grid: a title and then its photos. */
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
 * The whole library in one grid. How many photos every month has is known, so the grid is as long as it will be and
 * any month is one drag away; the photos themselves come when their month is near.
 */
@Composable
internal fun AllView(state: DocState<List<MonthCount>>, target: String?, onArrived: () -> Unit, selection: Selection, padding: PaddingValues, onUpload: () -> Unit) {
    val actions = rememberActions()
    val counts = state.data
    when {
        counts == null && state.isLoading -> return TimelineSkeleton()
        counts == null -> return FailureState(state.error, { actions.refresh(PhotoDocs.months) })
        counts.isEmpty() -> return NoPhotos(onUpload)
    }
    val grid = rememberLazyGridState()
    var near by remember { mutableStateOf(emptyList<String>()) }
    var pinned by remember { mutableStateOf(emptySet<String>()) }
    var opened by remember { mutableStateOf<String?>(null) }

    val pages = HashMap<String, Pages>()
    for (month in (near + pinned).distinct()) key(month) {
        val page = rememberPages(AssetQuery(month = month))
        LaunchedEffect(page.assets.size, page.hasMore) { if (page.hasMore) page.loadMore() }
        pages[month] = page
    }
    val places = MonthPlaces(counts!!.map { entry -> pages[entry.month]?.takeIf { it.loaded && !it.hasMore }?.let { MonthCount(entry.month, it.assets.size) } ?: entry })
    val current by rememberUpdatedState(places)
    LaunchedEffect(target, counts.isNotEmpty()) {
        val start = target?.let(current::startOf) ?: return@LaunchedEffect
        grid.scrollToItem(start)
        onArrived()
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.let { (it.firstOrNull()?.index ?: 0) to (it.lastOrNull()?.index ?: 0) } }.collectLatest { (first, last) ->
            // While flying past there is no time to show them anyway.
            if (near.isNotEmpty()) delay(70)
            val wanted = current.between(maxOf(0, first - 60), last + 60)
            near = (wanted + near).distinct().take(maxOf(8, wanted.size))
        }
    }
    val visible = near.sortedDescending().flatMap { pages[it]?.assets.orEmpty() }
    Box(Modifier.fillMaxSize()) {
        PhotoGrid(visible, { opened = it.id }, selection = selection, state = grid, padding = padding) {
            for (entry in places.months) {
                full("month:${entry.month}") { MonthTitle(entry, pages[entry.month], selection) }
                places(entry.count, entry.month) { index -> pages[entry.month]?.assets?.getOrNull(index) }
            }
        }
        FastScroller(grid, places)
    }
    opened?.let { id ->
        val shown = pinned.sortedDescending().flatMap { pages[it]?.assets.orEmpty() }.ifEmpty { visible }
        Viewer(shown, id, {
            opened = null
            pinned = emptySet()
        }, onShow = { showing ->
            val month = shown.firstOrNull { it.id == showing }?.month
            val at = current.months.indexOfFirst { it.month == month }
            if (at >= 0) pinned = pinned + current.months.subList(maxOf(0, at - 1), minOf(current.months.size, at + 2)).map { it.month }
        })
    }
}

@Composable
private fun MonthTitle(entry: MonthCount, pages: Pages?, selection: Selection) = Row(
    Modifier.fillMaxWidth().height(64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(PhotoText.month(entry.month).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = Sb.type.title)
    if (selection.isActive && pages?.loaded == true) SbButton(t("photos.select"), { selection.toggleAll(pages.assets) }, kind = ButtonKind.Ghost, compact = true)
    else Text(entry.count.toString(), Modifier.padding(end = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
}

/** The handle at the right: drag it to any month. */
@Composable
private fun BoxScope.FastScroller(grid: LazyGridState, places: MonthPlaces) {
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
    if (info.totalItemsCount < 80) return
    val fraction = dragging ?: (grid.firstVisibleItemIndex.toFloat() / last).coerceIn(0f, 1f)
    val month = places.months.getOrNull(places.indexAt((fraction * last).toInt()))?.month
    LaunchedEffect(month) { if (dragging != null) haptics.tick() }
    AnimatedVisibility(visible, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = 8.dp, bottom = 96.dp), enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxHeight().width(44.dp).onSizeChanged { height = it.height.toFloat() }.semantics { contentDescription = t("photos.jumpToMonth") }
                .pointerInput(grid) {
                    val knob = 52.dp.toPx()
                    fun go(y: Float) {
                        val at = ((y - knob / 2) / (height - knob)).coerceIn(0f, 1f)
                        dragging = at
                        scope.launch { grid.scrollToItem((at * (now.total - 1)).toInt()) }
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

@Composable
internal fun YearsView(padding: PaddingValues, onPick: (String) -> Unit) {
    val actions = rememberActions()
    val state = rememberDoc(PhotoDocs.years).value
    val years = state.data
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            years == null && state.isLoading -> item { TimelineSkeleton() }
            years == null -> item { FailureState(state.error, { actions.refresh(PhotoDocs.years) }) }
            years.isEmpty() -> item { NoPhotos({}) }
        }
        items(years.orEmpty(), { it.year }) { year ->
            Box(Modifier.animateItem().fillMaxWidth().aspectRatio(1.6f).semantics { contentDescription = t("photos.openYear", "year" to year.year) }.tap(shape = RoundedCornerShape(18.dp)) { onPick(year.year) }) {
                year.cover?.let { AssetImage(it, Modifier.fillMaxSize(), "screen") }
                Box(Modifier.fillMaxSize().background(photoShade))
                Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                    Text(year.year, style = Sb.type.display.copy(fontSize = androidx.compose.ui.unit.TextUnit(38f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Color.White)
                    Text(PhotoText.count(year.count), style = Sb.type.small, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}
