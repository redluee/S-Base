package nl.sbase.finance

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.sbase.core.ui.icons.Settings
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.pressable

// The page behind it cannot be blurred as on the web, so less of it shows through.
private val glass get() = FinColors.glass.copy(alpha = 0.97f)

/** The icons of `bottom-nav.tsx`. */
private val icons: Map<FinanceTab, String> = mapOf(
    FinanceTab.Overview to "M3 17l5-6 4 4 9-10", FinanceTab.Activity to "M4 6h16M4 12h16M4 18h10",
    FinanceTab.Subscriptions to "M4.4 10.4A7.8 7.8 0 0 1 18.4 7M19 3v4.5h-4.5M19.6 13.6A7.8 7.8 0 0 1 5.6 17M5 21v-4.5h4.5",
    FinanceTab.Accounts to "M3 6h18v13H3ZM3 10.5h18", FinanceTab.Settings to "M4 7h9M17 7h3M15 4.5v5M4 17h3M11 17h9M9 14.5v5",
)

/** The tabs of the module, floating over the page. */
@Composable
internal fun NavPill(tab: FinanceTab, onSelect: (FinanceTab) -> Unit, modifier: Modifier = Modifier) {
    val place by animateFloatAsState(tab.ordinal.toFloat(), if (Sb.reducedMotion) snap() else tween(560, easing = Motion.Slide), label = "nav")
    // Five labels next to each other have no room to grow with the text size of the phone.
    val labelSize = with(LocalDensity.current) { minOf(11.sp.toDp(), 12.dp).toSp() }
    BoxWithConstraints(
        modifier.widthIn(max = 480.dp).fillMaxWidth().height(66.dp)
            .dropShadow(CircleShape, Shadow(radius = 40.dp, color = Color.Black.copy(alpha = if (Sb.colors.isLight) 0.16f else 0.5f), offset = DpOffset(0.dp, 16.dp)))
            .background(glass, CircleShape).border(1.dp, FinColors.divider, CircleShape)
            .padding(6.dp).semantics { contentDescription = t("finance.navigation") },
    ) {
        val width = maxWidth / FinanceTab.entries.size
        Box(Modifier.width(width).fillMaxHeight().graphicsLayer { translationX = size.width * place }.background(Sb.colors.accent, RoundedCornerShape(18.dp)))
        Row {
            for (option in FinanceTab.entries) {
                val isOn = option == tab
                val tint by animateColorAsState(if (isOn) Sb.colors.onAccent else Sb.colors.subtle, tween(300, easing = Motion.Ease), label = "navTint")
                val source = remember { MutableInteractionSource() }
                Column(
                    Modifier.width(width).fillMaxHeight().pressable(source).selectable(isOn, source, null, role = Role.Tab) { onSelect(option) },
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LineIcon(icons.getValue(option), tint, width = 2.3f)
                    FittedText(
                        t("finance.nav.${option.key}"),
                        Sb.type.tiny.copy(fontSize = labelSize, lineHeight = 1.2.em, letterSpacing = (-0.02).em, fontWeight = FontWeight.SemiBold), tint,
                        Modifier.padding(horizontal = 1.dp),
                    )
                }
            }
        }
    }
}
