package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.BookmarkPlus
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbIconButton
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
import nl.sbase.workout.exerciseKey
import nl.sbase.workout.exerciseTags
import nl.sbase.workout.label
import nl.sbase.workout.ofSession
import nl.sbase.workout.personalRecords
import nl.sbase.workout.sessionDuration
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
        state.data?.name ?: t("Workout Session"),
        actions = {
            val session = state.data ?: return@SbScreen
            SbIconButton(Lucide.Pencil, t("workout.app.editWorkout"), { navigate("/workouts/session/$id") }, iconSize = 20.dp)
            OverflowMenu(
                listOfNotNull(
                    if (session.templateId == null) MenuItem(t("workout.app.asTemplate"), Lucide.BookmarkPlus) { navigate("/workouts/new?vanSessie=$id") } else null,
                    MenuItem(t("workout.app.shareJson"), Lucide.Share2) { core.files.shareText(context, session.toJsonText()) },
                    MenuItem(t("app.delete"), Lucide.Trash2, danger = true) {
                        confirm(t("workout.app.deleteWorkout"), t("workout.app.deleteWorkoutText")) {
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
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item("head") { Head(session) }
                item("figures") {
                    Columns {
                        Tile(Modifier.weight(1f)) { Figure(t("Volume"), volume(session.volume), unit = "kg") }
                        Tile(Modifier.weight(1f)) { Figure(t("Duration"), sessionDuration(session.activeSeconds())) }
                        Tile(Modifier.weight(0.8f)) { Figure(t("Sets"), "${session.doneSets}") }
                    }
                }
                val overall = records.filter { it.ofSession }
                if (overall.isNotEmpty()) item("records") { RecordsCard(overall) }
                if (!session.notes.isNullOrBlank()) item("notes") {
                    SbCard {
                        Text(t("Notes"), style = Sb.type.small, color = Sb.colors.muted)
                        Text(session.notes, Modifier.padding(top = 4.dp), style = Sb.type.text)
                    }
                }
                itemsIndexed(session.exercises) { _, exercise ->
                    val own = records.filter { !it.ofSession && exerciseKey(it.exerciseName.orEmpty()) == exerciseKey(exercise.exerciseName) }
                    DoneExercise(exercise, own) { navigate("/workouts/exercises/${android.net.Uri.encode(exercise.exerciseName)}") }
                }
            }
            Box(Modifier.fillMaxSize()) { DustBurst(burst, Sb.colors.accent, Modifier.fillMaxSize()) }
        }
    }
}

@Composable
private fun Head(session: Session) = Row(
    Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    WorkoutBadge(session.shownIcon, size = 52.dp)
    Column {
        val day = Dates.day(session.startedAt)
        Text(day?.let(Dates::long).orEmpty().replaceFirstChar(Char::uppercase), style = Sb.type.title)
        val from = Dates.moment(session.startedAt)?.let(Dates::time).orEmpty()
        Text("${t("Gestart om")} $from", style = Sb.type.small, color = Sb.colors.muted)
    }
}

@Composable
private fun DoneExercise(exercise: SessionExercise, records: List<PersonalRecord>, onOpen: () -> Unit) = SbCard(onClick = onOpen) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(exercise.exerciseName, style = Sb.type.title)
            Text(exerciseTags(exercise.category, exercise.equipment, exercise.assisted, exercise.bothSides).joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted)
        }
        Icon(Lucide.ChevronRight, null, tint = Sb.colors.subtle)
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (pair in exercise.sets.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (set in pair) DoneSet(exercise, set, Modifier.weight(1f).fillMaxHeight())
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
    if (records.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (record in records) Pill("${record.label} ${record.shown}", color = Sb.colors.accent)
    }
}

@Composable
private fun DoneSet(exercise: SessionExercise, set: SessionSet, modifier: Modifier) = Inset(modifier, PaddingValues(horizontal = 12.dp, vertical = 9.dp)) {
    val (main, details) = exercise.describe(set)
    val below = details + listOfNotNull(t("workout.app.notDone").takeIf { !set.done })
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${set.setNumber}", style = Sb.type.small, color = if (set.done) Sb.colors.accent else Sb.colors.subtle)
        Column {
            Text(main, style = Sb.type.label.copy(fontFeatureSettings = "tnum"), color = if (set.done) Sb.colors.text else Sb.colors.subtle)
            if (below.isNotEmpty()) Text(below.joinToString(" · "), style = Sb.type.tiny, color = Sb.colors.muted)
        }
    }
}
