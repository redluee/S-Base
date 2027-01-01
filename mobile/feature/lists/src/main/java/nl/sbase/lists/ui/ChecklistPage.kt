package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.ProgressRing
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.lists.CheckSection
import nl.sbase.lists.Entity
import nl.sbase.lists.Limits
import nl.sbase.lists.ListRun
import nl.sbase.lists.Progress
import nl.sbase.lists.SList
import nl.sbase.lists.Schedule
import nl.sbase.lists.buildChecklist
import sh.calvin.reorderable.ReorderableItem

private enum class RunPanel { Round, History }

@Composable
fun ChecklistPage(list: SList, onBack: () -> Unit) {
    val here = LocalHere.current
    val groups = here.index.groupsOf(list.id)
    val items = here.index.itemsOf(list.id)
    val run = here.index.openRun(list.id)
    var editing by rememberSaveable { mutableStateOf(false) }
    var showLater by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<RunPanel?>(null) }
    val model = remember(groups, items, run, here.day, editing) { buildChecklist(groups, items, run?.checks.orEmpty(), here.day, editing) }
    val sections = if (editing) (model.due + model.later).sortedBy { it.group?.position ?: Double.NEGATIVE_INFINITY } else model.due
    val waves = remember { mutableStateMapOf<String, Int>() }
    var bursts by remember { mutableIntStateOf(0) }
    Celebrate(model.due, model.progress, { id -> waves[id] = (waves[id] ?: 0) + 1 }) { bursts++ }

    val scroll = rememberLazyListState()
    val drag = rememberDragList(scroll, remember(sections) { sections.flatMap { s -> s.rows.map { Placed(it.item.id, s.group?.id) } } }, crossing = true) { id, section, after, before ->
        here.actions.moveItem(id, section, sectioned = true, after, before)
    }
    val titled = groups.isNotEmpty() || model.later.isNotEmpty()

    ListFrame(
        list, onBack, state = scroll,
        menu = listOf(MenuItem(t("lists.checklist.history"), Lucide.History) { panel = RunPanel.History }),
        actions = {
            SbIconButton(
                if (editing) Lucide.Check else Lucide.Pencil, t(if (editing) "lists.checklist.editDone" else "lists.checklist.edit"),
                { editing = !editing }, tint = if (editing) Sb.colors.accent else Sb.colors.text, iconSize = if (editing) 24.dp else 20.dp,
            )
        },
    ) {
        if (!editing && items.isNotEmpty()) item("summary", "summary") { Summary(model.progress, run, list.tone, bursts) { panel = RunPanel.Round } }
        if (editing) item("hint") { Text(t("lists.checklist.editHint"), Modifier.padding(4.dp), style = Sb.type.small, color = Sb.colors.muted) }
        if (items.isEmpty() && !editing) item("empty") { EmptyCard(t("lists.checklist.empty"), Modifier.padding(top = 8.dp)) }
        if (editing) {
            val rows = sections.flatMap { it.rows }.associate { it.item.id to it.item }
            for (section in sections) editSection(section, list, drag, rows)
        } else {
            for (section in sections) checkSection(section, list, titled && (section.group != null || sections.size > 1), waves[section.id] ?: 0)
            if (model.later.isNotEmpty()) {
                item("later", "fold") {
                    FoldHeader(t("lists.checklist.later"), model.later.sumOf { it.rows.size }, showLater, { showLater = !showLater }, Modifier.padding(top = 14.dp).animateItem())
                }
                if (showLater) for (section in model.later) checkSection(section, list, true, 0)
            }
        }
    }
    when (panel) {
        RunPanel.Round -> RunSheet(list, run) { panel = null }
        RunPanel.History -> HistorySheet(list) { panel = null }
        null -> Unit
    }
}

/** Notices when a section or everything of today got finished while looking at it. */
@Composable
private fun Celebrate(due: List<CheckSection>, progress: Progress, onSection: (String) -> Unit, onAll: () -> Unit) {
    val haptics = rememberHaptics()
    val before = remember { mutableStateMapOf<String, Boolean>() }
    var wasAll by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(due, progress) {
        val all = progress.isComplete && wasAll == false
        for (section in due) if (section.isComplete && before[section.id] == false) onSection(section.id)
        before.clear()
        before.putAll(due.associate { it.id to it.isComplete })
        wasAll = progress.isComplete
        if (all) {
            haptics.confirm()
            onAll()
        }
    }
}

@Composable
private fun Summary(progress: Progress, run: ListRun?, color: Color, bursts: Int, onOpen: () -> Unit) {
    val title = run?.title?.trim().orEmpty()
    val heading = if (progress.isComplete) t("lists.checklist.allDone") else title.ifEmpty { t("lists.checklist.today") }
    val detail = when {
        progress.total == 0 -> t("lists.checklist.nothingToday")
        progress.isComplete -> title.ifEmpty { t("lists.checklist.allDone.hint") }
        else -> t("lists.checklist.remaining", "count" to progress.total - progress.done)
    }
    Box(Modifier.padding(top = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RowPlace(true, true).shape()).background(Sb.colors.surface).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(progress.share, Modifier.size(84.dp), color, 8.dp)
                if (progress.isComplete) Icon(Lucide.Check, null, Modifier.size(34.dp), tint = color)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    RollingNumber(progress.done.toString(), style = Sb.type.heading)
                    Text("/${progress.total}", style = Sb.type.label, color = Sb.colors.muted)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(heading, style = Sb.type.heading, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(detail, style = Sb.type.text, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 10.dp)) {
                    SbButton(
                        t(if (run == null) "lists.checklist.run.new" else if (progress.isComplete) "lists.checklist.finish" else "lists.checklist.run.title"), onOpen,
                        kind = if (run != null && progress.isComplete) ButtonKind.Primary else ButtonKind.Default, compact = true,
                    )
                }
            }
        }
        DustBurst(bursts, color, Modifier.matchParentSize())
    }
}

private fun LazyListScope.checkSection(section: CheckSection, list: SList, titled: Boolean, wave: Int) {
    if (titled) item("head:${section.id}", "head") {
        val name = section.group?.name ?: t("lists.checklist.loose")
        val schedule = section.group?.schedule ?: Schedule.ALWAYS
        Row(
            Modifier.fillMaxWidth().animateItem().padding(top = 14.dp).heightIn(min = 40.dp).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val moment = t("lists.schedule.$schedule")
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f, fill = false).semantics { heading() }, style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (schedule != Schedule.ALWAYS && moment != name) Pill(moment)
            }
            if (section.due) {
                if (section.isComplete) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = list.tone)
                Text("${section.done}/${section.rows.size}", style = Sb.type.label, color = Sb.colors.muted)
            }
        }
    } else item("space:${section.id}") { Box(Modifier.size(12.dp)) }
    itemsIndexed(section.rows, key = { _, row -> row.item.id }, contentType = { _, _ -> "check" }) { index, row ->
        val here = LocalHere.current
        ListRow(
            row.item.title, RowPlace(index, section.rows.size), list.tone, { here.ui.item = row.item.id }, Modifier.animateItem(),
            check = if (section.due) RowCheck(row.checked, leaves = false) { here.actions.check(list.id, row.item.id, it, here.day) } else null,
            detail = row.item.note.trim().lineSequence().first(), muted = !section.due, maxLines = 4, wave = wave, turn = index,
        )
    }
}

private fun LazyListScope.editSection(section: CheckSection, list: SList, drag: DragList, all: Map<String, nl.sbase.lists.ListItem>) {
    val group = section.group
    item("edit:${section.id}", "edit") {
        val here = LocalHere.current
        Column(Modifier.fillMaxWidth().animateItem().padding(top = 18.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (group == null) Text(t("lists.checklist.loose"), Modifier.padding(horizontal = 4.dp), style = Sb.type.title)
            else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LineField(group.name, t("lists.groups.name"), { here.actions.patch(Entity.GROUPS, group.id, "name" to it) }, Modifier.weight(1f), max = Limits.NAME)
                    SbIconButton(Lucide.Trash2, t("lists.groups.delete", "name" to group.name), { here.actions.remove(Entity.GROUPS, group.id) }, tint = Sb.colors.muted, iconSize = 20.dp)
                }
                SchedulePicker(group.schedule, list.tone) { here.actions.patch(Entity.GROUPS, group.id, "schedule" to it) }
            }
        }
    }
    val rows = drag.order.rows(group?.id, all, section.rows.map { it.item })
    emptySection(group?.id, drag, rows.isEmpty())
    itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "editRow" }) { index, item ->
        val here = LocalHere.current
        ReorderableItem(drag.state, item.id) { lifted ->
            ListRow(
                item.title, RowPlace(index, rows.size), list.tone, { here.ui.item = item.id }, drag.handle(this, item.id), lifted = lifted, maxLines = 4,
                onDelete = { here.actions.remove(Entity.ITEMS, item.id) },
                trailing = { Icon(Lucide.GripVertical, null, drag.grip(this@ReorderableItem, item.id).padding(15.dp).size(18.dp), tint = Sb.colors.subtle) },
            )
        }
    }
    item("add:${section.id}", "add") {
        val here = LocalHere.current
        val name = group?.name ?: t("lists.checklist.loose")
        Box(Modifier.animateItem().padding(top = 8.dp)) {
            SbButton(t("lists.checklist.addTo", "name" to name), { here.ui.adding = AddRequest(list.id, group?.id) }, kind = ButtonKind.Ghost, icon = Lucide.Plus, compact = true)
        }
    }
}
