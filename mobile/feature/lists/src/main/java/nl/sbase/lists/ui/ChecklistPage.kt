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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.GripVertical
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.lists.CheckSection
import nl.sbase.lists.Entity
import nl.sbase.lists.Limits
import nl.sbase.lists.ListItem
import nl.sbase.lists.ListRun
import nl.sbase.lists.Progress
import nl.sbase.lists.SList
import nl.sbase.lists.Schedule
import nl.sbase.lists.buildChecklist
import nl.sbase.lists.fold

private enum class RunPanel { Round, History }

@Composable
internal fun ChecklistPage(list: SList) {
    val here = LocalHere.current
    val groups = here.index.groupsOf(list.id)
    val items = here.index.itemsOf(list.id)
    val run = here.index.openRun(list.id)
    var editing by rememberSaveable { mutableStateOf(false) }
    var showLater by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<RunPanel?>(null) }
    val model = remember(groups, items, run, here.day, editing) { buildChecklist(groups, items, run?.checks.orEmpty(), here.day, editing) }
    val sections = if (editing) (model.due + model.later).sortedBy { it.group?.position ?: Double.NEGATIVE_INFINITY } else model.due
    val waves = remember { CardWaves() }
    val scroll = rememberLazyListState()
    Celebrate(model.due, model.progress, scroll, waves, list.tone)
    val drag = rememberDragList(scroll, remember(sections) { sections.flatMap { s -> s.rows.map { Placed(it.item.id, s.group?.id) } } }, crossing = true) { id, section, after, before ->
        here.actions.moveItem(id, section, sectioned = true, after, before)
    }
    val titled = groups.isNotEmpty() || model.later.isNotEmpty()
    ListFrame(
        list, state = scroll, waves = waves,
        actions = {
            SbIconButton(Lucide.History, t("lists.checklist.history"), { panel = RunPanel.History }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            SbIconButton(
                if (editing) Lucide.Check else Lucide.Pencil, t(if (editing) "lists.checklist.editDone" else "lists.checklist.edit"),
                { editing = !editing }, tint = if (editing) Sb.colors.accent else Sb.colors.muted, size = 44.dp, iconSize = if (editing) 20.dp else 18.dp,
            )
        },
    ) {
        gap("top", 16.dp)
        if (editing) {
            item("hint", "hint") { Text(t("lists.checklist.editHint"), Modifier.padding(horizontal = 4.dp), style = Sb.type.text, color = Sb.colors.muted) }
            val rows = sections.flatMap { it.rows }.associate { it.item.id to it.item }
            for (section in sections) editSection(section, list, drag, rows)
            return@ListFrame
        }
        if (items.isNotEmpty()) item("summary", CardPart("summary", "summary", isFirst = true, isLast = true)) { Summary(model.progress, run, list.tone) { panel = RunPanel.Round } }
        else item("empty", CardPart("empty", "empty", isFirst = true, isLast = true)) {
            Text(t("lists.checklist.empty"), Modifier.fillMaxWidth().padding(24.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
        }
        for (section in sections) checkSection(section, list, titled && (section.group != null || sections.size > 1))
        if (model.later.isNotEmpty()) {
            gap("later", 12.dp)
            item("later", "fold") {
                FoldHeader(
                    t("lists.checklist.later"), showLater, { showLater = !showLater }, Modifier.fillMaxWidth().padding(horizontal = 8.dp), model.later.sumOf { it.rows.size },
                )
            }
            if (showLater) for (section in model.later) checkSection(section, list, true)
        }
    }
    when (panel) {
        RunPanel.Round -> RunSheet(list, run) { panel = null }
        RunPanel.History -> HistorySheet(list) { panel = null }
        null -> Unit
    }
}

/** A wave over a section that got finished, and dust over every card when that was the last one of today. */
@Composable
private fun Celebrate(due: List<CheckSection>, progress: Progress, list: LazyListState, waves: CardWaves, color: Color) {
    val haptics = rememberHaptics()
    val here = LocalHere.current
    val calm = Sb.reducedMotion
    val side = with(LocalDensity.current) { 16.dp.toPx() }
    val scope = rememberCoroutineScope()
    val before = remember { HashMap<String, Boolean>() }
    var wasAll by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(due, progress) {
        val all = progress.isComplete && wasAll == false
        val finished = due.filter { it.isComplete && before[it.id] == false }
        before.clear()
        before.putAll(due.associate { it.id to it.isComplete })
        wasAll = progress.isComplete
        if (!all) finished.forEach { scope.launch { waves.play(it.id) } }
        else {
            haptics.confirm()
            val page = here.ui.page
            if (!calm) for ((top, bottom) in cardRects(list.layoutInfo, 0).values) {
                here.ui.bursts.add(Rect(page.left + side, page.top + top, page.right - side, page.top + bottom), color)
            }
        }
    }
}

@Composable
private fun Summary(progress: Progress, run: ListRun?, color: Color, onOpen: () -> Unit) {
    val title = run?.title?.trim().orEmpty()
    val complete = progress.isComplete
    val heading = if (complete) t("lists.checklist.allDone") else title.ifEmpty { t("lists.checklist.today") }
    val detail = when {
        progress.total == 0 -> t("lists.checklist.nothingToday")
        complete -> title.ifEmpty { t("lists.checklist.allDone.hint") }
        else -> t("lists.checklist.remaining", "count" to progress.total - progress.done)
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        ScoreRing(progress, color, 84.dp, 6.3.dp) {
            if (complete) Icon(BoldCheck, null, Modifier.size(32.dp).enter(CheckPop), tint = color)
            else Row(Modifier.clearAndSetSemantics { }) {
                Text(progress.done.toString(), Modifier.alignByBaseline(), style = Sb.type.title.copy(fontSize = 18.sp, lineHeight = 28.sp, fontFeatureSettings = "tnum"))
                Text("/${progress.total}", Modifier.alignByBaseline(), style = Sb.type.text.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = Sb.colors.muted)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(heading, style = Sb.type.title.copy(fontSize = 16.sp, lineHeight = 24.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = Sb.type.text, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Pill(t(if (run == null) "lists.checklist.run.new" else "lists.checklist.finish"), onOpen, fill = color.takeIf { run != null && complete })
        }
    }
}

private val CheckPop = Entrance(320, Motion.EaseOut, scaleX = 0.5f, scaleY = 0.5f)
private fun LazyListScope.checkSection(section: CheckSection, list: SList, titled: Boolean) {
    gap(section.id, 12.dp)
    val last = section.rows.lastIndex
    if (titled) item("head:${section.id}", CardPart(section.id, "head", isFirst = true, isLast = false)) {
        val name = section.group?.name ?: t("lists.checklist.loose")
        val schedule = section.group?.schedule ?: Schedule.ALWAYS
        val moment = t("lists.schedule.$schedule")
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp).heightIn(min = 44.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name, Modifier.weight(1f, fill = false).semantics { heading() }, style = Sb.type.title.copy(fontSize = 15.sp, lineHeight = 22.5.sp), maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (schedule != Schedule.ALWAYS && moment != name) Text(
                    moment, Modifier.background(Sb.colors.text.copy(alpha = 0.06f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp), style = Sb.type.tiny, color = Sb.colors.muted, maxLines = 1,
                )
            }
            if (section.due) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (section.isComplete) Icon(BoldCheck, null, Modifier.size(16.dp), tint = list.tone)
                Text("${section.done}/${section.rows.size}", style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
            }
        }
    }
    itemsIndexed(section.rows, { _, row -> row.item.id }, { index, _ -> CardPart(section.id, "check", !titled && index == 0, index == last) }) { index, row ->
        val here = LocalHere.current
        val struck = row.checked && section.due
        ListRow(
            row.item.id, row.item.title, list.tone, CardPart(section.id, "check", !titled && index == 0, index == last), { here.ui.item = row.item.id },
            check = if (section.due) RowCheck(row.checked, leaves = false) { here.actions.check(list.id, row.item.id, it, here.day) } else null,
            line = if (index == 0) null else 12.dp, leading = if (section.due) null else ({ Gap(20.dp) }),
        ) {
            RowText(row.item.title, row.item.note.trim().lineSequence().first(), struck, if (struck) Sb.colors.text.copy(alpha = 0.3f) else null, maxLines = 6)
        }
    }
}

private fun LazyListScope.editSection(section: CheckSection, list: SList, drag: DragList, all: Map<String, ListItem>) {
    val group = section.group
    gap(section.id, 12.dp)
    item("edit:${section.id}", CardPart(section.id, "edit", isFirst = true, isLast = false)) {
        val here = LocalHere.current
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp)) {
            if (group == null) Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) {
                Text(t("lists.checklist.loose"), Modifier.semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    LineField(
                        group.name, t("lists.groups.name"), { here.actions.patch(Entity.GROUPS, group.id, "name" to it) }, Modifier.weight(1f), Limits.NAME,
                        style = FieldText.copy(fontWeight = FontWeight.Medium), fill = 0f, inset = 8.dp,
                    )
                    SbIconButton(
                        Lucide.Trash2, t("lists.groups.delete", "name" to group.name), { here.actions.remove(Entity.GROUPS, group.id) }, tint = Sb.colors.muted, size = 44.dp, iconSize = 16.dp,
                    )
                }
                SchedulePicker(group.schedule, Modifier.padding(horizontal = 4.dp)) { here.actions.patch(Entity.GROUPS, group.id, "schedule" to it) }
            }
        }
    }
    val rows = drag.order.rows(group?.id, all, section.rows.map { it.item })
    if (rows.isEmpty()) emptySection(group?.id, drag, CardPart(section.id, "none", isFirst = false, isLast = false))
    itemsIndexed(rows, { _, item -> item.id }, { _, _ -> CardPart(section.id, "editRow", isFirst = false, isLast = false) }) { index, item ->
        val here = LocalHere.current
        DragRow(drag, item.id) { lifted ->
            val scope = this
            ListRow(
                item.id, item.title, list.tone, CardPart(section.id, "editRow", isFirst = false, isLast = false), { here.ui.item = item.id }, drag.handle(this, item.id),
                onDelete = { here.actions.remove(Entity.ITEMS, item.id) }, line = if (index == 0) null else 12.dp, lifted = lifted,
                leading = {
                    Box(drag.grip(scope, item.id).size(24.dp, 44.dp).padding(start = 8.dp), contentAlignment = Alignment.Center) {
                        Icon(Lucide.GripVertical, null, Modifier.size(16.dp), tint = Sb.colors.muted.copy(alpha = 0.6f))
                    }
                },
            ) { RowText(item.title, item.note.trim().lineSequence().first(), maxLines = 6) }
        }
    }
    item("add:${section.id}", CardPart(section.id, "add", isFirst = false, isLast = true)) {
        val here = LocalHere.current
        val name = group?.name ?: t("lists.checklist.loose")
        val anchor = rememberOriginAnchor()
        Pill(
            t("lists.checklist.addTo", "name" to name), { here.ui.add(AddRequest(list.id, group?.id), anchor.take(22.dp)) },
            Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp).anchor(anchor), Lucide.Plus,
        )
    }
}
