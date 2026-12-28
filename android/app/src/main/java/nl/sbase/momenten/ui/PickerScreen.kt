package nl.sbase.momenten.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import nl.sbase.momenten.R
import nl.sbase.momenten.core.Selection
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class PickerItem(
    val id: Long,
    val uri: String,
    val video: Boolean,
    val folderId: Long,
    val folder: String,
    val takenAt: Long,
    val safe: Boolean,
)

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.forLanguageTag("nl-NL"))

private fun dayOf(item: PickerItem): LocalDate = Instant.ofEpochMilli(item.takenAt).atZone(ZoneId.systemDefault()).toLocalDate()

/** Picks photos and videos by hand, from any folder. Not the system picker: that one can drop the location. */
@Composable
fun PickerScreen(
    items: List<PickerItem>,
    onUpload: (Set<Long>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initial: Set<Long> = emptySet(),
) {
    var folder by rememberSaveable { mutableStateOf<Long?>(null) }
    var includeSafe by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(initial.toLongArray()) }
    val selected = remember(saved) { saved.toSet() }
    val select = { next: Set<Long> -> saved = next.toLongArray() }

    val shown = remember(items, folder) { if (folder == null) items else items.filter { it.folderId == folder } }
    val days = remember(shown) { shown.groupBy(::dayOf) }
    val ids = remember(shown) { shown.map { it.id } }
    val safe = remember(items) { items.filter { it.safe }.mapTo(HashSet()) { it.id } }
    val selectable = { id: Long -> includeSafe || id !in safe }
    val folders = remember(items) { items.groupBy { it.folderId }.map { (id, list) -> id to list.first().folder } }

    BackHandler(enabled = selected.isNotEmpty()) { select(emptySet()) }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClose, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.close)) }
            Text(
                stringResource(R.string.pick_title),
                Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                fontSize = 22.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(folder == null, { folder = null }, { Text(stringResource(R.string.all_folders)) }) }
            items(folders, key = { it.first }) { (id, name) -> FilterChip(folder == id, { folder = id }, { Text(name) }) }
        }
        if (safe.isNotEmpty()) {
            FilterChip(
                includeSafe,
                {
                    includeSafe = !includeSafe
                    if (!includeSafe) select(selected - safe)
                },
                { Text(stringResource(R.string.pick_include_safe)) },
                Modifier.padding(horizontal = 16.dp),
            )
        }
        Box(Modifier.weight(1f)) {
            if (items.isEmpty()) {
                Text(stringResource(R.string.pick_empty), Modifier.padding(24.dp))
            } else {
                Grid(days, ids, selected, safe, selectable, select)
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.selected, selected.size, number(selected.size)),
                    Modifier.weight(1f),
                    fontWeight = FontWeight.Medium,
                )
                Button({ onUpload(selected) }, Modifier.heightIn(min = 56.dp), enabled = selected.isNotEmpty()) {
                    Text(stringResource(R.string.upload), fontSize = 16.sp)
                }
            }
        }
    }
}

private fun LazyGridState.itemAt(position: Offset): Long? = layoutInfo.visibleItemsInfo
    .firstOrNull { Rect(it.offset.toOffset(), it.size.toSize()).contains(position) }
    ?.key as? Long

/**
 * Long press, then drag. It watches the Initial pass and consumes everything after the long press, so the cell
 * under the finger does not also treat the release as a tap (which would undo the selection).
 */
private suspend fun PointerInputScope.longPressDrag(
    start: (Offset) -> Boolean,
    move: PointerInputScope.(Offset) -> Unit,
    end: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    // Null means the time ran out with the finger still resting: a long press.
    val interrupted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        var held = true
        while (held) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            held = change != null && change.pressed &&
                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
        }
    }
    if (interrupted != null || !start(down.position)) return@awaitEachGesture
    try {
        var pressed = true
        while (pressed) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
            val change = event.changes.firstOrNull { it.id == down.id }
            pressed = change != null && change.pressed
            if (change != null && pressed) this@longPressDrag.move(change.position)
        }
    } finally {
        end()
    }
}

@Composable
private fun Grid(
    days: Map<LocalDate, List<PickerItem>>,
    ids: List<Long>,
    selected: Set<Long>,
    safe: Set<Long>,
    selectable: (Long) -> Boolean,
    select: (Set<Long>) -> Unit,
) {
    val grid = rememberLazyGridState()
    val haptics = LocalHapticFeedback.current
    var scroll by remember { mutableFloatStateOf(0f) }
    val edge = with(LocalDensity.current) { 72.dp.toPx() }
    val current by rememberUpdatedState(selected)
    val order by rememberUpdatedState(ids)
    val canSelect by rememberUpdatedState(selectable)
    var finger by remember { mutableStateOf<Offset?>(null) }
    var drag by remember { mutableStateOf<Triple<Set<Long>, Int, Boolean>?>(null) }

    fun extend() {
        val (before, anchor, value) = drag ?: return
        val id = finger?.let(grid::itemAt) ?: return
        select(Selection.drag(order, before, anchor, order.indexOf(id), value, canSelect))
    }

    // Keep scrolling while the finger rests near the top or bottom during a drag.
    LaunchedEffect(scroll) {
        while (isActive && scroll != 0f) {
            grid.scrollBy(scroll)
            extend()
            delay(16)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        state = grid,
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            longPressDrag(
                start = { position ->
                    val id = grid.itemAt(position)
                    if (id == null || !canSelect(id)) {
                        false
                    } else {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag = Triple(current, order.indexOf(id), id !in current)
                        finger = position
                        extend()
                        true
                    }
                },
                move = { position ->
                    finger = position
                    scroll = when {
                        position.y < edge -> -24f
                        position.y > size.height - edge -> 24f
                        else -> 0f
                    }
                    extend()
                },
                end = {
                    drag = null
                    scroll = 0f
                },
            )
        },
    ) {
        days.forEach { (day, list) ->
            item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    day.format(dayFormat).replaceFirstChar { it.uppercase() },
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.pick_day)) {
                            select(Selection.day(list.map { it.id }, selected, selectable))
                        }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                        .semantics { heading() },
                    fontWeight = FontWeight.Medium,
                )
            }
            items(list, key = { it.id }) { item ->
                Cell(item, item.id in selected, item.id in safe, selectable(item.id)) {
                    select(if (item.id in selected) selected - item.id else selected + item.id)
                }
            }
        }
    }
}

@Composable
private fun Cell(item: PickerItem, selected: Boolean, safe: Boolean, selectable: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val kind = stringResource(if (item.video) R.string.video else R.string.photo)
    val known = if (safe) ", " + stringResource(R.string.already_there) else ""
    val label = "$kind, ${item.folder}$known"
    Box(
        Modifier
            .aspectRatio(1f)
            .toggleable(selected, enabled = selectable, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = label }
            .background(if (selected) colors.primaryContainer else Color.Transparent),
    ) {
        Thumbnail(
            item.uri,
            null,
            RoundedCornerShape(if (selected) 20.dp else 8.dp),
            Modifier.fillMaxSize().padding(if (selected) 8.dp else 0.dp),
            alpha = if (selectable) 1f else 0.45f,
        )
        if (selected) {
            Box(
                Modifier.padding(6.dp).size(26.dp).background(colors.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.check, null, Modifier.size(18.dp), tint = colors.onPrimary)
            }
        }
        if (safe) Badge(stringResource(R.string.already_there), Modifier.align(Alignment.BottomStart))
        if (item.video) Badge(stringResource(R.string.video), Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Badge(text: String, modifier: Modifier) {
    Text(
        text,
        modifier.padding(4.dp).background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = Color.White,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    )
}
