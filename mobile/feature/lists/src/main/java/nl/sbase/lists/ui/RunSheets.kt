package nl.sbase.lists.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.tap
import nl.sbase.lists.Entity
import nl.sbase.lists.Limits
import nl.sbase.lists.ListRun
import nl.sbase.lists.SList
import nl.sbase.lists.Schedule
import nl.sbase.lists.runAsText
import nl.sbase.lists.runDate
import nl.sbase.lists.scoreOf

/** `shared/schedule-picker.tsx` */
@Composable
internal fun SchedulePicker(value: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    Row(
        modifier.fillMaxWidth().semantics { contentDescription = t("lists.schedule.label") }.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) { for (schedule in Schedule.all) Chip(t("lists.schedule.$schedule"), value == schedule, { if (value != schedule) onPick(schedule) }) }
}

/** The round that is going on, or the start of a new one. `checklist/run-sheet.tsx` */
@Composable
internal fun RunSheet(list: SList, run: ListRun?, onClose: () -> Unit) {
    SbSheet(onClose) { close -> SheetBody { RunForm(list, run, close) } }
}

@Composable
internal fun ColumnScope.RunForm(list: SList, run: ListRun?, close: () -> Unit) {
    val actions = LocalHere.current.actions
    val focus = LocalFocusManager.current
    SheetHeading(t(if (run == null) "lists.checklist.run.new" else "lists.checklist.run.title"))
    val name = t("lists.checklist.run.name")
    if (run == null) {
        var title by rememberSaveable { mutableStateOf("") }
        val start = {
            actions.startRun(list.id, title)
            close()
        }
        Labelled(name) { PlainField(title, { title = it.take(120) }, name, Modifier.fillMaxWidth(), t("lists.checklist.run.namePlaceholder"), height = 48.dp, radius = 14.dp, onDone = start) }
        Pill(t("lists.checklist.start"), start, Modifier.padding(top = 4.dp), fill = list.tone)
        return
    }
    Labelled(name) {
        LineField(
            run.title.orEmpty(), name, { actions.patch(Entity.RUNS, run.id, "title" to it.ifEmpty { null }) }, Modifier.fillMaxWidth(), 120, t("lists.checklist.run.namePlaceholder"),
            mayBeEmpty = true, height = 48.dp, radius = 14.dp,
        )
    }
    val save = { text: String -> if (text != run.note) actions.patch(Entity.RUNS, run.id, "note" to text) }
    val draft = rememberDraft(run.note, save = save)
    val note = t("lists.checklist.run.note")
    Labelled(note) {
        PlainField(
            draft.text, { draft.text = it.take(Limits.NOTE) }, note, Modifier.fillMaxWidth().saves(draft, save), t("lists.checklist.run.notePlaceholder"),
            Sb.type.text.copy(lineHeight = 1.625.em, color = Sb.colors.text), 96.dp, 14.dp, maxLines = Int.MAX_VALUE, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
    }
    FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(t("lists.checklist.finish"), {
            focus.clearFocus()
            actions.finishRun(run.id)
            close()
        }, fill = list.tone)
        Pill(t("lists.checklist.newRun"), {
            focus.clearFocus()
            actions.newRun(list.id)
            close()
        })
    }
}

@Composable
private fun Labelled(label: String, field: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    FieldLabel(label, Modifier.padding(horizontal = 4.dp))
    field()
}

/** `checklist/history-sheet.tsx` */
@Composable
internal fun HistorySheet(list: SList, onClose: () -> Unit) {
    val runs = LocalHere.current.index.finishedRuns(list.id)
    SbSheet(onClose) {
        SheetBody {
            SheetHeading(t("lists.checklist.history"))
            RunHistory(runs, list.tone)
        }
    }
}

@Composable
internal fun RunHistory(runs: List<ListRun>, color: Color) {
    if (runs.isEmpty()) return Text(t("lists.checklist.history.empty"), Modifier.padding(horizontal = 4.dp, vertical = 12.dp), style = Sb.type.text, color = Sb.colors.muted)
    Column(Modifier.listCard()) { runs.forEachIndexed { index, run -> key(run.id) { PastRun(run, color, if (index > 0) Modifier.lineAbove(0.dp) else Modifier) } } }
}

@Composable
private fun PastRun(run: ListRun, color: Color, modifier: Modifier) {
    val core = LocalCore.current
    val context = LocalContext.current
    val copy = rememberCopy()
    var open by rememberSaveable(run.id) { mutableStateOf(false) }
    val score = remember(run.snapshot) { scoreOf(run.snapshot) }
    val turn by animateFloatAsState(if (open) 180f else 0f, if (Sb.reducedMotion) snap() else tween(200, easing = Motion.InOut), label = "run")
    val text = { runAsText(run, t("lists.checklist.untitled"), t("lists.checklist.progress", "done" to score.done, "total" to score.total), t("lists.checklist.run.note")) }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().tap(scale = 1f) { open = !open }.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(run.title?.trim().orEmpty().ifEmpty { t("lists.checklist.untitled") }, style = RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(runDate(run), style = Sb.type.small, color = Sb.colors.muted)
            }
            Text("${score.done}/${score.total}", style = Sb.type.text.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), color = color)
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        }
        if (open) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (run.note.isNotBlank()) Text(run.note.trim(), Modifier.padding(horizontal = 4.dp), style = Sb.type.text, color = Sb.colors.text.copy(alpha = 0.9f))
            for (group in run.snapshot.orEmpty()) Column {
                FieldLabel(group.name ?: t("lists.checklist.loose"), Modifier.padding(4.dp), strong = true)
                for (item in group.items) Row(Modifier.heightIn(min = 32.dp).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val said = t("lists.checklist.history." + if (item.checked) "checked" else "unchecked")
                    val ink = if (item.checked) Sb.colors.text else Sb.colors.muted
                    Text(
                        if (item.checked) "✓" else "–", Modifier.width(16.dp).semantics { contentDescription = said }, style = Sb.type.text,
                        color = if (item.checked) color else ink, textAlign = TextAlign.Center,
                    )
                    Text(item.title, style = Sb.type.text, color = ink, textDecoration = if (item.checked) null else TextDecoration.LineThrough)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CopyButton(t("lists.checklist.copyRun"), t("lists.checklist.copy")) { copy(text()) }
                HeaderButton(t("app.share"), { core.files.shareText(context, text()) }, icon = Lucide.Share2)
            }
        }
    }
}
