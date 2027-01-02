package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import kotlin.Int
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.tap
import nl.sbase.workout.ExerciseRecord
import nl.sbase.workout.TemplateItem
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.daysAgo
import nl.sbase.workout.historyDate
import nl.sbase.workout.parts
import nl.sbase.workout.splitMuscleGroups

@Composable
fun WorkoutsTab(padding: PaddingValues, starter: WorkoutStarter) {
    val templates by rememberDoc(WorkoutDocs.templates)
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val records by rememberDoc(WorkoutDocs.records)
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    var ordering by rememberSaveable { mutableStateOf(false) }
    var dragging by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    val running = sessions.data.orEmpty().filter { it.isActive }
    val finished = sessions.data.orEmpty().filter { !it.isActive }
    val order = { list: List<TemplateItem> -> actions.submit(WorkoutChanges.orderTemplates(list.map { it.templateId })) }

    PullRefresh(templates.refreshing || sessions.refreshing, { actions.refresh(WorkoutDocs.templates, WorkoutDocs.sessions, WorkoutDocs.records) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(templates, { actions.refresh(WorkoutDocs.templates) }, skeleton = { CardSkeleton() }) { list ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (running.size > 1) item("many") {
                    Text(
                        t("You have {count} running workouts. Finish or cancel the ones you no longer need.", "count" to running.size),
                        style = css(14), color = Sb.colors.muted,
                    )
                }
                items(running, { "run${it.sessionId}" }) { RunningWorkoutCard(it, Modifier.animateItem()) }
                item("quick") { QuickStart(starter, Modifier.padding(top = if (running.isEmpty()) 8.dp else 20.dp, bottom = 20.dp)) }
                item("templates") {
                    SectionHeading(t("Templates"), Modifier.padding(bottom = 4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            val muted = Sb.colors.muted
                            if (list.size > 1) SbIconButton(
                                if (ordering) Lucide.Check else Lucide.ArrowUpDown, t(if (ordering) "Done" else "Reorder"), { ordering = !ordering },
                                tint = if (ordering) Tw.zinc950 else muted, fill = if (ordering) Sb.colors.accent else Soft, iconSize = 20.dp,
                            )
                            SbIconButton(Lucide.Download, t("Import Template"), { importing = true }, tint = muted, fill = Soft, size = 44.dp, iconSize = 20.dp)
                            SbIconButton(Lucide.Plus, t("New Template"), { navigate("/workouts/new") }, tint = Sb.colors.accent, fill = Soft, size = 44.dp, iconSize = 20.dp)
                        }
                    }
                }
                if (list.isEmpty()) item("none") {
                    Column(
                        Modifier.fillMaxWidth().clip(CardShape).background(Sb.colors.surface).padding(vertical = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(t("No templates yet."), style = css(14), color = Sb.colors.muted)
                        PillButton(t("Create your first template"), { navigate("/workouts/new") }, style = css(14, 500), ink = Tw.zinc950)
                    }
                }
                itemsIndexed(list, { _, it -> "tpl${it.templateId}" }) { index, template ->
                    TemplateRow(template, { navigate("/workouts/t/${template.templateId}") }, { dragging = true }.takeIf { list.size > 1 }, Modifier.animateItem()) {
                        if (ordering) OrderButtons(index, list.size) { step -> order(list.toMutableList().apply { add(index + step, removeAt(index)) }) }
                        else if (starter.busy == template.templateId) Box(Modifier.size(48.dp).background(Soft, androidx.compose.foundation.shape.CircleShape), Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
                        } else Box(contentAlignment = Alignment.Center) {
                            SbIconButton(
                                PlayFilled, "${t("Start workout")}: ${template.name}", { starter.start(template.templateId) }, tint = Sb.colors.accent, fill = Soft, iconSize = 16.dp,
                            )
                        }
                    }
                }
                item("last") {
                    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeading(t("Last workout")) {
                            if (finished.isNotEmpty()) Text(t("{count} workouts", "count" to finished.size), style = css(12), color = Sb.colors.muted)
                        }
                        val last = finished.maxByOrNull { it.completedAt.orEmpty() }
                        if (last != null) SummaryCard(last, daysAgo(Dates.day(last.completedAt)))
                        else RoundCard(ring = null, padding = PaddingValues(20.dp)) { Text(t("No workouts yet. Start your first one."), style = css(14), color = Sb.colors.muted) }
                    }
                }
                val top = records.data.orEmpty()
                if (top.isNotEmpty()) item("records") {
                    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeading(t("Personal records"))
                        for (pair in top.chunked(2)) Columns {
                            for (record in pair) RecordTile(record, Modifier.weight(1f))
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    if (importing) ImportSheet { importing = false }
    if (dragging) DragSheet(
        t("workout.app.order"), templates.data.orEmpty().map { Triple("${it.templateId}", it.name, exerciseCount(it.exerciseCount)) }, { dragging = false },
    ) { ids -> actions.submit(WorkoutChanges.orderTemplates(ids.map { it.toLong() })) }
}

fun exerciseCount(count: Int) = "$count ${t(if (count == 1) "exercise" else "exercises")}"

/** `templateMeta` of the web app: how long, and what for. */
internal fun templateMeta(template: TemplateItem): String = listOfNotNull(
    template.estimatedTime?.takeIf { it > 0 }?.let { "$it ${t("min")}" },
    splitMuscleGroups(template.targetMuscleGroups).joinToString(" & ").ifEmpty { exerciseCount(template.exerciseCount) },
).joinToString(" • ")

@Composable
private fun TemplateRow(template: TemplateItem, onOpen: () -> Unit, onHold: (() -> Unit)?, modifier: Modifier, trailing: @Composable () -> Unit) = Row(
    modifier.fillMaxWidth().tap(shape = CardShape, scale = 0.985f, onLongPress = onHold, onTap = onOpen).background(Sb.colors.surface).padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    WorkoutBadge(template.shownIcon)
    Column(Modifier.weight(1f)) {
        Text(template.name, style = css(16, 500), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Gap(2.dp)
        Text(templateMeta(template), style = css(12), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    trailing()
}

@Composable
private fun OrderButtons(index: Int, count: Int, onMove: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    SbIconButton(Lucide.ChevronUp, t("Move Up"), { onMove(-1) }, tint = Sb.colors.muted, fill = Soft, enabled = index > 0, size = 44.dp, iconSize = 20.dp)
    SbIconButton(Lucide.ChevronDown, t("Move Down"), { onMove(1) }, tint = Sb.colors.muted, fill = Soft, enabled = index < count - 1, size = 44.dp, iconSize = 20.dp)
}

@Composable
private fun RecordTile(record: ExerciseRecord, modifier: Modifier) {
    val navigate = LocalNavigate.current
    val (value, unit, detail) = record.parts()
    Column(
        modifier.fillMaxHeight().tap(shape = CardShape, scale = 0.985f) { navigate("/workouts/exercises/${android.net.Uri.encode(record.exerciseName)}") }
            .background(Sb.colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(record.exerciseName, Modifier.padding(bottom = 12.dp), style = css(14, 500), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(value, Modifier.alignByBaseline(), style = css(24, 500, tabular = true, height = 30), maxLines = 1)
                if (unit != null) Text(unit, Modifier.alignByBaseline(), style = css(12, 600), color = Sb.colors.muted, maxLines = 1)
                if (detail != null) Text(detail, Modifier.alignByBaseline(), style = css(14, tabular = true), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(historyDate(record.startedAt), style = css(12), color = Sb.colors.muted)
        }
    }
}
