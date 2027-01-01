package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import kotlin.math.ceil
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Rest
import nl.sbase.workout.Workouts
import nl.sbase.workout.clock

private const val FINAL_SECONDS = 5

/** The pause between two sets, at the bottom of the workout. Empties as the time goes by. */
@Composable
fun RestBar(workouts: Workouts, rest: Rest?, modifier: Modifier = Modifier) {
    var over by remember { mutableStateOf<Rest?>(null) }
    var last by remember { mutableStateOf<Rest?>(null) }
    if (rest != null) last = rest
    LaunchedEffect(workouts) {
        workouts.timers.rest.over.collect {
            over = it
            delay(1_900)
            over = null
        }
    }
    val spring = spring<androidx.compose.ui.unit.IntOffset>(0.7f, 380f)
    AnimatedVisibility(
        rest != null || over != null, modifier,
        enter = if (Sb.reducedMotion) fadeIn() else slideInVertically(spring) { it } + fadeIn(),
        exit = if (Sb.reducedMotion) fadeOut() else slideOutVertically { it } + fadeOut(),
    ) {
        val ended = over.takeIf { rest == null }
        if (ended != null) Over(ended) { over = null } else last?.let { Counting(it, workouts) }
    }
}

@Composable
private fun Over(rest: Rest, onClose: () -> Unit) = Box(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 608.dp).fillMaxWidth().height(80.dp).clip(RoundedCornerShape(28.dp))
        .background(Sb.colors.accent).clickable(onClick = onClose),
    contentAlignment = Alignment.Center,
) {
    Text(if (rest.next == null) t("Rest is over") else t("Go! Set {set}", "set" to rest.next), style = Sb.type.heading, color = Sb.colors.onAccent)
}

@Composable
private fun Counting(rest: Rest, workouts: Workouts) {
    val haptics = rememberHaptics()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(rest) {
        while (rest.left() > 0) {
            withFrameMillis { now = System.currentTimeMillis() }
            delay(30)
        }
        now = System.currentTimeMillis()
    }
    val seconds = ceil(rest.left(now) / 1000.0).toInt()
    val final = seconds <= FINAL_SECONDS
    val fill = Sb.colors.accent
    LaunchedEffect(seconds) { if (seconds in 1..3) haptics.tick() }
    Box(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 608.dp).fillMaxWidth().height(80.dp).clip(RoundedCornerShape(28.dp))
            .background(Sb.colors.raised)
            .border(1.dp, if (final) fill.copy(alpha = 0.7f) else Sb.colors.line, RoundedCornerShape(28.dp))
            .drawBehind {
                val width = size.width * (rest.left(now) / (rest.total * 1000f)).coerceIn(0f, 1f)
                drawRect(fill.copy(alpha = 0.14f), size = Size(width, size.height))
                drawRect(fill, Offset(0f, size.height - 4.dp.toPx()), Size(width, 4.dp.toPx()))
            },
    ) {
        Row(Modifier.fillMaxSize().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(Modifier.weight(1f).semantics { contentDescription = "${t("Rest time")}: ${clock(seconds)}" }) {
                RollingNumber(clock(seconds), style = Sb.type.figure.copy(fontSize = 30.sp), color = if (final) fill else Sb.colors.text)
                Text(
                    if (rest.next == null) t("Rest time") else t("Next: set {set}", "set" to rest.next),
                    style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Step("−15", t("15 seconds less rest"), seconds > 15) { workouts.timers.rest.adjust(-15) }
            Step("+15", t("15 seconds more rest")) { workouts.timers.rest.adjust(15) }
            SoundButton(workouts)
            SbIconButton(Lucide.SkipForward, t("Skip"), { workouts.timers.rest.stop() }, fill = Sb.colors.accent, tint = Sb.colors.onAccent, size = 48.dp, iconSize = 20.dp)
        }
    }
}

@Composable
private fun Step(text: String, label: String, enabled: Boolean = true, onTap: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.tap(enabled, label, shape = androidx.compose.foundation.shape.CircleShape) {
            haptics.tick()
            onTap()
        }.padding(horizontal = 2.dp).height(48.dp).widthIn(min = 44.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Sb.type.label.copy(fontFeatureSettings = "tnum"), color = if (enabled) Sb.colors.text else Sb.colors.subtle) }
}

@Composable
internal fun SoundButton(workouts: Workouts) {
    val sound by workouts.sound.collectAsStateWithLifecycle()
    SbIconButton(
        if (sound) Lucide.Volume2 else Lucide.VolumeX, t(if (sound) "Sound on" else "Sound off"), { workouts.setSound(!sound) },
        tint = if (sound) Sb.colors.text else Sb.colors.muted, size = 44.dp, iconSize = 20.dp,
    )
}
