package nl.sbase.workout.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import kotlin.Long
import kotlin.String
import kotlin.Unit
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
import nl.sbase.core.ui.SbModal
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
    starter.conflict?.let { ConflictDialog(it.running, starter) }
    return starter
}

@Composable
private fun ConflictDialog(running: SessionItem, starter: WorkoutStarter) {
    val resolution = remember(running) { conflictResolution(running) }
    val (consequence, action) = when (resolution) {
        ConflictResolution.Complete -> "The running workout will be finished and saved to your history." to "Finish old and start new"
        ConflictResolution.Review -> "The running workout has been open for hours. Check its duration first, then start the new one." to "Finish old workout"
        ConflictResolution.Delete -> "The running workout has no completed sets and will be permanently deleted." to "Delete old and start new"
    }
    val close = { starter.conflict = null }
    val deletes = resolution == ConflictResolution.Delete
    SbModal(close) {
        Column(
            Modifier.widthIn(max = 384.dp).fillMaxWidth().clip(CardShape).background(Sb.colors.surface).border(1.dp, SoftLine, CardShape)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val middle = Modifier.fillMaxWidth()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("A workout is already running"), middle, style = css(18, 600), textAlign = TextAlign.Center)
                Text(
                    t("You already have an active workout: {name}. Resume it, or close it to start a new one.", "name" to (running.name ?: t("Workout Session"))),
                    middle, style = css(14), color = Sb.colors.muted, textAlign = TextAlign.Center,
                )
                val sets = t(if (running.completedSetsCount == 1) "workout.setsCompletedOne" else "workout.setsCompleted", "count" to running.completedSetsCount)
                val started = Dates.moment(running.startedAt)?.let { "${t("Started")} ${Dates.day(running.startedAt)?.let(Dates::relative)?.lowercase()} ${Dates.time(it)} · " }.orEmpty()
                Text(started + sets, middle, style = css(12, tabular = true), color = Sb.colors.muted, textAlign = TextAlign.Center)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SbButton(t("Resume workout"), { starter.resume(false) }, middle, ButtonKind.Primary)
                Text(t(consequence), middle.padding(top = 4.dp), style = css(12), color = if (deletes) Sb.colors.danger else Sb.colors.muted, textAlign = TextAlign.Center)
                SbButton(
                    t(action), { if (resolution == ConflictResolution.Review) starter.resume(true) else starter.replace() }, middle,
                    if (deletes) ButtonKind.Danger else ButtonKind.Outline,
                )
                SbButton(t("Cancel"), close, middle, ButtonKind.Ghost)
            }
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
