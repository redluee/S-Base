package nl.sbase.cashflow

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import kotlin.Int
import kotlin.String
import kotlinx.coroutines.flow.filter
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

/** What was spent and what the money went to. A tap on a category shows only its expenses, a second tap all of them again. */
@Composable
internal fun Spent(label: String, total: Double, groups: List<ExpenseGroup>, chosen: String, lookOf: (String) -> Look, modifier: Modifier, onChoose: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, if (Sb.reducedMotion) snap() else tween(450, easing = Motion.Pop), label = "chevron")
    val highest = groups.maxOfOrNull { it.total }?.coerceAtLeast(0.0) ?: 0.0
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Hue.Violet.color.copy(alpha = 0.12f))) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (groups.isEmpty()) 16.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Hint(label, color = Sb.colors.subtle)
                Amount(total, style = Sb.type.figure.copy(fontSize = 30.sp, lineHeight = 1.1.em, letterSpacing = (-0.02).em), color = FinColors.strong)
            }
            if (groups.any { it.total > 0 }) SpentParts(groups, chosen, lookOf)
        }
        if (groups.isEmpty()) return@Column
        Row(
            Modifier.fillMaxWidth().tap(shape = RectangleShape, scale = 1f) { open = !open }
                .semantics { stateDescription = t(if (open) "cashflow.app.opened" else "cashflow.app.folded") }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(t("cashflow.perCategory"), Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        }
        if (open) Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp)) {
            groups.forEachIndexed { index, group ->
                CategoryRow(group, lookOf(group.key), group.key == chosen, if (highest > 0) (group.total / highest).toFloat() else 0f, index, onChoose)
            }
        }
    }
}

/** All of it as one bar, in which each category has its own part. The parts slide to their next width. */
@Composable
private fun SpentParts(groups: List<ExpenseGroup>, chosen: String, lookOf: (String) -> Look) {
    val parts = groups.filter { it.total > 0 }
    val whole = parts.sumOf { it.total }
    val spec = tween<Float>(560, easing = Motion.FinOut)
    Row(Modifier.fillMaxWidth().height(12.dp).comesIn(Entrance.Widen).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (group in parts) key(group.key) {
            val share by animateFloatAsState((group.total / whole).toFloat(), if (Sb.reducedMotion) snap() else spec, label = "part")
            val strength by animateFloatAsState(if (chosen.isEmpty() || group.key == chosen) 1f else 0.25f, if (Sb.reducedMotion) snap() else spec, label = "strength")
            Box(Modifier.weight(share.coerceAtLeast(0.011f)).fillMaxHeight().graphicsLayer { alpha = strength }.background(lookOf(group.key).hue.color))
        }
    }
}

@Composable
private fun CategoryRow(group: ExpenseGroup, look: Look, active: Boolean, share: Float, index: Int, onChoose: (String) -> Unit) = Row(
    Modifier.comesIn(Entrance.Row, minOf(index, 12) * 28, always = true).fillMaxWidth()
        .tap(shape = RoundedCornerShape(14.dp), scale = 0.96f) { onChoose(if (active) "" else group.key) }
        .background(if (active) Sb.colors.text.copy(alpha = 0.08f) else Color.Transparent)
        .semantics { selected = active }.heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    RowIcon(look)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                group.key, Modifier.weight(1f).alignByBaseline(), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(euro(group.total), Modifier.alignByBaseline(), style = figures(14))
        }
        ShareBar(share, look.hue.color, track = Sb.colors.text.copy(alpha = 0.08f))
    }
}
