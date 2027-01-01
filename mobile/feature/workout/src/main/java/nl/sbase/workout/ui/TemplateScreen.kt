package nl.sbase.workout.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trash2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.OverflowMenu
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDocById
import nl.sbase.workout.Template
import nl.sbase.workout.TemplateExercise
import nl.sbase.workout.Tracking
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.clock
import nl.sbase.workout.exerciseTags
import nl.sbase.workout.number
import nl.sbase.workout.splitMuscleGroups
import nl.sbase.workout.toJsonText
import nl.sbase.workout.top
import nl.sbase.workout.trackingKind

@Composable
fun TemplateScreen(id: Long) {
    val core = LocalCore.current
    val state by rememberDocById(id, WorkoutDocs::template)
    val navigate = LocalNavigate.current
    val back = LocalBack.current
    val context = LocalContext.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val starter = rememberWorkoutStarter()
    SbScreen(
        state.data?.name.orEmpty(),
        actions = {
            val template = state.data ?: return@SbScreen
            SbIconButton(Lucide.Pencil, t("app.edit"), { navigate("/workouts/t/$id/edit") }, iconSize = 20.dp)
            OverflowMenu(
                listOf(
                    MenuItem(t("workout.app.shareJson"), Lucide.Share2) { core.files.shareText(context, template.toJsonText()) },
                    MenuItem(t("app.delete"), Lucide.Trash2, danger = true) {
                        confirm(t("Delete this template?"), t("The template is removed. Workouts you already logged with it stay in your history.")) {
                            actions.submit(WorkoutChanges.deleteTemplate(template.item()))
                            back()
                        }
                    },
                ),
            )
        },
        bottom = {
            if (state.data != null) Box(Modifier.background(Sb.colors.background).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                SbButton(t("Start workout"), { starter.start(id) }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Play, busy = starter.busy != null)
            }
        },
    ) { padding ->
        Loaded(state, { actions.refresh(WorkoutDocs.template(core.store.currentId(id))) }) { template ->
            LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item("head") { TemplateHead(template) }
                itemsIndexed(template.exercises) { _, exercise ->
                    PlannedExercise(exercise) { navigate("/workouts/exercises/${Uri.encode(exercise.exerciseName)}") }
                }
            }
        }
    }
}

@Composable
private fun TemplateHead(template: Template) = Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        WorkoutBadge(template.shownIcon, size = 52.dp)
        Column {
            Text(exerciseCount(template.exercises.size), style = Sb.type.title)
            val sets = template.exercises.sumOf { it.defaultSets }
            Text(listOfNotNull("$sets ${t(if (sets == 1) "Set" else "Sets").lowercase()}", template.estimatedTime?.let { "$it min" }).joinToString(" · "), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
    if (!template.description.isNullOrBlank()) Text(template.description, style = Sb.type.text, color = Sb.colors.subtle)
    val muscles = splitMuscleGroups(template.targetMuscleGroups)
    if (muscles.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (muscle in muscles) Pill(muscle, color = Sb.colors.text)
    }
}

/** "3 × 10 · 60 kg", from what the template asks for. */
internal fun planned(exercise: TemplateExercise): String {
    val reps = exercise.defaultReps?.takeIf { it > 0 }?.toString()
    val time = exercise.defaultDuration?.takeIf { it > 0 }?.let { clock(it) }
    val loose = trackingKind(exercise.category).let { it == Tracking.Bodyweight || it == Tracking.Isometric }
    val weight = exercise.defaultWeight?.takeIf { it != 0.0 }?.let { (if (loose && it > 0) "+" else "") + "${number(if (it < 0) -it else it)} kg" }
    return listOfNotNull(
        "${exercise.defaultSets} × ${reps ?: time ?: t(if (exercise.defaultSets == 1) "Set" else "Sets").lowercase()}", time.takeIf { reps != null }, weight,
        exercise.defaultDistance?.takeIf { it > 0 }?.let { "${number(it)} km" }, exercise.defaultHeartRate?.takeIf { it > 0 }?.let { "$it bpm" },
        exercise.defaultRpe?.takeIf { it > 0 }?.let { "RPE ${number(it)}" },
    ).joinToString(" · ")
}

@Composable
private fun PlannedExercise(exercise: TemplateExercise, onOpen: () -> Unit) = SbCard(onClick = onOpen, padding = PaddingValues(14.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(exercise.exerciseName, style = Sb.type.title)
            Text(planned(exercise), style = Sb.type.text, color = Sb.colors.accent)
            Text(
                exerciseTags(exercise.category, exercise.equipment, exercise.isAssisted != 0, exercise.perSide != 0).joinToString(" · "), style = Sb.type.small,
                color = Sb.colors.muted,
            )
        }
        if (exercise.defaultRestTime != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Timer, t("Rest"), Modifier.size(15.dp), tint = Sb.colors.muted)
            Text(clock(exercise.defaultRestTime), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
}
