package nl.sbase.dashboard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChartNoAxesColumn
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.Lucide
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.OriginAnchor
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.pressable
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.Visibility
import nl.sbase.dashboard.show

/** `module-icon.tsx` with the corners of the start page. */
@Composable
internal fun Badge(module: AppModule, size: Dp) = Box(Modifier.size(size).clip(Squircle(size * 0.4f)).grain(), Alignment.Center) {
    ModuleBadge(module, size = size)
}

/** Badge, name and at most one button. */
@Composable
internal fun Header(module: AppModule, size: TileSize, detail: String? = null, button: (@Composable () -> Unit)? = null) {
    val small = size == TileSize.Small || size == TileSize.Compact
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (small) 8.dp else 10.dp), Alignment.CenterVertically) {
        Badge(module, if (small) 32.dp else 40.dp)
        Text(
            module.title, Modifier.weight(1f), style = Sb.type.title.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.025).em),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (detail != null) Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
        button?.invoke()
    }
}

/** A button in the corner of a tile: small to the eye and in the layout, 44dp for the finger. */
@Composable
internal fun TileButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) = Box(Modifier.size(20.dp), Alignment.Center) {
    Box(
        Modifier.requiredSize(44.dp).clickable(null, null, enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { Icon(icon, null, Modifier.size(16.dp), tint = Sb.colors.muted) }
}

/** The green dot that the window to add a task grows out of. */
@Composable
internal fun AddButton(anchor: OriginAnchor, enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val label = t("todo.add")
    Box(Modifier.size(28.dp), Alignment.Center) {
        Box(
            Modifier.requiredSize(44.dp).clickable(source, null, enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
            Alignment.Center,
        ) {
            Box(Modifier.size(28.dp).pressable(source, 0.95f).anchor(anchor).background(Sb.colors.accent, CircleShape), Alignment.Center) {
                val ink = Tw.zinc950
                Canvas(Modifier.size(16.dp)) {
                    val arm = size.width * 7 / 24
                    val stroke = size.width * 2.5f / 24
                    drawLine(ink, center - Offset(arm, 0f), center + Offset(arm, 0f), stroke, StrokeCap.Round)
                    drawLine(ink, center - Offset(0f, arm), center + Offset(0f, arm), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
internal fun VisibilityButton(module: AppModule, visibility: Visibility, enabled: Boolean, actions: TileActions) {
    var open by remember { mutableStateOf(false) }
    val name = t("dashboard.visibility.label", "module" to module.title)
    Box(Modifier.size(20.dp)) {
        TileButton(icon(visibility), name, enabled) { open = true }
        // Under the whole touch area of the button, as on the web.
        Box(Modifier.align(Alignment.Center).requiredSize(44.dp)) {
            if (open) Popover(name, 256.dp, { open = false }, atStart = true) {
                Column(Modifier.padding(6.dp)) {
                    for (choice in Visibility.entries) VisibilityRow(choice, choice == visibility, module.color) {
                        open = false
                        actions.show(module.id, choice)
                    }
                }
            }
        }
    }
}

private fun icon(visibility: Visibility) = when (visibility) {
    Visibility.All -> Lucide.Eye
    Visibility.Chart -> Lucide.ChartNoAxesColumn
    Visibility.None -> Lucide.EyeOff
}

@Composable
private fun VisibilityRow(choice: Visibility, chosen: Boolean, color: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (pressed) Color.White.copy(alpha = 0.07f) else Color.Transparent)
            .clickable(source, null, role = Role.RadioButton, onClick = onClick).semantics { selected = chosen }.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Icon(icon(choice), null, Modifier.size(18.dp), tint = Sb.colors.muted)
        Column(Modifier.weight(1f)) {
            Text(t("dashboard.visibility.${choice.key}"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium))
            Text(t("dashboard.visibility.${choice.key}Hint"), style = Sb.type.small, color = Sb.colors.muted)
        }
        if (chosen) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = color)
    }
}
