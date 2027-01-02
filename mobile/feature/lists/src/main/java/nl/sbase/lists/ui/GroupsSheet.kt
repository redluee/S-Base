package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.lists.Entity
import nl.sbase.lists.Kind
import nl.sbase.lists.Limits
import nl.sbase.lists.ListGroup
import nl.sbase.lists.SList
import nl.sbase.lists.Schedule
import nl.sbase.lists.normalizeLine

/** A block with rows in a sheet. */
@Composable
internal fun Modifier.listCard(): Modifier {
    val shape = RoundedCornerShape(14.dp)
    return fillMaxWidth().clip(shape).background(Sb.colors.text.copy(alpha = 0.03f)).ring(shape)
}

@Composable
internal fun Modifier.lineAbove(inset: Dp): Modifier {
    val line = Sb.colors.text.copy(alpha = 0.06f)
    return drawBehind { drawRect(line, Offset(inset.toPx(), 0f), Size(size.width - 2 * inset.toPx(), 1.dp.toPx())) }
}

/** The people, parts or groups of a list: add, rename, move and remove. `shared/group-sheet.tsx` */
@Composable
internal fun GroupsSheet(listId: String, onClose: () -> Unit) {
    val list = LocalHere.current.index.list(listId) ?: return LaunchedEffect(Unit) { onClose() }
    SbSheet(onClose) { SheetBody { GroupsEditor(list) } }
}

@Composable
internal fun ColumnScope.GroupsEditor(list: SList) {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val groups = here.index.groupsOf(list.id)
    val timed = list.kind == Kind.CHECKLIST
    var name by rememberSaveable { mutableStateOf("") }
    var schedule by rememberSaveable { mutableStateOf(Schedule.ALWAYS) }
    val ready = normalizeLine(name).isNotEmpty()
    val add = {
        if (normalizeLine(name).isNotEmpty()) {
            here.actions.createGroup(list.id, name, schedule)
            name = ""
            haptics.tick()
        }
    }
    SheetHeading(t("lists.groups.title.${list.kind}"))
    Text(t("lists.groups.hint.${list.kind}"), Modifier.padding(horizontal = 4.dp), style = Sb.type.text, color = Sb.colors.muted)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val hint = t("lists.groups.placeholder.${list.kind}")
            PlainField(name, { name = it.take(Limits.NAME) }, hint, Modifier.weight(1f), hint, height = 48.dp, radius = 14.dp, onDone = add)
            SbIconButton(
                Lucide.Plus, t("lists.groups.add"), add, Modifier.graphicsLayer { alpha = if (ready) 1f else 0.4f }, fill = Sb.colors.text.copy(alpha = 0.06f), enabled = ready, size = 44.dp,
                iconSize = 20.dp,
            )
        }
        if (timed) SchedulePicker(schedule) { schedule = it }
    }
    if (groups.isEmpty()) return Text(t("lists.groups.empty.${list.kind}"), Modifier.padding(horizontal = 4.dp, vertical = 8.dp), style = Sb.type.text, color = Sb.colors.muted)
    // The new order until the document has it.
    var order by remember(groups.map { it.id }) { mutableStateOf<List<String>?>(null) }
    val shown = order?.mapNotNull { id -> groups.firstOrNull { it.id == id } } ?: groups
    SlideColumn(
        shown, { it.id },
        { from, to ->
            val moved = shown.toMutableList().apply { add(to, removeAt(from)) }
            order = moved.map { it.id }
            here.actions.move(Entity.GROUPS, shown[from].id, moved.getOrNull(to - 1)?.id, moved.getOrNull(to + 1)?.id)
        },
        Modifier.listCard(),
    ) { index, group, lifted -> GroupRow(group, timed, (if (index > 0 && !lifted) Modifier.lineAbove(12.dp) else Modifier).then(if (lifted) Modifier.lifted() else Modifier), handle(atOnce = true)) }
}

@Composable
private fun GroupRow(group: ListGroup, timed: Boolean, modifier: Modifier, handle: Modifier) {
    val actions = LocalHere.current.actions
    Column(modifier.padding(horizontal = 4.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(handle.size(28.dp, 48.dp), contentAlignment = Alignment.Center) { Icon(Lucide.GripVertical, null, Modifier.size(16.dp), tint = Sb.colors.muted.copy(alpha = 0.6f)) }
            LineField(
                group.name, t("lists.groups.name"), { actions.patch(Entity.GROUPS, group.id, "name" to it) }, Modifier.weight(1f), Limits.NAME,
                style = FieldText, fill = 0f, inset = 8.dp,
            )
            SbIconButton(
                Lucide.Trash2, t("lists.groups.delete", "name" to group.name), { actions.remove(Entity.GROUPS, group.id) }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
            )
        }
        if (timed) SchedulePicker(group.schedule) { actions.patch(Entity.GROUPS, group.id, "schedule" to it) }
    }
}
