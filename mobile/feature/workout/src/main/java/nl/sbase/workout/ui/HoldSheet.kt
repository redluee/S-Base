package nl.sbase.workout.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronsRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Target
import kotlin.math.max
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ProgressRing
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Hold
import nl.sbase.workout.R
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.Workouts
import nl.sbase.workout.clock
import nl.sbase.workout.keys

/** The timer for a set that is held for a time. Goes on when the app is closed. */
@Composable
fun HoldSheet(workouts: Workouts, editor: SessionEditor) {
    val timer = workouts.timers.hold
    val hold by timer.state.collectAsStateWithLifecycle()
    val shown = hold?.takeIf { workouts.timers.same(it.sessionId, editor.id) } ?: return

    fun finish(seconds: Int) {
        timer.set(null)
        val session = editor.session ?: return
        val index = session.keys.indexOf(shown.exercise)
        if (index >= 0) editor.finishTimedSet(index, shown.set, max(1, seconds))
    }

    SbSheet(
        { timer.set(null) }, title = shown.name,
        actions = {
            SbIconButton(Lucide.RotateCcw, t("Reset"), { timer.change(Hold::reset) })
            SoundButton(workouts)
        },
    ) {
        HoldTimer(shown, workouts, ::finish)
    }
}

@Composable
internal fun HoldTimer(hold: Hold, workouts: Workouts, onFinish: (Int) -> Unit) {
    val timer = workouts.timers.hold
    val haptics = rememberHaptics()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(hold) {
        now = System.currentTimeMillis()
        while (hold.isRunning) {
            withFrameMillis { now = System.currentTimeMillis() }
            delay(30)
        }
    }
    val elapsedMs = hold.elapsed(now)
    val elapsed = (elapsedMs / 1000).toInt()
    val target = hold.target
    val expired = target != null && elapsed >= target
    val nextSide = hold.perSide && hold.side == 1
    val left = target?.minus(elapsed)
    LaunchedEffect(left) {
        if (left != null && left in 1..3 && hold.isRunning) {
            haptics.tick()
            if (workouts.sound.value) workouts.alerts.play(R.raw.workout_beep)
        }
    }

    fun done(seconds: Int) {
        haptics.confirm()
        workouts.alerts.clear()
        if (nextSide) timer.change { it.onSide(2, done = 1) } else onFinish(seconds)
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("${t("Set")} ${hold.number}", style = Sb.type.small, color = Sb.colors.muted)
        if (hold.perSide) Segmented(
            listOf(1, 2).map { it to "${t("Side")} $it" + if (it <= hold.sidesDone) " ✓" else "" }, hold.side,
            { side -> if (side != hold.side) timer.change { it.onSide(side) } }, Modifier.width(240.dp),
        )
        Box(
            Modifier.size(232.dp).tap(label = t(if (hold.isRunning) "Pause" else "Resume"), shape = CircleShape) {
                haptics.confirm()
                timer.change { it.toggled() }
            },
            contentAlignment = Alignment.Center,
        ) {
            val progress = if (target != null) elapsedMs / (target * 1000f) else elapsedMs % 60_000 / 60_000f
            ProgressRing(progress, Modifier.fillMaxSize(), stroke = 10.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    clock(if (target != null) target - elapsed else elapsed), style = Sb.type.hero,
                    color = if (expired) Sb.colors.accent else if (hold.isRunning) Sb.colors.text else Sb.colors.muted,
                )
                Icon(if (hold.isRunning) Lucide.Pause else Lucide.Play, null, Modifier.size(22.dp), tint = Sb.colors.muted)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SbButton("−10 s", { haptics.tick(); timer.change { it.adjusted(-10) } }, compact = true)
            SbButton("+10 s", { haptics.tick(); timer.change { it.adjusted(10) } }, compact = true)
        }
        val first = if (expired) target!! else elapsed
        val second = if (expired) elapsed else target
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val label = { seconds: Int -> (if (nextSide) t("Next side") else t("Save")) + " " + clock(seconds) }
            val icon = { isTarget: Boolean -> if (nextSide) Lucide.ChevronsRight else if (isTarget) Lucide.Target else Lucide.Check }
            SbButton(label(first), { done(first) }, Modifier.weight(1f), ButtonKind.Primary, icon(expired))
            if (second != null && second != first) SbButton(clock(second), { done(second) }, Modifier.weight(0.7f), ButtonKind.Outline, icon(!expired))
        }
    }
}
