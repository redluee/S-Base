package nl.sbase.lists.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Share2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.lists.Entity
import nl.sbase.lists.Limits
import nl.sbase.lists.ListRun
import nl.sbase.lists.SList
import nl.sbase.lists.Schedule
import nl.sbase.lists.runAsText
import nl.sbase.lists.runDate
import nl.sbase.lists.scoreOf

@Composable
fun SchedulePicker(value: String, color: Color, onPick: (String) -> Unit) {
    LazyRow(
        Modifier.semantics { contentDescription = t("lists.schedule.label") }, rememberLazyListState((Schedule.all.indexOf(value) - 1).coerceAtLeast(0)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Schedule.all, key = { it }) { schedule -> SbChip(t("lists.schedule.$schedule"), value == schedule, { if (value != schedule) onPick(schedule) }, color = color) }
    }
}

/** The round that is going on, or the start of a new one. */
@Composable
fun RunSheet(list: SList, run: ListRun?, onClose: () -> Unit) {
    SbSheet(onClose, title = t(if (run == null) "lists.checklist.run.new" else "lists.checklist.run.title")) { close ->
        if (run == null) NewRun(list, close) else CurrentRun(list, run, close)
    }
}

@Composable
private fun NewRun(list: SList, close: () -> Unit) {
    val actions = LocalHere.current.actions
    var title by rememberSaveable { mutableStateOf("") }
    val start = {
        actions.startRun(list.id, title)
        close()
    }
    SbField(
        title, { title = it.take(120) }, t("lists.checklist.run.name"), placeholder = t("lists.checklist.run.namePlaceholder"),
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { start() }),
    )
    SbButton(t("lists.checklist.start"), start, Modifier.fillMaxWidth(), ButtonKind.Primary)
}

@Composable
private fun CurrentRun(list: SList, run: ListRun, close: () -> Unit) {
    val actions = LocalHere.current.actions
    val focus = LocalFocusManager.current
    LineField(
        run.title.orEmpty(), t("lists.checklist.run.name"), { actions.patch(Entity.RUNS, run.id, "title" to it.ifEmpty { null }) },
        max = 120, placeholder = t("lists.checklist.run.namePlaceholder"), mayBeEmpty = true,
    )
    val save = { text: String -> if (text != run.note) actions.patch(Entity.RUNS, run.id, "note" to text) }
    val draft = rememberDraft(run.note, save = save)
    SbField(
        draft.text, { draft.text = it.take(Limits.NOTE) }, t("lists.checklist.run.note"), Modifier.saves(draft, save),
        placeholder = t("lists.checklist.run.notePlaceholder"), singleLine = false, minLines = 3,
        keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("lists.checklist.newRun"), {
            focus.clearFocus()
            actions.newRun(list.id)
            close()
        }, Modifier.weight(1f), icon = Lucide.RefreshCw, compact = true)
        SbButton(t("lists.checklist.finish"), {
            focus.clearFocus()
            actions.finishRun(run.id)
            close()
        }, Modifier.weight(1f), ButtonKind.Primary, Lucide.Check, compact = true)
    }
}

@Composable
fun HistorySheet(list: SList, onClose: () -> Unit) {
    val runs = LocalHere.current.index.finishedRuns(list.id)
    SbSheet(onClose, title = t("lists.checklist.history")) { RunHistory(runs, list.tone) }
}

@Composable
fun RunHistory(runs: List<ListRun>, color: Color) {
    if (runs.isEmpty()) return Text(t("lists.checklist.history.empty"), style = Sb.type.text, color = Sb.colors.muted)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { for (run in runs) PastRun(run, color) }
}

@Composable
private fun PastRun(run: ListRun, color: Color) {
    val core = LocalCore.current
    val context = LocalContext.current
    val copy = rememberCopy()
    var open by rememberSaveable(run.id) { mutableStateOf(false) }
    val score = remember(run.snapshot) { scoreOf(run.snapshot) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "run")
    val text = { runAsText(run, t("lists.checklist.untitled"), t("lists.checklist.progress", "done" to score.done, "total" to score.total), t("lists.checklist.run.note")) }
    Inset(padding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        SbRow(run.title?.trim().orEmpty().ifEmpty { t("lists.checklist.untitled") }, detail = runDate(run), onClick = { open = !open }, trailing = {
            Text("${score.done}/${score.total}", style = Sb.type.title, color = color)
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        })
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (run.note.isNotBlank()) Text(run.note.trim(), style = Sb.type.text)
                for (group in run.snapshot.orEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(group.name ?: t("lists.checklist.loose"), style = Sb.type.label, color = Sb.colors.muted)
                    for (item in group.items) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            if (item.checked) Lucide.Check else Lucide.Minus, t("lists.checklist.history." + if (item.checked) "checked" else "unchecked"),
                            Modifier.padding(top = 2.dp).size(16.dp), tint = if (item.checked) color else Sb.colors.subtle,
                        )
                        Text(
                            item.title, style = Sb.type.text, color = if (item.checked) Sb.colors.text else Sb.colors.muted,
                            textDecoration = if (item.checked) null else TextDecoration.LineThrough,
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SbButton(t("lists.checklist.copy"), { copy(text()) }, kind = ButtonKind.Outline, icon = Lucide.Copy, compact = true)
                    SbButton(t("app.share"), { core.files.shareText(context, text()) }, kind = ButtonKind.Outline, icon = Lucide.Share2, compact = true)
                }
            }
        }
    }
}
