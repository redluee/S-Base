package nl.sbase.resume.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PencilLine
import com.composables.icons.lucide.Plus
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.resume.DESCRIPTION_ADVISED
import nl.sbase.resume.DESCRIPTION_MAX
import nl.sbase.resume.Kind
import nl.sbase.resume.LibraryItem
import nl.sbase.resume.ResumeFull
import nl.sbase.resume.Selected
import nl.sbase.resume.formatPeriod
import nl.sbase.resume.ordered
import nl.sbase.resume.toggled
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

private val Kind.title get() = t(if (this == Kind.Experience) "Ervaring" else "Opleiding")
private fun Kind.rowKey(id: Long) = "$wire:$id"

/** The look of the CV, and which jobs and studies are on it in which order. */
@Composable
internal fun CvEditor(full: ResumeFull, library: Map<Kind, List<LibraryItem>>, edits: CvEdits, room: PaddingValues) {
    val haptics = rememberHaptics()
    val navigate = LocalNavigate.current
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    // The order while a row is being dragged; it is saved when the row is dropped.
    val dragged = remember { mutableStateMapOf<Kind, List<Long>>() }
    LaunchedEffect(full.selected) { dragged.clear() }
    fun order(kind: Kind): List<Long> = dragged[kind] ?: full.selected.filter { it.kind == kind && library.getValue(kind).any { row -> row.id == it.refId } }.map { it.refId }

    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val kind = Kind.entries.firstOrNull { from.key.toString().startsWith(it.wire) } ?: return@rememberReorderableLazyListState
        val ids = order(kind).toMutableList()
        val at = ids.indexOfFirst { kind.rowKey(it) == from.key }
        val target = ids.indexOfFirst { kind.rowKey(it) == to.key }
        if (at < 0 || target < 0) return@rememberReorderableLazyListState
        ids.add(target, ids.removeAt(at))
        dragged[kind] = ids
        haptics.tick()
    }
    fun drop(kind: Kind) {
        val ids = dragged[kind] ?: return
        edits.items(full.selected.ordered(kind, ids))
    }

    fun LazyListScope.group(kind: Kind) {
        val rows = library.getValue(kind)
        val chosen = order(kind)
        item("${kind.wire}-title") { SectionTitle(kind.title, Modifier.padding(top = 10.dp).animateItem()) }
        if (rows.isEmpty()) item("${kind.wire}-empty") {
            SbCard {
                Text(t("Nog niets in je bibliotheek."), style = Sb.type.text, color = Sb.colors.muted)
                SbButton(
                    t("Toevoegen"), { navigate("/resume/${kind.wire}") }, Modifier.padding(top = 12.dp), icon = Lucide.Plus,
                )
            }
        }
        val shown = chosen.mapNotNull { id -> rows.firstOrNull { it.id == id } } + rows.filterNot { it.id in chosen }
        items(shown, { kind.rowKey(it.id) }, { "item" }) { item ->
            val selected = full.selected.firstOrNull { it.kind == kind && it.refId == item.id }
            ReorderableItem(reorder, kind.rowKey(item.id), enabled = selected != null) { dragging ->
                val place = chosen.indexOf(item.id)
                fun move(by: Int) = edits.items(full.selected.ordered(kind, chosen.toMutableList().apply { add(place + by, removeAt(place)) }))
                ItemRow(
                    item, kind, selected, dragging,
                    onToggle = {
                        haptics.tick()
                        edits.items(full.selected.toggled(kind, item.id))
                    },
                    onEdit = { editing = kind.rowKey(item.id) },
                    moves = listOfNotNull(
                        CustomAccessibilityAction(t("Omhoog")) { move(-1); true }.takeIf { place > 0 },
                        CustomAccessibilityAction(t("Omlaag")) { move(1); true }.takeIf { place in 0 until chosen.lastIndex },
                    ),
                    handle = Modifier.draggableHandle(
                        onDragStarted = { haptics.lift() },
                        onDragStopped = { drop(kind) },
                    ),
                )
            }
        }
    }

    LazyColumn(Modifier.padding(horizontal = 16.dp), list, contentPadding = room, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item("look") { LookCard(full.resume, edits) }
        group(Kind.Experience)
        group(Kind.Education)
        item("profile") {
            Text(
                t("resume.app.profileElsewhere"), Modifier.padding(top = 12.dp).tap { navigate("/resume/profile") }.padding(vertical = 14.dp, horizontal = 4.dp),
                style = Sb.type.small, color = Sb.colors.muted,
            )
        }
    }

    editing?.let { key ->
        val kind = Kind.entries.first { key.startsWith(it.wire) }
        val item = library.getValue(kind).firstOrNull { kind.rowKey(it.id) == key }
        val selected = full.selected.firstOrNull { it.kind == kind && it.refId == item?.id }
        if (item == null || selected == null) editing = null
        else OverrideSheet(item, kind, selected, { editing = null }) { text ->
            edits.items(full.selected.map { if (it == selected) it.copy(descriptionOverride = text) else it })
        }
    }
}

@Composable
private fun ItemRow(
    item: LibraryItem,
    kind: Kind,
    selected: Selected?,
    dragging: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    moves: List<CustomAccessibilityAction>,
    handle: Modifier,
) {
    val isOn = selected != null
    SbCard(
        Modifier.graphicsLayer {
            scaleX = if (dragging) 1.02f else 1f
            scaleY = if (dragging) 1.02f else 1f
        }.semantics { if (moves.isNotEmpty()) customActions = moves },
        padding = PaddingValues(0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                isOn, { onToggle() }, Modifier.size(48.dp).semantics { contentDescription = t("Opnemen in dit CV") + ": " + item.title(kind) },
                colors = CheckboxDefaults.colors(checkedColor = Sb.colors.accent, checkmarkColor = Sb.colors.onAccent, uncheckedColor = Sb.colors.subtle),
            )
            Column(
                Modifier.weight(1f).tap { if (isOn) onEdit() else onToggle() }.heightIn(min = 60.dp).padding(vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    item.title(kind), style = Sb.type.title, color = if (isOn) Sb.colors.text else Sb.colors.muted, maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(item.organization(kind), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatPeriod(item), style = Sb.type.small, color = Sb.colors.subtle)
            }
            AnimatedVisibility(isOn) {
                Row {
                    SbIconButton(
                        Lucide.PencilLine, t("Omschrijving aanpassen voor dit CV"), onEdit,
                        tint = if (selected?.descriptionOverride != null) Sb.colors.accent else Sb.colors.muted, iconSize = 18.dp,
                    )
                    Box(handle.size(44.dp, 48.dp).semantics { contentDescription = t("Sleep om te verplaatsen") }, contentAlignment = Alignment.Center) {
                        Icon(Lucide.GripVertical, null, Modifier.size(20.dp), tint = Sb.colors.subtle)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverrideSheet(item: LibraryItem, kind: Kind, selected: Selected, onClose: () -> Unit, onSave: (String?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(selected.descriptionOverride ?: item.description) }
    val original = text.trim() == item.description && selected.descriptionOverride == null
    val changed = text != (selected.descriptionOverride ?: item.description)
    nl.sbase.core.ui.SbSheet(onClose, title = item.title(kind), unsaved = changed) { close ->
        Text(t("Omschrijving aanpassen voor dit CV"), style = Sb.type.small, color = Sb.colors.muted)
        DescriptionField(text, { text = it }, t("Omschrijving voor dit CV"))
        if (selected.descriptionOverride != null) SbButton(t("Terug naar originele omschrijving"), {
            onSave(null)
            onClose()
        }, Modifier.fillMaxWidth(), ButtonKind.Outline)
        SbButton(t("app.save"), {
            if (!original) onSave(text.trim())
            onClose()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = changed)
    }
}

/** A long text with a count that warns when it gets too long for a CV. */
@Composable
internal fun DescriptionField(text: String, onChange: (String) -> Unit, label: String) {
    Column {
        SbField(
            text, { onChange(it.take(DESCRIPTION_MAX)) }, label, singleLine = false, minLines = 5, maxLines = 14,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
        Text(
            "${text.length} / $DESCRIPTION_ADVISED " + t("tekens aanbevolen"), Modifier.padding(start = 4.dp, top = 6.dp), style = Sb.type.small,
            color = if (text.length > DESCRIPTION_ADVISED) Sb.colors.warning else Sb.colors.muted,
        )
    }
}
