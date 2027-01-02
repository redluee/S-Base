package nl.sbase.workout.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.SkipForward
import nl.sbase.core.ui.icons.Volume2
import nl.sbase.core.ui.icons.VolumeX
import kotlin.String
import kotlin.Unit
import kotlin.math.ceil
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.workout.Rest
import nl.sbase.workout.Workouts
import nl.sbase.workout.clock
import nl.sbase.workout.with

private const val FINAL_SECONDS = 5
private const val OVER_MS = 1_800L
private val Rising = CubicBezierEasing(0.34f, 1.4f, 0.64f, 1f)
private val Layer: Color get() = Tw.white.copy(alpha = 0.08f)
private val SkipIcon by lazy { Lucide.SkipForward.drawn(fill = 1f) }

/** `rest-timer-bar.tsx`: the pause between two sets, at the bottom of the workout. Empties as the time goes by. */
@Composable
fun RestBar(workouts: Workouts, rest: Rest?, modifier: Modifier = Modifier) {
    var over by remember { mutableStateOf<Rest?>(null) }
    var ended by remember { mutableStateOf<Rest?>(null) }
    var last by remember { mutableStateOf<Rest?>(null) }
    if (rest != null) {
        last = rest
        ended = null
    }
    LaunchedEffect(workouts) {
        workouts.timers.rest.over.collect {
            over = it
            ended = it
            delay(OVER_MS)
            over = null
        }
    }
    val below = with(LocalDensity.current) { 24.dp.roundToPx() }
    val calm = Sb.reducedMotion
    AnimatedVisibility(
        rest != null || over != null, modifier,
        enter = if (calm) fadeIn(tween(500)) else slideInVertically(tween<IntOffset>(500, easing = Rising)) { it + below } +
            scaleIn(tween(500, easing = Rising), 0.95f) + fadeIn(tween(500, easing = Rising)),
        exit = if (calm) fadeOut(tween(300)) else slideOutVertically(tween<IntOffset>(300, easing = Motion.In)) { it + below } +
            scaleOut(tween(300, easing = Motion.In), 0.95f) + fadeOut(tween(300, easing = Motion.In)),
    ) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 12.dp).widthIn(max = 608.dp).fillMaxWidth().height(80.dp).clip(CardShape).background(Sb.colors.raised)) {
            val done = ended
            if (done != null) Over(done) { over = null } else last?.let { Counting(it, workouts) }
        }
    }
}

@Composable
private fun Over(rest: Rest, onClose: () -> Unit) = Box(
    Modifier.fillMaxSize().enter(Entrance(220, Motion.EaseOut, y = 6.dp)).background(Sb.colors.accent).clickable(onClick = onClose),
    contentAlignment = Alignment.Center,
) { Text(if (rest.next == null) t("Rest is over") else t("Go! Set {set}", "set" to rest.next), style = css(18, 600), color = Sb.colors.onAccent) }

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
    val accent = Sb.colors.accent
    val edge by animateColorAsState(if (final) accent.copy(alpha = 0.7f) else SoftLine, tween(500, easing = Motion.Out), label = "edge")
    LaunchedEffect(seconds) { if (seconds in 1..3) haptics.tick() }
    Row(
        Modifier.fillMaxSize().drawBehind {
            val width = size.width * (rest.left(now) / (rest.total * 1000f)).coerceIn(0f, 1f)
            drawRect(accent.copy(alpha = 0.15f), size = Size(width, size.height))
            drawRect(accent, Offset(0f, size.height - 4.dp.toPx()), Size(width, 4.dp.toPx()))
        }.border(1.dp, edge, CardShape).padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val time = clock(seconds)
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${t("Rest time")}: $time" }) {
            val size by animateFloatAsState(if (final && !Sb.reducedMotion) 1.1f else 1f, tween(300, easing = Motion.InOut), label = "final")
            val ink by animateColorAsState(if (final) accent else Sb.colors.text, tween(300, easing = Motion.InOut), label = "finalInk")
            Row(Modifier.graphicsLayer { scaleX = size; scaleY = size; transformOrigin = TransformOrigin(0f, 0.5f) }) {
                time.forEachIndexed { index, char ->
                    key(time.length - index, char) {
                        Text("$char", Modifier.enter(Entrance(240, Motion.EaseOut, y = 6.dp)), style = css(30, 600, tabular = true, height = 30), color = ink)
                    }
                }
            }
            Text(
                if (rest.next == null) t("Rest time") else t("Next: set {set}", "set" to rest.next), Modifier.padding(top = 6.dp),
                style = css(12), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Step("-15", t("15 seconds less rest"), seconds > 15) { workouts.timers.rest.adjust(-15) }
        Step("+15", t("15 seconds more rest")) { workouts.timers.rest.adjust(15) }
        val sound by workouts.sound.collectAsStateWithLifecycle()
        SbIconButton(
            if (sound) Lucide.Volume2 else Lucide.VolumeX, t(if (sound) "Sound on" else "Sound off"), { workouts.setSound(!sound) },
            tint = if (sound) Sb.colors.text else Sb.colors.muted, fill = Layer, size = 44.dp, iconSize = 16.dp,
        )
        SbIconButton(SkipIcon, t("Skip"), { workouts.timers.rest.stop() }, tint = Sb.colors.onAccent, fill = accent, size = 44.dp, iconSize = 16.dp)
    }
}

@Composable
private fun Step(text: String, label: String, enabled: Boolean = true, onTap: () -> Unit) {
    val haptics = rememberHaptics()
    Box(
        Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f }.tap(enabled, label, shape = CircleShape, scale = 0.95f) {
            haptics.tick()
            onTap()
        }.size(44.dp).background(Layer),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = css(12, 500, tabular = true), color = Sb.colors.text) }
}
