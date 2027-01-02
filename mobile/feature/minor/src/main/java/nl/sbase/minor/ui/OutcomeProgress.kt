package nl.sbase.minor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.Flow
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.minor.DashboardStats
import nl.sbase.minor.LearningOutcome
import nl.sbase.minor.TOTAL_REQUIRED_PASSES
import nl.sbase.minor.passProgress

/** `dashboard-lu-progress.tsx`: what is certain and what is expected, in total and per learning outcome. */
@Composable
internal fun OutcomeProgress(stats: DashboardStats) {
    val ink = LocalInk.current
    val official = passProgress(stats.officialPasses)
    val projected = passProgress(stats.projectedPasses)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Heading(t("Leeruitkomsten & Voortgang"))
        Panel(padding = PaddingValues(20.dp), gap = 16.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(ink.brand.copy(alpha = 0.1f), Inner).border(1.dp, ink.brand.copy(alpha = 0.2f), Inner), Alignment.Center) {
                    Icon(Lucide.GraduationCap, null, Modifier.size(20.dp), tint = ink.brand)
                }
                Flow(Modifier.weight(1f), 8.dp, 2.dp) {
                    Text(t("Totale Voortgang Portfolio"), style = type(14, 600), color = ink.white)
                    val reached = official.allMinimumsMet && official.totalTargetMet
                    Text(
                        (if (reached) t("Doel Bereikt!") else "${percent(official.total)}% ${t("compleet")}").uppercase(),
                        Modifier.background(if (reached) ink.brand.copy(alpha = 0.1f) else ink.zinc800, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                        style = type(10, 600), color = if (reached) ink.brand else ink.zinc300,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Total(t("Officieel behaald"), official.total, ink.brand)
                Total(t("Prognose"), projected.total, ink.emerald400)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TwoBars(official.total.toFloat() / TOTAL_REQUIRED_PASSES, projected.total.toFloat() / TOTAL_REQUIRED_PASSES)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Legend(ink.brand, t("Officieel toegekend"))
                    Legend(ink.brand.copy(alpha = 0.3f), t("Verwacht (inclusief actief)"))
                }
            }
            Line()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pair in LearningOutcome.entries.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (outcome in pair) OutcomeTile(outcome, stats.officialPasses[outcome.number] ?: 0, stats.projectedPasses[outcome.number] ?: 0, Modifier.weight(1f))
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Total(label: String, count: Int, color: Color) = Column {
    Text(label, style = mono(11), color = LocalInk.current.zinc500)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$count", Modifier.alignByBaseline(), style = mono(16, 700), color = color)
        Text("/ $TOTAL_REQUIRED_PASSES", Modifier.alignByBaseline(), style = mono(12, 700), color = LocalInk.current.zinc500)
    }
}

@Composable
private fun Legend(color: Color, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
    Text(text, style = type(11), color = LocalInk.current.zinc500)
}

/** What is certain, glowing, on top of what is expected. */
@Composable
private fun TwoBars(certain: Float, expected: Float) {
    val ink = LocalInk.current
    val spec = tween<Float>(if (Sb.reducedMotion) 0 else 500, easing = Motion.InOut)
    val sure = animateFloatAsState(certain.coerceIn(0f, 1f), spec, label = "certain")
    val maybe = animateFloatAsState(expected.coerceIn(0f, 1f), spec, label = "expected")
    Box(
        Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(ink.zinc950).border(1.dp, ink.edge, CircleShape).drawBehind {
            val inset = 3.dp.toPx()
            val room = size.width - 2 * inset
            val height = size.height - 2 * inset
            fun bar(part: Float, color: Color, extra: Float = 0f) {
                if (part > 0f) drawRoundRect(
                    color, Offset(inset - extra, inset - extra), Size(room * part + 2 * extra, height + 2 * extra), CornerRadius(height / 2 + extra),
                )
            }
            bar(maybe.value, ink.brand.copy(alpha = 0.2f))
            for (ring in 1..3) bar(sure.value, Color(0xFF00E3A4).copy(alpha = 0.1f), ring * 2.dp.toPx())
            bar(sure.value, ink.brand)
        },
    )
}

@Composable
private fun OutcomeTile(outcome: LearningOutcome, count: Int, expected: Int, modifier: Modifier) {
    val ink = LocalInk.current
    val isMet = count >= outcome.target
    val willBeMet = expected >= outcome.target
    val pending = expected > count
    val (fill, edge, color) = when {
        isMet -> Triple(ink.brand.copy(alpha = 0.1f), ink.brand.copy(alpha = 0.3f), ink.brand)
        willBeMet -> Triple(ink.emerald950.copy(alpha = 0.2f), Tw.emerald500.copy(alpha = 0.3f), ink.zinc200)
        pending -> Triple(ink.zinc950.copy(alpha = 0.6f), Tw.emerald500.copy(alpha = 0.2f), ink.zinc300)
        else -> Triple(ink.zinc950.copy(alpha = 0.4f), ink.faint, ink.zinc400)
    }
    Row(
        modifier.background(fill, Inner).border(1.dp, edge, Inner).padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { contentDescription = "LU ${outcome.number}, ${t(outcome.short)}: $count van ${outcome.target}, prognose $expected" },
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        if (isMet) Icon(Lucide.Check, null, Modifier.size(14.dp), tint = ink.brand)
        else Box(
            Modifier.size(6.dp).drawBehind { if (pending) drawCircle(Color(0x3334D399), size.minDimension) }.background(if (pending) ink.emerald400 else ink.zinc600, CircleShape),
        )
        Text("LU ${outcome.number}", Modifier.weight(1f), style = mono(12, 600), color = color)
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = if (isMet) ink.brand else ink.white, fontWeight = if (isMet) FontWeight.Bold else null)) { append("$count") }
            append("/${outcome.target}")
        }, style = mono(11), color = ink.zinc500)
    }
}
