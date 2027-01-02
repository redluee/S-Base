package nl.sbase.cashflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import kotlin.String
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

data class Stat(
    val look: Look,
    val label: String,
    val amount: Double? = null,
    /** For what is not an amount of money. */
    val value: String = "",
    val note: String? = null,
    val noteDanger: Boolean = false,
    val count: String? = null,
    /** Null when it cannot be chosen. */
    val selected: Boolean? = null,
    val faint: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/** Figures that belong together on one surface, two next to each other: `stat-panel.tsx`. */
@Composable
fun StatGrid(stats: List<Stat>, modifier: Modifier = Modifier, fill: Color = rowFill()) = BoxWithConstraints(
    modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(fill).padding(8.dp),
) {
    val cell = (maxWidth - 4.dp) / 2
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (pair in stats.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (stat in pair) StatCell(stat, cell) }
    }
}

@Composable
private fun StatCell(stat: Stat, width: Dp) {
    val shape = RoundedCornerShape(16.dp)
    val chosen = stat.selected == true
    val fill by animateColorAsState(Sb.colors.text.copy(alpha = if (chosen) 0.08f else 0f), tween(150, easing = Motion.InOut), label = "chosen")
    val bar by animateFloatAsState(if (chosen) 1f else 0f, tween(560, easing = Motion.FinOut), label = "bar")
    Box(
        Modifier.width(width)
            .then(if (stat.onClick != null) Modifier.tap(shape = shape, scale = 0.96f, onTap = stat.onClick) else Modifier)
            .background(fill, shape)
            .then(if (stat.selected != null) Modifier.semantics { stateDescription = t(if (chosen) "cashflow.app.on" else "cashflow.app.off") } else Modifier),
    ) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = if (stat.selected != null) 12.dp else 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(stat.look.icon, null, Modifier.size(18.dp), tint = stat.look.hue.color)
                Text(stat.label, Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (stat.count != null) Text(stat.count, style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
            }
            // Figures are large already: two next to each other have no room to grow along with the letters.
            val scale = LocalDensity.current.fontScale
            val style = figures(24).copy(fontSize = ((width.value * 0.135f).coerceIn(15f, 24f) * minOf(scale, 1.1f) / scale).sp, lineHeight = 1.15.em, letterSpacing = (-0.015).em)
            val color = if (stat.faint) Sb.colors.subtle else FinColors.strong
            if (stat.amount != null) Amount(stat.amount, style = style, color = color) else Text(stat.value, style = style, color = color)
            if (stat.note != null) Text(stat.note, style = Sb.type.label, color = if (stat.noteDanger) Sb.colors.danger else Sb.colors.muted)
        }
        if (stat.selected != null) Box(
            Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 4.dp).fillMaxWidth().height(3.dp).graphicsLayer {
                scaleX = bar
                transformOrigin = TransformOrigin(0f, 0.5f)
            }.background(stat.look.hue.color, CircleShape),
        )
    }
}

/** A share as a bar that widens from the left and slides to its next value. */
@Composable
fun ShareBar(share: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp, track: Color = Sb.colors.raised) {
    val part = animateFloatAsState(share.coerceIn(0f, 1f), if (Sb.reducedMotion) snap() else tween(560, easing = Motion.FinOut), label = "share")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        Box(
            Modifier.fillMaxSize().comesIn(Entrance.Widen).drawBehind {
                if (part.value > 0f) drawRoundRect(color, size = Size(maxOf(size.width * part.value, size.height), size.height), cornerRadius = CornerRadius(size.height / 2))
            },
        )
    }
}

/** One line above everything else for what has to be dealt with, leading to where that is done. */
@Composable
fun Attention(text: String, modifier: Modifier = Modifier, soon: Boolean = false, onClick: () -> Unit) {
    val ink = if (soon) Hue.Yellow.color else Sb.colors.danger
    Row(
        modifier.fillMaxWidth().tap(shape = RoundedCornerShape(16.dp), scale = 0.96f, onTap = onClick)
            .background(if (soon) rowFill() else Sb.colors.dangerSurface).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.CircleAlert, null, Modifier.size(20.dp), tint = ink)
        Text(text, Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 1.4.em), color = if (soon) Sb.colors.text else FinColors.dangerText)
        Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = ink)
    }
}
