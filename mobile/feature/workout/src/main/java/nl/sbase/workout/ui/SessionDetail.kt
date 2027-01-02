package nl.sbase.workout.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CopyPlus
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Trophy
import com.composables.icons.lucide.Upload
import kotlin.Long
import kotlin.String
import kotlin.Unit
import kotlin.collections.List
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.PersonalRecord
import nl.sbase.workout.Session
import nl.sbase.workout.SessionExercise
import nl.sbase.workout.SessionSet
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.Workouts
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.describe
import nl.sbase.workout.equipmentList
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.label
import nl.sbase.workout.ofSession
import nl.sbase.workout.personalRecords
import nl.sbase.workout.sessionDuration
import nl.sbase.workout.sessionMoment
import nl.sbase.workout.shown
import nl.sbase.workout.toJsonText
import nl.sbase.workout.volume

/** A finished workout: what was done and which records it broke. */
@Composable
fun SessionDetailScreen(id: Long, celebrate: Boolean = false) {
    val core = LocalCore.current
    val editor = remember(core, id) { Workouts.of(core).editor(id) }
    val state by editor.state.collectAsStateWithLifecycle()
    val history by editor.history.collectAsStateWithLifecycle()
    val sessions by rememberDoc(WorkoutDocs.sessions)
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val context = LocalContext.current
    val confirm = rememberConfirm()
    val actions = rememberActions()
    val haptics = rememberHaptics()
    var burst by remember { mutableIntStateOf(0) }
    var celebrated by rememberSaveable { mutableStateOf(!celebrate) }
    LaunchedEffect(Unit) {
        if (celebrated) return@LaunchedEffect
        celebrated = true
        delay(350)
        haptics.confirm()
        burst++
    }

    SbScreen(
        t("History"),
        actions = {
            val session = state.data ?: return@SbScreen
            PillButton(t("Edit"), { navigate("/workouts/session/$id") }, kind = PillKind.Outline, icon = Lucide.Pencil, padding = 16.dp, style = css(14, 500))
            OverflowMenu(
                listOfNotNull(
                    if (session.templateId == null) MenuItem(t("Save as template"), Lucide.CopyPlus) { navigate("/workouts/new?vanSessie=$id") } else null,
                    MenuItem(t("Export JSON"), Lucide.Upload) { core.files.shareText(context, session.toJsonText()) },
                    MenuItem(t("app.delete"), Lucide.Trash2, danger = true) {
                        confirm(t("Delete this workout?"), t("This workout and all its sets will be permanently removed from your history.")) {
                            actions.submit(WorkoutChanges.deleteSession(id, session.name))
                            back()
                        }
                    },
                ),
            )
        },
    ) { padding ->
        Loaded(state, { actions.refresh(WorkoutDocs.session(core.store.currentId(id))) }) { session ->
            val records = remember(session, history, sessions.data) { personalRecords(session, { history[it] }, sessions.data.orEmpty()) }
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding()),
            ) {
                val overall = records.filter { it.ofSession }
                item("head") { Head(session, overall) }
                itemsIndexed(session.exercises) { index, exercise ->
                    val own = records.filter { !it.ofSession && exerciseKey(it.exerciseName.orEmpty()) == exerciseKey(exercise.exerciseName) }
                    DoneExercise(exercise, own, Modifier.padding(top = if (index == 0) 24.dp else 12.dp)) { navigate("/workouts/exercises/${android.net.Uri.encode(exercise.exerciseName)}") }
                }
            }
            if (burst > 0 && !Sb.reducedMotion) Confetti { burst = 0 }
        }
    }
}

@Composable
private fun Head(session: Session, records: List<PersonalRecord>) = Column {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        WorkoutBadge(session.shownIcon, size = 56.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(session.name ?: t("Workout Session"), Modifier.semantics { heading() }, style = Sb.type.display.copy(fontSize = 24.sp, lineHeight = 30.sp))
            Text(sessionMoment(session.startedAt, session.completedAt), style = css(14, tabular = true), color = Sb.colors.muted)
        }
    }
    val line = Sb.colors.line
    Row(
        Modifier.padding(top = 24.dp).fillMaxWidth().drawBehind {
            drawLine(line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        }.padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Stat(Modifier.weight(1f), t("Total volume"), volume(session.volume), "kg")
        Stat(Modifier.weight(1f), t("Duration"), sessionDuration(session.activeSeconds()))
        Stat(Modifier.weight(1f), t("Sets"), if (session.doneSets == session.totalSets) "${session.doneSets}" else "${session.doneSets}/${session.totalSets}")
    }
    if (records.isNotEmpty()) Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (record in records) RecordLine(record) }
    if (!session.notes.isNullOrBlank()) Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(t("Notes"), style = css(14, 500))
        Text(session.notes, style = css(14), color = Sb.colors.muted)
    }
}

@Composable
private fun Stat(modifier: Modifier, label: String, value: String, unit: String? = null) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, Modifier.alignByBaseline(), style = css(20, 500, tabular = true), maxLines = 1)
        if (unit != null) Text(unit, Modifier.alignByBaseline(), style = css(12), color = Sb.colors.muted)
    }
    Text(label, style = css(12), color = Sb.colors.muted)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordLine(record: PersonalRecord) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(Lucide.Trophy, null, Modifier.padding(top = 2.dp).size(16.dp), tint = Sb.colors.accent)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(record.label, style = css(14), color = Sb.colors.muted)
        Text(record.shown, style = css(14, 500, tabular = true))
    }
}

@Composable
private fun DoneExercise(exercise: SessionExercise, records: List<PersonalRecord>, modifier: Modifier, onOpen: () -> Unit) = RoundCard(modifier, onOpen, ring = null) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(exercise.exerciseName, Modifier.weight(1f, fill = false), style = css(16, 500))
                Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
            }
            val about = equipmentList(exercise.equipment).map { t(it) } + listOfNotNull(t("Assisted").takeIf { exercise.assisted }, t("Per side").takeIf { exercise.bothSides })
            if (about.isNotEmpty()) Text(about.joinToString(" · "), style = css(12), color = Sb.colors.muted)
        }
        if (exercise.volume > 0) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(volume(exercise.volume), Modifier.alignByBaseline(), style = css(16, 500, tabular = true))
            Text("kg", Modifier.alignByBaseline(), style = css(12), color = Sb.colors.muted)
        }
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in exercise.sets.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (set in pair) DoneSet(exercise, set, Modifier.weight(1f).fillMaxHeight())
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
    if (records.isNotEmpty()) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (record in records) RecordLine(record) }
}

@Composable
private fun DoneSet(exercise: SessionExercise, set: SessionSet, modifier: Modifier) {
    val (main, details) = exercise.describe(set)
    val edge = Color.White.copy(alpha = 0.15f)
    Column(modifier.then(if (set.done) Modifier.background(Soft, BoxShape) else Modifier.dashed(edge, 16.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(main, style = css(16, 500, tabular = true), color = if (set.done) Sb.colors.text else Sb.colors.muted)
        Text((listOf("${t("Set")} ${set.setNumber}") + details + listOfNotNull(t("Not completed").takeIf { !set.done })).joinToString(" · "), style = css(12), color = Sb.colors.muted)
    }
}
