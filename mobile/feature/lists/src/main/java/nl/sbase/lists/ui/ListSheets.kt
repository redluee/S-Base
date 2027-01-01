package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.Kind
import nl.sbase.lists.Limits
import nl.sbase.lists.ListGroup
import nl.sbase.lists.ListsChanges
import nl.sbase.lists.SList
import nl.sbase.lists.Schedule
import nl.sbase.lists.Style
import nl.sbase.lists.normalizeLine
import sh.calvin.reorderable.ReorderableColumn

/** Makes a list, or changes the one with [id] right away. */
@Composable
fun ListSheet(id: String?, startKind: String?, onClose: () -> Unit, onCreated: (SList) -> Unit) {
    val here = LocalHere.current
    if (id != null) {
        val list = here.index.list(id)
        if (list == null) {
            LaunchedEffect(Unit) { onClose() }
            return
        }
        SbSheet(onClose, title = t("lists.sheet.edit")) { close -> EditList(list, close) }
        return
    }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    SbSheet(onClose, title = t(if (kind == null) "lists.sheet.kindTitle" else "lists.sheet.new")) { close ->
        val chosen = kind
        if (chosen == null) KindCards(raised = true) { kind = it }
        else NewList(chosen, { kind = null }) {
            onCreated(it)
            close()
        }
    }
}

private fun iconFor(kind: String) = when (kind) {
    Kind.WISHLIST -> "gift"
    Kind.CHECKLIST -> "sparkles"
    else -> "book"
}

@Composable
private fun NewList(kind: String, onBack: () -> Unit, onDone: (SList) -> Unit) {
    val here = LocalHere.current
    var name by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable { mutableStateOf(Style.PLAIN) }
    var color by rememberSaveable {
        mutableStateOf(ListLook.colors.keys.firstOrNull { free -> here.index.lists.none { it.color == free } } ?: ListLook.colors.keys.first())
    }
    var icon by rememberSaveable { mutableStateOf(iconFor(kind)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        runCatching { focus.requestFocus() }
    }
    val create = {
        val clean = normalizeLine(name)
        if (clean.isNotEmpty()) {
            val id = ListsChanges.newId()
            val chosen = style.takeIf { kind == Kind.COLLECTION }
            here.actions.createList(id, clean, kind, chosen, color, icon)
            onDone(SList(id = id, name = clean, kind = kind, style = chosen, color = color, icon = icon))
        }
    }
    SbField(
        name, { name = it.take(Limits.NAME) }, t("lists.sheet.name"), Modifier.focusRequester(focus), placeholder = t("lists.sheet.namePlaceholder.$kind"),
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { create() }),
    )
    if (kind == Kind.COLLECTION) StylePicker(style, ListLook.color(color)) { style = it }
    LookPickers(color, icon, { color = it }, { icon = it })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("lists.sheet.back"), onBack, Modifier.weight(1f), ButtonKind.Ghost, compact = true)
        SbButton(t("lists.sheet.create"), create, Modifier.weight(1f), ButtonKind.Primary, enabled = name.isNotBlank(), compact = true)
    }
}

@Composable
private fun EditList(list: SList, close: () -> Unit) {
    val here = LocalHere.current
    val confirm = rememberConfirm()
    LineField(list.name, t("lists.sheet.name"), { here.actions.patch(Entity.LISTS, list.id, "name" to it) }, max = Limits.NAME)
    LookPickers(
        list.color, list.icon, { here.actions.patch(Entity.LISTS, list.id, "color" to it) }, { here.actions.patch(Entity.LISTS, list.id, "icon" to it) },
    )
    SbButton(t("lists.sheet.delete"), {
        confirm(t("lists.sheet.deleteTitle", "name" to list.name), t("lists.sheet.deleteBody", "count" to here.index.itemsOf(list.id).size)) {
            here.actions.remove(Entity.LISTS, list.id)
            close()
        }
    }, Modifier.fillMaxWidth(), ButtonKind.Danger, Lucide.Trash2)
}

@Composable
private fun StylePicker(value: String, color: Color, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(t("lists.sheet.style"))
        for (pair in Style.all.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (style in pair) {
                val shape = RoundedCornerShape(Sb.colors.controlRadius)
                val on = value == style
                Column(
                    Modifier.weight(1f).tap(shape = shape, role = Role.RadioButton) { onPick(style) }.semantics { selected = on }
                        .background(if (on) color.copy(alpha = 0.14f) else Sb.colors.raised, shape)
                        .border(1.5.dp, if (on) color else Color.Transparent, shape).padding(12.dp),
                ) {
                    Text(t("lists.style.$style"), style = Sb.type.label)
                    Text(t("lists.style.$style.hint"), style = Sb.type.small, color = Sb.colors.muted)
                }
            }
        }
    }
}

@Composable
private fun LookPickers(color: String, icon: String, onColor: (String) -> Unit, onIcon: (String) -> Unit) {
    val haptics = rememberHaptics()
    val tone = ListLook.color(color)
    Column {
        FieldLabel(t("lists.sheet.color"))
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 5, horizontalArrangement = Arrangement.SpaceBetween) {
            for ((name, value) in ListLook.colors) Box(
                Modifier.size(52.dp).tap(shape = CircleShape, role = Role.RadioButton) {
                    haptics.tick()
                    onColor(name)
                }.semantics {
                    contentDescription = t("todo.color.$name")
                    selected = name == color
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(34.dp).background(value, CircleShape))
                if (name == color) {
                    Box(Modifier.size(44.dp).border(2.dp, value, CircleShape))
                    Icon(Lucide.Check, null, Modifier.size(18.dp), tint = Color.Black)
                }
            }
        }
    }
    Column {
        FieldLabel(t("lists.sheet.icon"), Modifier.padding(bottom = 4.dp))
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = 6, horizontalArrangement = Arrangement.SpaceBetween) {
            for ((name, image) in ListLook.icons) {
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier.padding(vertical = 2.dp).size(48.dp).tap(shape = shape, role = Role.RadioButton) {
                        haptics.tick()
                        onIcon(name)
                    }.background(if (name == icon) tone.copy(alpha = 0.18f) else Color.Transparent, shape).semantics {
                        contentDescription = t("todo.icon.$name")
                        selected = name == icon
                    },
                    contentAlignment = Alignment.Center,
                ) { Icon(image, null, Modifier.size(21.dp), tint = if (name == icon) tone else Sb.colors.muted) }
            }
            repeat((6 - ListLook.icons.size % 6) % 6) { Box(Modifier.size(48.dp)) }
        }
    }
}

/** The people, parts or groups of a list: add, rename, move and remove. */
@Composable
fun GroupsSheet(listId: String, onClose: () -> Unit) {
    val here = LocalHere.current
    val list = here.index.list(listId)
    if (list == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    SbSheet(onClose, title = t("lists.groups.title.${list.kind}")) { GroupsEditor(list) }
}

@Composable
fun GroupsEditor(list: SList) {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val groups = here.index.groupsOf(list.id)
    val timed = list.kind == Kind.CHECKLIST
    var name by rememberSaveable { mutableStateOf("") }
    var schedule by rememberSaveable { mutableStateOf(Schedule.ALWAYS) }
    val add = {
        if (normalizeLine(name).isNotEmpty()) {
            here.actions.createGroup(list.id, name, schedule)
            name = ""
            haptics.tick()
        }
    }
    Text(t("lists.groups.hint.${list.kind}"), style = Sb.type.text, color = Sb.colors.muted)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            SbField(
                name, { name = it.take(Limits.NAME) }, t("lists.groups.placeholder.${list.kind}"), Modifier.weight(1f),
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
            )
            SbIconButton(Lucide.Plus, t("lists.groups.add"), add, tint = Sb.colors.onAccent, fill = list.tone.copy(alpha = if (name.isBlank()) 0.35f else 1f), enabled = name.isNotBlank())
        }
        if (timed && name.isNotBlank()) SchedulePicker(schedule, list.tone) { schedule = it }
    }
    if (groups.isEmpty()) return Text(t("lists.groups.empty.${list.kind}"), style = Sb.type.text, color = Sb.colors.subtle)
    ReorderableColumn(
        groups, onSettle = { from, to ->
            val moved = groups.toMutableList().apply { add(to, removeAt(from)) }
            here.actions.move(Entity.GROUPS, groups[from].id, moved.getOrNull(to - 1)?.id, moved.getOrNull(to + 1)?.id)
        },
        verticalArrangement = Arrangement.spacedBy(8.dp), onMove = { haptics.tick() },
    ) { _, group, lifted ->
        key(group.id) {
            ReorderableItem {
                GroupRow(group, timed, list.tone, lifted, Modifier.draggableHandle(onDragStarted = { haptics.lift() }))
            }
        }
    }
}

@Composable
private fun GroupRow(group: ListGroup, timed: Boolean, color: Color, lifted: Boolean, handle: Modifier) {
    val actions = LocalHere.current.actions
    Column(Modifier.background(if (lifted) Sb.colors.raised else Color.Transparent, RoundedCornerShape(12.dp))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(handle.size(40.dp, 48.dp), contentAlignment = Alignment.Center) { Icon(Lucide.GripVertical, null, Modifier.size(18.dp), tint = Sb.colors.subtle) }
            LineField(group.name, t("lists.groups.name"), { actions.patch(Entity.GROUPS, group.id, "name" to it) }, Modifier.weight(1f), max = Limits.NAME)
            SbIconButton(Lucide.Trash2, t("lists.groups.delete", "name" to group.name), { actions.remove(Entity.GROUPS, group.id) }, tint = Sb.colors.muted, iconSize = 18.dp)
        }
        if (timed) Box(Modifier.padding(start = 40.dp)) { SchedulePicker(group.schedule, color) { actions.patch(Entity.GROUPS, group.id, "schedule" to it) } }
    }
}
