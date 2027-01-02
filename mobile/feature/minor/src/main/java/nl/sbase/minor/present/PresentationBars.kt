package nl.sbase.minor.present

import nl.sbase.minor.ui.tw
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCw
import com.composables.icons.lucide.StickyNote
import com.composables.icons.lucide.X
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap
import nl.sbase.minor.SprintFull
import nl.sbase.minor.ui.Control
import nl.sbase.minor.ui.Glyph
import nl.sbase.minor.ui.Inner
import nl.sbase.minor.ui.Outer
import nl.sbase.minor.ui.Tag
import nl.sbase.minor.ui.eased
import nl.sbase.minor.ui.mono
import nl.sbase.minor.ui.type

private val Shade = Color(0xE618181B)
private val Edge = Color(0x1AFFFFFF)

/** How far the presentation is, along the top of the screen. */
@Composable
internal fun Progress(part: Float, accent: Color) {
    val shown = animateFloatAsState(part, tween(if (Sb.reducedMotion) 0 else 300, easing = Motion.InOut), label = "progress")
    Spacer(Modifier.fillMaxWidth().height(4.dp).drawBehind {
        drawRect(Color(0x0DFFFFFF))
        val width = size.width * shown.value
        if (width > 0f) {
            for (ring in 1..4) drawRect(accent.copy(alpha = 0.08f), size = size.copy(width + ring * 2.dp.toPx(), size.height + ring * 2.dp.toPx()))
            drawRect(accent, size = size.copy(width = width))
        }
    })
}

@Composable
internal fun TopBar(sprint: SprintFull, onOverview: () -> Unit, onTurn: () -> Unit, onClose: () -> Unit) = Row(
    Modifier.fillMaxWidth().safeDrawingPadding().padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Tag(sprint.sprintNumber, color = Color.White, fill = Color(0xCC18181B), edge = Edge, size = 12, shape = Control, horizontal = 10.dp, vertical = 4.dp)
    Spacer(Modifier.weight(1f))
    for ((icon, label, press) in listOf(
        Triple(Lucide.LayoutGrid, t("Klik voor overzicht"), onOverview), Triple(Lucide.RotateCw, t("minor.turn"), onTurn), Triple(Lucide.X, t("minor.stopPresenting"), onClose),
    )) Box(
        Modifier.size(44.dp).tap(shape = Control, onTap = press).background(Color(0xCC18181B), Control).border(1.dp, Edge, Control).semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(icon, null, Modifier.size(14.dp), tint = tw.zinc300) }
}

@Composable
internal fun BottomBar(index: Int, last: Int, accent: Color, onGo: (Int) -> Unit, onOverview: () -> Unit, more: @Composable () -> Unit) = Row(
    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp).background(Shade, Outer).border(1.dp, Edge, Outer).padding(horizontal = 12.dp, vertical = 8.dp),
    Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    BarButton(Lucide.ChevronLeft, t("Vorige dia"), null, 20.dp, index > 0) { onGo(index - 1) }
    Box(Modifier.tap(label = t("Klik voor overzicht"), shape = Control, onTap = onOverview).heightIn(min = 44.dp).padding(horizontal = 12.dp), Alignment.Center) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = accent)) { append(two(index + 1)) }
            append(" / ${two(last + 1)}")
        }, style = mono(12, 700), color = tw.zinc300)
    }
    BarButton(Lucide.ChevronRight, t("Volgende dia"), null, 20.dp, index < last) { onGo(index + 1) }
    more()
}

internal fun two(number: Int) = number.toString().padStart(2, '0')

/** A button of the bottom bar; [on] is its colour while what it opens is open. */
@Composable
internal fun BarButton(icon: ImageVector, label: String, on: Color? = null, size: Dp = 16.dp, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).alpha(if (enabled) 1f else 0.3f).tap(enabled, shape = Inner, onTap = onClick)
        .background((on?.copy(alpha = 0.15f) ?: Color.Transparent).eased(), Inner).semantics { contentDescription = label },
    Alignment.Center,
) { Icon(icon, null, Modifier.size(size), tint = (on ?: if (size > 16.dp) tw.zinc300 else tw.zinc400).eased()) }

@Composable
internal fun Notes(text: String, onClose: () -> Unit) = Row(
    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).widthIn(max = 768.dp).fillMaxWidth().background(Color(0xE60D0A02), Inner)
        .background(tw.amber500.copy(alpha = 0.1f), Inner).border(1.dp, tw.amber500.copy(alpha = 0.3f), Inner).padding(start = 14.dp, top = 14.dp, bottom = 14.dp),
    Arrangement.spacedBy(10.dp),
) {
    Icon(Lucide.StickyNote, null, Modifier.padding(top = 2.dp).size(16.dp), tint = tw.amber400)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text("${t("Presentator notities")}:", style = type(12, 700), color = tw.amber300)
        Text(text, style = type(12, line = 19.5), color = tw.amber200)
    }
    Glyph(Lucide.X, t("Sluiten"), onClose, tint = tw.amber400)
}
