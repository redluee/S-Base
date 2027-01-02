package nl.sbase.workout.ui

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Upload
import kotlin.Long
import kotlin.String
import kotlin.Unit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.encode
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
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
    SbScreen(t("Workouts")) { padding ->
        Loaded(state, { actions.refresh(WorkoutDocs.template(core.store.currentId(id))) }) { template ->
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp)) {
                item("head") {
                    TemplateHead(
                        template, busy = starter.busy != null,
                        onExport = { core.files.shareText(context, template.toJsonText()) },
                        onEdit = { navigate("/workouts/t/$id/edit") },
                        onDelete = {
                            confirm(t("Delete this template?"), t("The template is removed. Workouts you already logged with it stay in your history.")) {
                                actions.submit(WorkoutChanges.deleteTemplate(template.item()))
                                back()
                            }
                        },
                        onStart = { starter.start(id) },
                    )
                }
                itemsIndexed(template.exercises) { _, exercise ->
                    PlannedExercise(exercise, Modifier.padding(top = 12.dp)) { navigate("/workouts/exercises/${Uri.encode(exercise.exerciseName)}") }
                }
            }
        }
    }
}

/** `workout-template-detail.tsx`, above the exercises. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateHead(template: Template, busy: Boolean, onExport: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onStart: () -> Unit) = Column {
    Text(template.name, Modifier.semantics { heading() }, style = Sb.type.display.copy(fontSize = 24.sp, lineHeight = 30.sp))
    if (!template.description.isNullOrBlank()) Text(template.description, Modifier.padding(top = 4.dp), style = css(14), color = Sb.colors.muted)
    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val about = listOf(exerciseCount(template.exercises.size)) + listOfNotNull(template.targetMuscleGroups?.ifBlank { null }, template.estimatedTime?.let { "$it min" })
        for (text in about) Tag(text, color = Sb.colors.muted, fill = Color.White.copy(alpha = 0.05f), edge = SoftLine)
    }
    var shared by remember { mutableStateOf(false) }
    LaunchedEffect(shared) {
        if (!shared) return@LaunchedEffect
        delay(2000)
        shared = false
    }
    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton("", {
            shared = true
            onExport()
        }, kind = PillKind.Outline, icon = if (shared) Lucide.Check else Lucide.Upload, iconTint = if (shared) Sb.colors.accent else null, padding = 0.dp, label = t("Export JSON"))
        PillButton(t("Edit"), onEdit, kind = PillKind.Outline, padding = 16.dp, style = css(14, 500))
        PillButton(t("Delete"), onDelete, kind = PillKind.DangerOutline, padding = 16.dp, style = css(14, 500))
    }
    PillButton(t("Start workout"), onStart, Modifier.padding(top = 24.dp).fillMaxWidth(), icon = Lucide.Play, iconSize = 20.dp, height = 56.dp, style = css(16, 600), busy = busy)
    Row(Modifier.padding(top = 32.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(t("Exercises"), style = css(14, 500), color = Sb.colors.muted)
        Tag(exerciseCount(template.exercises.size), color = Sb.colors.accent)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedExercise(exercise: TemplateExercise, modifier: Modifier, onOpen: () -> Unit) = RoundCard(modifier, onOpen, gap = 12.dp) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(exercise.exerciseName, style = css(16, 600))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            exerciseTags(exercise.category, exercise.equipment, exercise.isAssisted != 0, exercise.perSide != 0).forEachIndexed { index, tag ->
                Tag(tag, color = if (index == 0) Sb.colors.text else Sb.colors.muted)
            }
            if (exercise.defaultRestTime != null) Tag("${t("Rest")}: ${clock(exercise.defaultRestTime)}", color = Tw.zinc200)
        }
    }
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Tw.zinc800))
        Text(plannedParts(exercise), Modifier.padding(top = 8.dp), style = css(12, tabular = true), color = Tw.zinc300)
    }
}

/** "3 Sets · 10 Reps · 60 kg". */
@Composable
private fun plannedParts(exercise: TemplateExercise) = buildAnnotatedString {
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("${exercise.defaultSets} ${t(if (exercise.defaultSets == 1) "Set" else "Sets")}") }
    for (part in planned(exercise).split(" · ").drop(1).let { rest ->
        listOfNotNull(
            exercise.defaultReps?.takeIf { it > 0 }?.let { "$it ${t("Reps")}" },
            exercise.defaultDuration?.takeIf { it > 0 && (exercise.defaultReps ?: 0) <= 0 }?.let { clock(it) },
        ) + rest
    }) append(" · $part")
}
