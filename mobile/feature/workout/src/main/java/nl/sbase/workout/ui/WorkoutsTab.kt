package nl.sbase.workout.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Trophy
import com.composables.icons.lucide.Upload
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.workout.ExerciseRecord
import nl.sbase.workout.SessionItem
import nl.sbase.workout.TemplateItem
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.clock
import nl.sbase.workout.daysAgo
import nl.sbase.workout.historyDate
import nl.sbase.workout.parts

@Composable
fun WorkoutsTab(padding: PaddingValues, starter: WorkoutStarter, onTab: (WorkoutTab) -> Unit) {
    val templates by rememberDoc(WorkoutDocs.templates)
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val records by rememberDoc(WorkoutDocs.records)
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    var ordering by rememberSaveable { mutableStateOf(false) }
    var importing by rememberSaveable { mutableStateOf(false) }
    val running = sessions.data.orEmpty().filter { it.isActive }
    val finished = sessions.data.orEmpty().filter { !it.isActive }

    PullRefresh(templates.refreshing || sessions.refreshing, { actions.refresh(WorkoutDocs.templates, WorkoutDocs.sessions, WorkoutDocs.records) }, Modifier.widthIn(max = 720.dp)) {
        Loaded(templates, { actions.refresh(WorkoutDocs.templates) }) { list ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (running.size > 1) item("many") {
                    Text(
                        t("You have {count} running workouts. Finish or cancel the ones you no longer need.", "count" to running.size),
                        style = Sb.type.small, color = Sb.colors.muted,
                    )
                }
                items(running, { "run${it.sessionId}" }) { RunningCard(it, Modifier.animateItem()) }
                item("templates") {
                    SectionTitle(t("Templates"), Modifier.padding(top = 4.dp)) {
                        Row {
                            if (list.size > 1) SbIconButton(Lucide.ArrowUpDown, t("workout.app.order"), { ordering = true }, tint = Sb.colors.muted)
                            SbIconButton(Lucide.Upload, t("Import Template"), { importing = true }, tint = Sb.colors.muted)
                            SbIconButton(Lucide.Plus, t("New Template"), { navigate("/workouts/new") }, tint = Sb.colors.accent)
                        }
                    }
                }
                if (list.isEmpty()) item("none") {
                    EmptyState(t("workout.app.noTemplates"), text = t("workout.app.noTemplatesText"), icon = Lucide.Dumbbell) {
                        SbButton(t("New Template"), { navigate("/workouts/new") }, kind = ButtonKind.Primary, icon = Lucide.Plus)
                    }
                }
                items(list, { "tpl${it.templateId}" }) { template ->
                    TemplateRow(template, starter.busy == template.templateId, { navigate("/workouts/t/${template.templateId}") }, Modifier.animateItem()) {
                        starter.start(template.templateId)
                    }
                }
                item("last") {
                    Column(Modifier.padding(top = 10.dp)) {
                        SectionTitle(t("Last workout")) {
                            if (finished.isNotEmpty()) SbButton(
                                t("{count} workouts", "count" to finished.size), { onTab(WorkoutTab.History) }, kind = ButtonKind.Ghost, compact = true,
                            )
                        }
                        val last = finished.maxByOrNull { it.completedAt.orEmpty() }
                        if (last != null) SummaryCard(last, daysAgo(Dates.day(last.completedAt)))
                        else SbCard { Text(t("No workouts yet. Start your first one."), style = Sb.type.small, color = Sb.colors.muted) }
                    }
                }
                val top = records.data.orEmpty()
                if (top.isNotEmpty()) item("records") {
                    Column(Modifier.padding(top = 10.dp)) {
                        SectionTitle(t("workout.app.topRecords"))
                        SbCard(padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) { for (record in top) RecordLine(record) }
                    }
                }
            }
        }
    }
    if (importing) ImportSheet { importing = false }
    if (ordering) DragSheet(
        t("workout.app.order"), templates.data.orEmpty().map { Triple("${it.templateId}", it.name, exerciseCount(it.exerciseCount)) }, { ordering = false },
    ) { ids -> actions.submit(WorkoutChanges.orderTemplates(ids.map { it.toLong() })) }
}

fun exerciseCount(count: Int) = "$count ${t(if (count == 1) "exercise" else "exercises")}"

@Composable
private fun TemplateRow(template: TemplateItem, busy: Boolean, onOpen: () -> Unit, modifier: Modifier, onStart: () -> Unit) =
    SbCard(modifier, onClick = onOpen, padding = PaddingValues(start = 14.dp, top = 12.dp, end = 10.dp, bottom = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkoutBadge(template.shownIcon)
            Column(Modifier.weight(1f)) {
                Text(template.name, style = Sb.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        exerciseCount(template.exerciseCount), template.estimatedTime?.takeIf { it > 0 }?.let { "$it min" },
                        template.targetMuscleGroups?.ifBlank { null },
                    ).joinToString(" · "),
                    style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (busy) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
            else SbIconButton(Lucide.Play, "${t("Start workout")}: ${template.name}", onStart, tint = Sb.colors.onAccent, fill = Sb.colors.accent, iconSize = 20.dp)
        }
    }

/** A workout that is still open. Also for the dashboard. */
@Composable
fun RunningCard(session: SessionItem, modifier: Modifier = Modifier) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val paused = session.pausedAt != null
    val now = rememberNow(!paused, remember(session) { System.currentTimeMillis() - session.activeSeconds() * 1000 })
    val path = "/workouts/session/${session.sessionId}"
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    SbCard(modifier.border(1.dp, Sb.colors.accent.copy(alpha = 0.4f), shape), onClick = { navigate(path) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkoutBadge(session.shownIcon)
            Column(Modifier.weight(1f)) {
                Text(t(if (paused) "Workout gepauzeerd" else "Lopende workout"), style = Sb.type.small, color = Sb.colors.accent)
                Text(session.name ?: t("Workout Session"), style = Sb.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                clock(session.activeSeconds(java.time.Instant.ofEpochMilli(now))), style = Sb.type.number,
                color = if (paused) Sb.colors.muted else Sb.colors.accent,
            )
            OverflowMenu(
                listOf(
                    MenuItem(t("Finish"), Lucide.Flag) { navigate("$path?afronden=1") },
                    MenuItem(t("Discard Workout"), Lucide.Trash2, danger = true) {
                        confirm(t("Discard Workout"), t("Are you sure you want to delete this active workout session? This cannot be undone."), t("Delete")) {
                            actions.submit(WorkoutChanges.deleteSession(session.sessionId, session.name))
                        }
                    },
                ),
            )
        }
        if (session.totalSetsCount > 0) ProgressBar(session.completedSetsCount.toFloat() / session.totalSetsCount, Modifier.padding(top = 14.dp).fillMaxWidth().height(5.dp))
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${session.completedSetsCount} / ${session.totalSetsCount} ${t("sets voltooid")}", style = Sb.type.small, color = Sb.colors.text)
                Text("${t("Gestart om")} ${Dates.moment(session.startedAt)?.let(Dates::time).orEmpty()}", style = Sb.type.small, color = Sb.colors.muted)
            }
            SbButton(t(if (paused) "Resume" else "workout.app.continue"), { navigate(path) }, kind = ButtonKind.Primary, icon = Lucide.Play, compact = true)
        }
    }
}

@Composable
private fun RecordLine(record: ExerciseRecord) {
    val navigate = LocalNavigate.current
    val (value, unit, detail) = record.parts()
    SbRow(
        record.exerciseName, detail = listOfNotNull(detail, historyDate(record.startedAt).ifEmpty { null }).joinToString(" · "),
        onClick = { navigate("/workouts/exercises/${android.net.Uri.encode(record.exerciseName)}") },
        leading = { Icon(Lucide.Trophy, null, Modifier.size(20.dp), tint = WorkoutColor) },
        trailing = { Pill(listOfNotNull(value, unit).joinToString(" "), color = Sb.colors.text) },
    )
}
