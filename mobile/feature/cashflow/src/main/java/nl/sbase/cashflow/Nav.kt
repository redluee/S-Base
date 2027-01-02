package nl.sbase.cashflow

import androidx.compose.ui.graphics.nativeCanvas
import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Lucide
import kotlin.String
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics

/** How much of the bottom of a page the navigation covers, with the air around it. */
val NAV_ROOM = 80.dp

/** Keeps messages above a bar at the bottom of the page. */
@Composable
fun BarRoom(height: Dp) {
    val notices = LocalNotices.current
    DisposableEffect(notices, height) {
        notices.room = height
        onDispose { notices.room = 0.dp }
    }
}

/** The parts of cashflow, floating over the page. The thumb slides to the part that was chosen. */
@Composable
fun CashflowNav(current: Section, modifier: Modifier = Modifier, onChoose: (Section) -> Unit) {
    val haptics = rememberHaptics()
    var more by rememberSaveable { mutableStateOf(false) }
    val main = Section.entries.take(4)
    val index = main.indexOf(current).let { if (it < 0) main.size else it }
    val place by animateFloatAsState(index.toFloat(), if (Sb.reducedMotion) snap() else tween(560, easing = Motion.Slide), label = "thumb")
    BarRoom(NAV_ROOM - 4.dp)
    BoxWithConstraints(
        modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).widthIn(max = 480.dp).fillMaxWidth()
            .floating(Sb.colors.isLight).background(FinColors.glass, CircleShape).border(1.dp, Tw.white.copy(alpha = 0.06f), CircleShape).padding(6.dp)
            .semantics { contentDescription = t("cashflow.nav.label") },
    ) {
        val cell = maxWidth / (main.size + 1)
        Box(Modifier.offset { IntOffset((cell.toPx() * place).roundToInt(), 0) }.size(cell, 54.dp).background(Sb.colors.accent, RoundedCornerShape(27.dp)))
        Row(Modifier.selectableGroup()) {
            for (section in main) NavCell(section.look.icon, t(section.label), section == current, cell) {
                haptics.tick()
                onChoose(section)
            }
            NavCell(Lucide.Ellipsis, t("cashflow.nav.more"), current !in main, cell) {
                haptics.tick()
                more = true
            }
        }
    }
    if (more) MoreSections({ more = false }, onChoose)
}

@Composable
private fun NavCell(icon: ImageVector, label: String, chosen: Boolean, width: Dp, onTap: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val ink by animateColorAsState(if (chosen) Sb.colors.onAccent else Sb.colors.subtle, tween(300, easing = Motion.Ease), label = "ink")
    // Five names next to each other have no room for letters that are much larger.
    val scale = LocalDensity.current.fontScale
    val size = (width.value * 0.155f).coerceIn(9.5f, 11f) * minOf(scale, 1.1f) / scale
    Column(
        Modifier.size(width, 54.dp).pressable(source, 0.96f).selectable(chosen, source, null, role = Role.Tab, onClick = onTap),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = ink)
        Text(label, style = Sb.type.tiny.copy(fontSize = size.sp, fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun MoreSections(onClose: () -> Unit, onChoose: (Section) -> Unit) = Pane(onClose, t("cashflow.nav.more")) { close ->
    Group {
        for (section in Section.entries.drop(4)) Row(
            Modifier.rowTap {
                onChoose(section)
                close()
            }.heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(section.look)
            Column {
                Text(t(section.label), style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold))
                if (section == Section.Business) Hint(t("cashflow.nav.businessHint"))
            }
        }
    }
}

/** The soft shadow under what floats over a page: `0 16px 40px rgb(0 0 0 / 50%)`. */
private fun Modifier.floating(isLight: Boolean) = drawBehind {
    val paint = Paint().apply {
        color = android.graphics.Color.TRANSPARENT
        setShadowLayer(20.dp.toPx(), 0f, 16.dp.toPx(), if (isLight) 0x29141428 else 0x80000000.toInt())
    }
    drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, size.height / 2, size.height / 2, paint) }
}
