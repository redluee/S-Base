package nl.sbase.resume.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PencilLine
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.resume.DESCRIPTION_MAX
import nl.sbase.resume.Entry
import nl.sbase.resume.Kind
import nl.sbase.resume.LibraryItem
import nl.sbase.resume.ResumeFull
import nl.sbase.resume.Selected
import nl.sbase.resume.formatPeriod
import nl.sbase.resume.ordered
import nl.sbase.resume.toggled

private val Kind.title get() = t(if (this == Kind.Experience) "Ervaring" else "Opleiding")

/** A row that is being moved. [insertAt] is where it lands; a green line shows that place, as on the web. */
private data class Moving(val kind: Kind, val refId: Long, val insertAt: Int)

/** The look of the CV, and which jobs and studies are on it in which order. */
@Composable
internal fun CvEditor(full: ResumeFull, library: Map<Kind, List<LibraryItem>>, edits: CvEdits, room: PaddingValues, side: Dp, top: @Composable () -> Unit) {
    val now by rememberUpdatedState(full)
    val scroll = rememberScrollState()
    Column(Modifier.imePadding().verticalScroll(scroll).padding(room)) {
        top()
        Column(Modifier.padding(horizontal = side), Arrangement.spacedBy(16.dp)) {
            LookCard(full.resume, edits)
            for (kind in Kind.entries) Group(kind, full.selected.filter { it.kind == kind }, library.getValue(kind), scroll) { change ->
                edits.items(change(now.selected))
            }
        }
    }
}

@Composable
private fun Group(
    kind: Kind,
    selected: List<Selected>,
    library: List<LibraryItem>,
    scroll: ScrollState,
    onChange: ((List<Selected>) -> List<Selected>) -> Unit,
) {
    val haptics = rememberHaptics()
    val navigate = LocalNavigate.current
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var moving by remember { mutableStateOf<Moving?>(null) }
    val places = remember { mutableStateMapOf<Long, Rect>() }
    var finger by remember { mutableFloatStateOf(0f) }
    val chosen = selected.filter { row -> library.any { it.id == row.refId } }.map { it.refId }
    val order by rememberUpdatedState(chosen)

    fun aim() {
        val row = moving ?: return
        val at = order.count { id -> places[id]?.let { finger > it.center.y } == true }
        if (at == row.insertAt) return
        haptics.tick()
        moving = row.copy(insertAt = at)
    }
    fun drop(isDone: Boolean) {
        val row = moving ?: return
        moving = null
        val from = order.indexOf(row.refId)
        val to = if (row.insertAt > from) row.insertAt - 1 else row.insertAt
        if (!isDone || from < 0 || to == from) return
        val ids = order.toMutableList().apply { add(to, removeAt(from)) }
        onChange { it.ordered(kind, ids) }
    }
    EdgeScroll(moving != null, scroll, { finger }) { aim() }

    Block(title = kind.title) {
        if (library.isEmpty()) Text(
            linked(t("Nog niets in je bibliotheek.") + " ", t("Toevoegen")) { navigate("/resume/${kind.wire}") }, style = Sb.type.small, color = Tw.zinc500,
        )
        else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shown = chosen.mapNotNull { id -> library.firstOrNull { it.id == id } } + library.filterNot { it.id in chosen }
            for (item in shown) key(item.id) {
                val index = chosen.indexOf(item.id)
                val from = moving?.let { chosen.indexOf(it.refId) } ?: -1
                val at = moving?.insertAt?.takeUnless { from < 0 || it == from || it == from + 1 }
                ItemRow(
                    item, kind, selected.firstOrNull { it.refId == item.id }, index, chosen.size, open == item.id, moving?.refId == item.id,
                    line = when {
                        at == null || index < 0 -> 0
                        at == index -> -1
                        at == chosen.size && index == chosen.lastIndex -> 1
                        else -> 0
                    },
                    onToggle = {
                        haptics.tick()
                        onChange { it.toggled(kind, item.id) }
                    },
                    onOpen = { open = item.id.takeIf { open != item.id } },
                    onMove = { by -> onChange { it.ordered(kind, chosen.toMutableList().apply { add(index + by, removeAt(index)) }) } },
                    onText = { text -> onChange { rows -> rows.map { if (it.kind == kind && it.refId == item.id) it.copy(descriptionOverride = text) else it } } },
                    modifier = Modifier.onGloballyPositioned { places[item.id] = it.boundsInRoot() },
                    handle = Modifier.dragging(
                        onStart = {
                            haptics.lift()
                            moving = Moving(kind, item.id, order.indexOf(item.id))
                        },
                        onMove = {
                            finger = it
                            aim()
                        },
                        onEnd = ::drop,
                    ),
                )
            }
        }
    }
}

/** Scrolls while a row is held near the top or the bottom of the screen. */
@Composable
private fun EdgeScroll(isOn: Boolean, scroll: ScrollState, finger: () -> Float, onScroll: () -> Unit) {
    val height = LocalView.current.rootView.height
    val margin = with(LocalDensity.current) { 80.dp.toPx() }
    fun past() = finger().let { if (it < margin * 2) it - margin * 2 else if (it > height - margin) it - (height - margin) else 0f }
    val isPast by remember(height, margin) { derivedStateOf { past() != 0f } }
    LaunchedEffect(isOn, isPast) {
        while (isOn && isPast) {
            withFrameNanos { }
            if (scroll.scrollBy(past() / 8) == 0f) break
            onScroll()
        }
    }
}

/** Follows the finger from the first touch, in the coordinates of the window. */
@Composable
private fun Modifier.dragging(onStart: () -> Unit, onMove: (Float) -> Unit, onEnd: (Boolean) -> Unit): Modifier {
    val start by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val top = remember { floatArrayOf(0f) }
    return onGloballyPositioned { top[0] = it.positionInRoot().y }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            move(top[0] + down.position.y)
            start()
            var isDone = false
            try {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        isDone = true
                        break
                    }
                    move(top[0] + change.position.y)
                }
            } finally {
                end(isDone)
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: LibraryItem,
    kind: Kind,
    selected: Selected?,
    index: Int,
    count: Int,
    isOpen: Boolean,
    isMoving: Boolean,
    line: Int,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    onText: (String?) -> Unit,
    modifier: Modifier,
    handle: Modifier,
) {
    val accent = Sb.colors.accent
    val seen by animateFloatAsState(if (isMoving) 0.4f else 1f, tween(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut), label = "moving")
    Column(
        modifier.fillMaxWidth().drawWithContent {
            drawContent()
            if (line != 0) {
                val thick = 2.dp.toPx()
                val y = if (line < 0) -5.dp.toPx() else size.height + 3.dp.toPx()
                drawRoundRect(accent, Offset(0f, y), Size(size.width, thick), CornerRadius(thick / 2))
            }
        }.graphicsLayer { alpha = seen }.background(Tw.zinc950.copy(alpha = 0.6f), Rounded).border(1.dp, if (isMoving) accent else Edge, Rounded),
    ) {
        Row(Modifier.padding(end = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Box(
                Modifier.padding(start = 2.dp).size(44.dp).toggleable(selected != null, role = Role.Checkbox, interactionSource = null, indication = null) { onToggle() }
                    .semantics { contentDescription = t("Opnemen in dit CV") + ": " + item.title(kind) },
                Alignment.Center,
            ) { Tick(selected != null, 16.dp) }
            Column(
                Modifier.weight(1f).tap(enabled = selected != null, scale = 1f, onTap = onOpen).heightIn(min = 44.dp).padding(top = 12.dp, end = 8.dp, bottom = 12.dp),
            ) {
                Text(itemLine(item.title(kind), item.organization(kind)), style = Sb.type.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatPeriod(item), style = Sb.type.small, color = Tw.zinc500)
            }
            if (selected != null) {
                IconAction(
                    Lucide.PencilLine, t("Omschrijving aanpassen voor dit CV"), onOpen,
                    tint = if (selected.descriptionOverride != null) Fuchsia else Tw.zinc400,
                )
                IconAction(Lucide.ArrowUp, t("Omhoog"), { onMove(-1) }, enabled = index > 0)
                IconAction(Lucide.ArrowDown, t("Omlaag"), { onMove(1) }, enabled = index < count - 1)
                Box(handle.size(36.dp, 44.dp).semantics { contentDescription = t("Sleep om te verplaatsen") }, Alignment.Center) {
                    Icon(Lucide.GripVertical, null, Modifier.size(16.dp), tint = Tw.zinc500)
                }
            }
        }
        if (isOpen && selected != null) Override(item, selected, onText)
    }
}

/** The text of the item on this CV only. */
@Composable
private fun Override(item: LibraryItem, selected: Selected, onText: (String?) -> Unit) {
    val draft = rememberDraft(selected.descriptionOverride ?: item.description) { onText(it) }
    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
        Entry(
            draft.value, { draft.set(it.take(DESCRIPTION_MAX)) }, t("Omschrijving voor dit CV"), showLabel = false, lines = 4,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        Count(draft.value)
        if (selected.descriptionOverride != null) Box(
            Modifier.heightIn(min = 44.dp).tap {
                draft.reset(item.description)
                onText(null)
            },
            Alignment.CenterStart,
        ) { Text(t("Terug naar originele omschrijving"), style = Sb.type.small, color = Tw.zinc400, textDecoration = TextDecoration.Underline) }
    }
}
