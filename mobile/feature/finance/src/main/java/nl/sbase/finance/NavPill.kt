package nl.sbase.finance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.ChartLine
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Wallet
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb

private val icons: Map<FinanceTab, ImageVector> = mapOf(
    FinanceTab.Overview to Lucide.ChartLine, FinanceTab.Activity to Lucide.ArrowLeftRight, FinanceTab.Subscriptions to Lucide.Repeat,
    FinanceTab.Accounts to Lucide.Wallet, FinanceTab.Settings to Lucide.Settings,
)

/** The tabs of the module, floating over the page. */
@Composable
internal fun NavPill(tab: FinanceTab, onSelect: (FinanceTab) -> Unit, modifier: Modifier = Modifier) {
    val place by animateFloatAsState(tab.ordinal.toFloat(), if (Sb.reducedMotion) snap() else spring(0.72f, 420f), label = "nav")
    // Five labels next to each other have no room to grow with the text size of the phone.
    val labelSize = with(LocalDensity.current) { minOf(11.sp.toDp(), 12.dp).toSp() }
    BoxWithConstraints(
        modifier.widthIn(max = 460.dp).fillMaxWidth().height(64.dp).background(Fin.glass, CircleShape).border(1.dp, Fin.hairline, CircleShape)
            .padding(6.dp).semantics { contentDescription = t("finance.navigation") },
    ) {
        val width = maxWidth / FinanceTab.entries.size
        Box(Modifier.offset { IntOffset((width.toPx() * place).toInt(), 0) }.width(width).fillMaxHeight().background(Sb.colors.raised, CircleShape))
        Row {
            for (option in FinanceTab.entries) {
                val isOn = option == tab
                val tint by animateColorAsState(if (isOn) Sb.colors.accent else Sb.colors.muted, label = "navTint")
                Column(
                    Modifier.width(width).fillMaxHeight()
                        .selectable(isOn, remember { MutableInteractionSource() }, null, role = Role.Tab) { onSelect(option) },
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icons.getValue(option), null, Modifier.size(20.dp), tint = tint)
                    FittedText(
                        t("finance.nav.${option.key}"), Sb.type.tiny.copy(fontSize = labelSize, fontWeight = FontWeight.SemiBold),
                        if (isOn) Fin.strong else Sb.colors.muted, Modifier.padding(horizontal = 3.dp),
                    )
                }
            }
        }
    }
}
