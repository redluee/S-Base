package nl.sbase.workout.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ChevronsRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Target
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.X
import kotlin.Int
import kotlin.Unit
import kotlin.math.max
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbModal
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Hold
import nl.sbase.workout.R
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.Workouts
import nl.sbase.workout.change
import nl.sbase.workout.clock
import nl.sbase.workout.keys

/** `rep-timer-modal.tsx`: the timer for a set that is held for a time. Goes on when the app is closed. */
@Composable
fun HoldSheet(workouts: Workouts, editor: SessionEditor) {
    val timer = workouts.timers.hold
    val hold by timer.state.collectAsStateWithLifecycle()
    val shown = hold?.takeIf { workouts.timers.same(it.sessionId, editor.id) } ?: return
    val sound by workouts.sound.collectAsStateWithLifecycle()

    fun finish(seconds: Int) {
        timer.set(null)
        val session = editor.session ?: return
        val index = session.keys.indexOf(shown.exercise)
        if (index >= 0) editor.finishTimedSet(index, shown.set, max(1, seconds))
    }

    SbModal({ timer.set(null) }) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier.widthIn(max = 448.dp).fillMaxWidth().clip(shape).background(Sb.colors.surface).border(1.dp, SoftLine, shape)
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(shown.name, style = css(16, 600, height = 20), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${t("Set")} ${shown.number}", style = css(12), color = Sb.colors.muted)
                }
                SbIconButton(Lucide.RotateCcw, t("Reset"), { timer.change(Hold::reset) }, tint = Tw.zinc400, size = 44.dp, iconSize = 20.dp)
                SbIconButton(
                    if (sound) Lucide.Volume2 else Lucide.VolumeX, t(if (sound) "Sound on" else "Sound off"), { workouts.setSound(!sound) },
                    tint = if (sound) Sb.colors.accent else Tw.zinc400, size = 44.dp, iconSize = 20.dp,
                )
                SbIconButton(Lucide.X, t("app.close"), { timer.set(null) }, tint = Tw.zinc400, size = 44.dp, iconSize = 20.dp)
            }
            HoldTimer(shown, workouts, ::finish)
        }
    }
}

@Composable
private fun HoldTimer(hold: Hold, workouts: Workouts, onFinish: (Int) -> Unit) {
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

    if (hold.perSide) Sides(hold) { side -> if (side != hold.side) timer.change { it.onSide(side) } }
    val accent = Sb.colors.accent
    Box(
        Modifier.size(224.dp).tap(label = t(if (hold.isRunning) "Pause" else "Resume"), shape = CircleShape) {
            haptics.confirm()
            timer.change { it.toggled() }
        },
        contentAlignment = Alignment.Center,
    ) {
        val progress = (if (target != null) elapsedMs / (target * 1000f) else elapsedMs % 60_000 / 60_000f).coerceIn(0f, 1f)
        Canvas(Modifier.fillMaxSize()) {
            val line = Stroke(size.width * 0.05f, cap = StrokeCap.Round)
            val corner = Offset(size.width * 0.06f, size.height * 0.06f)
            val box = Size(size.width * 0.88f, size.height * 0.88f)
            drawArc(Tw.zinc800, 0f, 360f, false, corner, box, style = line)
            if (progress > 0f) drawArc(accent, -90f, 360f * progress, false, corner, box, style = line)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                clock(if (target != null) target - elapsed else elapsed), Modifier.graphicsLayer { alpha = if (hold.isRunning) 1f else 0.6f },
                style = css(60, 700, tabular = true, height = 60).copy(letterSpacing = (-1.5).sp), color = if (expired) accent else Color.White, maxLines = 1,
            )
            Icon(if (hold.isRunning) PauseFilled else PlayFilled, null, Modifier.size(20.dp), tint = if (hold.isRunning) Tw.zinc500 else Tw.zinc300)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((icon, step) in listOf(Lucide.Minus to -10, Lucide.Plus to 10)) PillButton(
            "10s", { haptics.tick(); timer.change { it.adjusted(step) } }, Modifier.widthIn(min = 80.dp), PillKind.Outline, icon, iconSize = 14.dp,
            padding = 12.dp, style = css(14, 500), label = if (step < 0) "-10s" else "+10s",
        )
    }
    val first = if (expired) target!! else elapsed
    val second = if (expired) elapsed else target
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SaveTime(first, expired, nextSide, true) { done(first) }
        if (second != null && second != first) SaveTime(second, !expired, nextSide, false) { done(second) }
    }
}

@Composable
private fun RowScope.SaveTime(seconds: Int, isTarget: Boolean, nextSide: Boolean, brand: Boolean, onTap: () -> Unit) {
    val ink = if (brand) Color.Black else Tw.zinc300
    Row(
        Modifier.weight(1f).tap(shape = BoxShape, onTap = onTap).background(if (brand) Sb.colors.accent else Color.White.copy(alpha = 0.05f))
            .then(if (brand) Modifier else Modifier.border(1.dp, SoftLine, BoxShape)).heightIn(min = 56.dp)
            .semantics { contentDescription = "${t(if (nextSide) "Next side" else "Save")} (${clock(seconds)})" }.padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon: ImageVector = if (isTarget) Lucide.Target else BoldCheck
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        Text(clock(seconds), style = css(18, if (brand) 600 else 500, tabular = true), color = ink, maxLines = 1)
        if (nextSide) Icon(Lucide.ChevronsRight, null, Modifier.size(20.dp), tint = ink)
    }
}

@Composable
private fun Sides(hold: Hold, onSelect: (Int) -> Unit) = Row(Modifier.width(160.dp).clip(CircleShape).background(Soft).padding(4.dp)) {
    for (side in 1..2) {
        val here = side == hold.side
        val done = side <= hold.sidesDone
        val ink = if (done) Sb.colors.accent else if (here) Color.White else Tw.zinc500
        Row(
            Modifier.weight(1f).height(44.dp).tap(shape = CircleShape, scale = 1f) { onSelect(side) }.background(if (here) Color.White.copy(alpha = 0.15f) else Color.Transparent)
                .semantics {
                    contentDescription = "${t("Side")} $side"
                    selected = here
                },
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (done) Icon(BoldCheck, null, Modifier.size(16.dp), tint = ink)
            Text("$side", style = css(14, 600, tabular = true), color = ink)
        }
    }
}
