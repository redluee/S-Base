package nl.sbase.workout.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Timer
import com.composables.icons.lucide.Trophy
import java.time.Instant
import kotlin.Unit
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Session
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.clock
import nl.sbase.workout.get

/** The time and the pause button in one pill. Paused, the button slides to the front of the time. */
@Composable
internal fun PauseClock(session: Session, onToggle: () -> Unit) {
    val haptics = rememberHaptics()
    val paused = session.pausedAt != null
    val now = rememberNow(!paused, remember(session.startedAt, session.pausedSeconds) { System.currentTimeMillis() - session.activeSeconds() * 1000 })
    val elapsed = remember(now, session) { clock(session.activeSeconds(Instant.ofEpochMilli(now))) }
    val calm = Sb.reducedMotion
    val place by animateFloatAsState(if (paused) 1f else 0f, if (calm) snap() else tween(300, easing = Motion.EaseOut), label = "pause")
    Row(
        Modifier.tap(label = t(if (paused) "Resume" else "Pause"), shape = CircleShape, scale = 1f) {
            haptics.confirm()
            onToggle()
        }.background(Sb.colors.surface).border(1.dp, Soft, CircleShape).padding(start = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.Timer, null, Modifier.size(16.dp), tint = Sb.colors.accent)
        Layout({
            Text(elapsed, style = css(18, 500, tabular = true), maxLines = 1)
            Box(Modifier.size(44.dp).background(Soft, CircleShape), contentAlignment = Alignment.Center) {
                Turning(Lucide.Pause, !paused, -90f, Sb.colors.muted)
                Turning(Lucide.Play, paused, 90f, Sb.colors.accent)
            }
        }) { parts, limits ->
            val loose = limits.copy(minWidth = 0, minHeight = 0)
            val time = parts[0].measure(loose)
            val button = parts[1].measure(loose)
            val gap = 8.dp.roundToPx()
            layout(time.width + gap + button.width + (16.dp.toPx() * place).roundToInt(), button.height) {
                time.place(((button.width + gap) * place).roundToInt(), (button.height - time.height) / 2)
                button.place(((time.width + gap) * (1 - place)).roundToInt(), 0)
            }
        }
    }
}

@Composable
private fun Turning(icon: ImageVector, shown: Boolean, turn: Float, tint: Color) {
    val time by animateFloatAsState(if (shown) 1f else 0f, if (Sb.reducedMotion) snap() else tween(300, easing = Motion.Out), label = "icon")
    Icon(
        icon, null,
        Modifier.size(16.dp).graphicsLayer {
            alpha = time
            scaleX = 0.5f + time / 2
            scaleY = scaleX
            rotationZ = turn * (1 - time)
        },
        tint = tint,
    )
}

/** How far the workout is, and the button to end it once every set is done. */
@Composable
internal fun SessionProgress(session: Session, clock: (@Composable () -> Unit)? = null, onFinish: () -> Unit) = Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp)) {
    if (session.allDone || clock != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        clock?.invoke()
        if (session.allDone) PillButton(t("Finish"), onFinish, Modifier.scaleIn(), icon = Lucide.Trophy, glow = 32.dp)
    }
    if (session.totalSets > 0) {
        val accent = Sb.colors.accent
        val part by animateFloatAsState(
            session.doneSets.toFloat() / session.totalSets, if (Sb.reducedMotion) snap() else tween(500, easing = Motion.Out), label = "progress",
        )
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = t("Sets completed") },
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Soft)) {
                if (part > 0f) Box(Modifier.fillMaxWidth(part).fillMaxHeight().glow(accent, 12.dp).background(accent, CircleShape))
            }
            Text("${session.doneSets}/${session.totalSets} ${t("sets")}", style = css(12, tabular = true), color = Sb.colors.muted)
        }
    }
}

internal val Session.allDone get() = exercises.isNotEmpty() && exercises.all { it.finished }

/** At the end of the exercises; green once everything is done. */
@Composable
internal fun FinishButton(session: Session, onFinish: () -> Unit) {
    val ready = session.allDone
    PillButton(
        t("Finish"), onFinish, Modifier.fillMaxWidth(), if (ready) PillKind.Brand else PillKind.Outline, Lucide.Trophy, height = 48.dp,
        glow = if (ready) 32.dp else 0.dp,
    )
}
