package nl.sbase.workout.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.workout.ConflictResolution
import nl.sbase.workout.SessionItem
import nl.sbase.workout.Workouts
import nl.sbase.workout.conflictResolution

/** Begins workouts from any screen: asks what to do with one that is still open, and opens the new one. */
@Stable
class WorkoutStarter internal constructor(private val scope: CoroutineScope, private val workouts: Workouts, private val notices: Notices) {
    internal data class Conflict(val running: SessionItem, val templateId: Long?)

    internal var conflict by mutableStateOf<Conflict?>(null)
    internal var open: (String) -> Unit = {}

    /** The template that is being started now, for a spinner. 0 is a workout without a template. */
    var busy by mutableStateOf<Long?>(null)
        private set

    /** [templateId] null begins an empty workout. */
    fun start(templateId: Long?) {
        if (busy != null) return
        busy = templateId ?: 0
        scope.launch {
            try {
                val running = workouts.running()
                if (running != null) conflict = Conflict(running, templateId) else begin(templateId)
            } finally {
                busy = null
            }
        }
    }

    private suspend fun begin(templateId: Long?) {
        val id = workouts.start(templateId)
        if (id == null) notices.error(t("workout.app.templateNotHere")) else open("/workouts/session/$id")
    }

    internal fun resume(finish: Boolean) {
        val running = conflict?.running ?: return
        conflict = null
        open("/workouts/session/${running.sessionId}" + if (finish) "?afronden=1" else "")
    }

    internal fun replace() {
        val (running, templateId) = conflict ?: return
        conflict = null
        scope.launch {
            workouts.close(running)
            begin(templateId)
        }
    }
}

@Composable
fun rememberWorkoutStarter(): WorkoutStarter {
    val core = LocalCore.current
    val navigate by rememberUpdatedState(LocalNavigate.current)
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val starter = remember(core) { WorkoutStarter(scope, Workouts.of(core), notices) }
    starter.open = {
        haptics.confirm()
        navigate(it)
    }
    starter.conflict?.let { ConflictSheet(it.running, starter) }
    return starter
}

@Composable
private fun ConflictSheet(running: SessionItem, starter: WorkoutStarter) {
    val resolution = remember(running) { conflictResolution(running) }
    val (consequence, action) = when (resolution) {
        ConflictResolution.Complete -> "The running workout will be finished and saved to your history." to "Finish old and start new"
        ConflictResolution.Review -> "The running workout has been open for hours. Check its duration first, then start the new one." to "Finish old workout"
        ConflictResolution.Delete -> "The running workout has no completed sets and will be permanently deleted." to "Delete old and start new"
    }
    SbSheet({ starter.conflict = null }, title = t("A workout is already running")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                t("You already have an active workout: {name}. Resume it, or close it to start a new one.", "name" to (running.name ?: t("Workout Session"))),
                style = Sb.type.text,
            )
            val sets = t(if (running.completedSetsCount == 1) "workout.setsCompletedOne" else "workout.setsCompleted", "count" to running.completedSetsCount)
            val started = Dates.moment(running.startedAt)?.let { "${t("Started")} ${Dates.day(running.startedAt)?.let(Dates::relative)?.lowercase()} ${Dates.time(it)} · " }.orEmpty()
            Text(started + sets, style = Sb.type.small, color = Sb.colors.muted)
            SbButton(t("Resume workout"), { starter.resume(false) }, Modifier.fillMaxWidth().padding(top = 4.dp), ButtonKind.Primary)
            SbButton(
                t(action), { if (resolution == ConflictResolution.Review) starter.resume(true) else starter.replace() }, Modifier.fillMaxWidth(),
                if (resolution == ConflictResolution.Delete) ButtonKind.Danger else ButtonKind.Outline,
            )
            Text(t(consequence), style = Sb.type.small, color = if (resolution == ConflictResolution.Delete) Sb.colors.danger else Sb.colors.muted)
        }
    }
}

/** Asks for notifications once, when the first workout is open: that is when it is clear what they are for. */
@Composable
internal fun rememberNotificationPermission(onAnswer: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onAnswer() }
    return {
        val missing = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val asked = context.getSharedPreferences("workout", 0)
        if (missing && !asked.getBoolean("askedNotifications", false)) {
            asked.edit().putBoolean("askedNotifications", true).apply()
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}
