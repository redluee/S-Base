package nl.sbase.pulse.ui

import nl.sbase.core.ui.Tw
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap
import nl.sbase.pulse.SystemUpdate
import nl.sbase.pulse.UPDATE_STEPS

/** How far the update of the machine is: `update-progress.tsx`. */
@Composable
internal fun UpdateProgress(update: SystemUpdate) {
    var log by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp)) {
        Line()
        if (update.isRunning) Steps(update)
        if (update.status == "success") Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.positive)
            Text(t(if (update.phase == "nothing") "Niets bij te werken" else "Bijgewerkt"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium))
        }
        if (update.status == "failed") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Lucide.CircleAlert, null, Modifier.padding(top = 2.dp).size(16.dp), tint = Sb.colors.danger)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(t("Bijwerken mislukt"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.danger)
                Text(update.error ?: t("Onbekende fout"), style = Sb.type.text, color = Sb.colors.danger.copy(alpha = 0.9f))
            }
        }
        Column {
            val turn by animateFloatAsState(if (log) 180f else 0f, tween(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut), label = "chevron")
            Row(
                Modifier.offset(x = (-8).dp).tap(shape = Small) { log = !log }.heightIn(min = 44.dp).padding(horizontal = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
                Text(t(if (log) "Log verbergen" else "Log tonen"), style = Sb.type.text, color = Sb.colors.muted)
            }
            if (log) Log(update.log.takeLast(LINES))
        }
    }
}

private const val LINES = 200

@Composable
private fun Log(lines: List<String>) {
    val scroll = rememberScrollState()
    LaunchedEffect(lines.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    SelectionContainer {
        Text(
            if (lines.isEmpty()) t("Nog geen uitvoer.") else lines.joinToString("\n"),
            Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(max = 224.dp).background(Tw.black, Small).verticalScroll(scroll).padding(12.dp),
            style = Sb.type.small.copy(fontFamily = Fonts.mono, lineHeight = 1.625.em), color = Sb.colors.muted,
        )
    }
}

@Composable
private fun Steps(update: SystemUpdate) {
    val current = UPDATE_STEPS.indexOfFirst { it.first == update.phase }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        UPDATE_STEPS.forEachIndexed { index, (_, label) ->
            val isDone = index < current
            val isActive = index == current
            Row(Modifier.heightIn(min = 24.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Box(
                    Modifier.size(16.dp).border(1.dp, if (isActive) Sb.colors.accent else Tw.white.copy(alpha = if (isDone) 0.3f else 0.15f), CircleShape),
                    Alignment.Center,
                ) {
                    if (isDone) Icon(Lucide.Check, null, Modifier.size(10.dp), tint = Sb.colors.muted)
                    if (isActive) Beat()
                }
                Text(
                    t(label), style = Sb.type.text.copy(fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal),
                    color = if (isActive) Sb.colors.text else Sb.colors.muted.copy(alpha = if (isDone) 1f else 0.6f),
                )
            }
        }
    }
    if (current < 0) Text(t("Bezig met voorbereiden..."), style = Sb.type.text, color = Sb.colors.muted)
    update.progress?.takeIf { it.total > 0 }?.let { progress ->
        val part = (progress.current.toFloat() / progress.total).coerceIn(0f, 1f)
        val width by animateFloatAsState(part, tween(if (Sb.reducedMotion) 0 else 300, easing = Motion.InOut), label = "progress")
        val accent = Sb.colors.accent
        val track = Tw.white.copy(alpha = 0.1f)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(
                Modifier.weight(1f).height(6.dp).clip(CircleShape).semantics {
                    contentDescription = t("Voortgang systeemupdate")
                    progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f)
                },
            ) {
                drawRect(track)
                drawRoundRect(accent, size = Size(size.width * width, size.height), cornerRadius = CornerRadius(size.height / 2))
            }
            Text("${progress.current}/${progress.total}", style = Sb.type.small.copy(fontFamily = Fonts.mono), color = Sb.colors.muted)
        }
    }
}

/** `animate-pulse`. */
@Composable
private fun Beat() {
    val seen = if (Sb.reducedMotion) null else rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 0.5f, infiniteRepeatable(tween(1_000, easing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)), RepeatMode.Reverse), label = "pulse",
    )
    Box(Modifier.size(6.dp).graphicsLayer { alpha = seen?.value ?: 1f }.background(Sb.colors.accent, CircleShape))
}
