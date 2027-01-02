package nl.sbase.recipes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.recipes.RECIPE_STATUSES
import nl.sbase.recipes.ratingText

internal class StatusLook(val fill: Color, val ink: Color)

/** `recipe-status.ts`: the small label, and the chosen button. */
@Composable
private fun badgeLook(status: String) = when (status) {
    "success" -> StatusLook(Sb.colors.positive.copy(alpha = if (Sb.colors.isLight) 0.1f else 0.2f), Sb.colors.positive)
    "needs tweak" -> StatusLook(if (Sb.colors.isLight) Tw.amber500.copy(alpha = 0.12f) else Color(0x4D7B3306), Tw.amber400)
    "failure" -> StatusLook(Sb.colors.danger.copy(alpha = 0.1f), Sb.colors.danger)
    "archived" -> StatusLook(Tw.zinc800, Tw.zinc400)
    else -> StatusLook(Sb.colors.muted, Tw.black)
}

@Composable
private fun chosenLook(status: String) = when (status) {
    "success" -> StatusLook(Sb.colors.positive, Sb.colors.onAccent)
    "needs tweak" -> StatusLook(Color(0xFFE17100), Color.Black)
    "failure" -> StatusLook(Sb.colors.danger, Color.White)
    else -> badgeLook(status)
}

/** `components/ui/badge.tsx`. */
@Composable
internal fun Badge(text: String, fill: Color, ink: Color, modifier: Modifier = Modifier, edge: Color = Color.Transparent, size: Int = 12) {
    Box(
        modifier.heightIn(min = 20.dp).background(fill, CircleShape).border(1.dp, edge, CircleShape).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Sb.type.small.copy(fontSize = size.sp, fontWeight = FontWeight.Medium, lineHeight = 1.2.em), color = ink, maxLines = 1) }
}

@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier, small: Boolean = false) {
    val look = badgeLook(status)
    Badge(t(status), look.fill, look.ink, modifier, if (small) Sb.colors.line else Color.Transparent, if (small) 10 else 12)
}

/** The statuses to choose from. In a form they are smaller and without a fill. */
@Composable
fun StatusChoices(status: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, form: Boolean = false) {
    val haptics = rememberHaptics()
    val gap = if (form) 6.dp else 8.dp
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap)) {
        for (option in RECIPE_STATUSES) StatusChoice(option, option == status, form) {
            if (option != status) {
                haptics.tick()
                onChange(option)
            }
        }
    }
}

@Composable
private fun StatusChoice(status: String, selected: Boolean, form: Boolean, onClick: () -> Unit) {
    val look = chosenLook(status)
    val quick = tween<Color>(150, easing = if (form) Motion.InOut else Motion.Out)
    val fill by animateColorAsState(if (selected) look.fill else if (form) Color.Transparent else Tw.zinc800.copy(alpha = 0.6f), quick, label = "status")
    val edge by animateColorAsState(if (selected) Color.Transparent else if (form) Sb.colors.line else Tw.zinc700, quick, label = "statusEdge")
    val ink by animateColorAsState(if (selected) look.ink else if (form) Sb.colors.muted else Sb.colors.text, quick, label = "statusInk")
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    Box(
        Modifier.tap(shape = shape, scale = if (form) 0.97f else 1.03f, onTap = onClick).background(fill, shape).border(1.dp, edge, shape)
            .semantics { this.selected = selected }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(t(status), style = (if (form) Sb.type.small else Sb.type.text).copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1) }
}

/** A round filter above a list. */
@Composable
internal fun FilterPill(text: String, selected: Boolean, count: Int = 0, onClick: () -> Unit) {
    val quick = tween<Color>(150, easing = Motion.InOut)
    val fill by animateColorAsState(if (selected) Sb.colors.accent else Color.Transparent, quick, label = "filter")
    val edge by animateColorAsState(if (selected) Sb.colors.accent else Sb.colors.line, quick, label = "filterEdge")
    val ink by animateColorAsState(if (selected) Sb.colors.onAccent else Sb.colors.muted, quick, label = "filterInk")
    val style = Sb.type.small.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em)
    Row(
        Modifier.tap(shape = CircleShape, scale = 1f, onTap = onClick).background(fill, CircleShape).border(1.dp, edge, CircleShape)
            .semantics { this.selected = selected }.defaultMinSize(44.dp, 44.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = style, color = ink, maxLines = 1)
        if (count > 0) Text("$count", style = style, color = ink.copy(alpha = 0.6f))
    }
}

/** What the list is sorted by. Choosing the same again turns it around. */
@Composable
internal fun <T> SortRow(options: List<Pair<T, String>>, sort: T, descending: Boolean, modifier: Modifier = Modifier, onChange: (T, Boolean) -> Unit) {
    ChipRow(modifier) {
        for ((option, text) in options) {
            val active = option == sort
            val quick = tween<Color>(150, easing = Motion.InOut)
            val shape = RoundedCornerShape(Sb.colors.controlRadius)
            val fill by animateColorAsState(Sb.colors.accent.copy(alpha = if (active) 0.15f else 0f), quick, label = "sort")
            val edge by animateColorAsState(Sb.colors.accent.copy(alpha = if (active) 0.3f else 0f), quick, label = "sortEdge")
            val ink by animateColorAsState(if (active) Sb.colors.accent else Sb.colors.muted, quick, label = "sortInk")
            Row(
                Modifier.tap(shape = shape, scale = 1f) { onChange(option, active && !descending) }.background(fill, shape).border(1.dp, edge, shape)
                    .semantics { selected = active }.heightIn(min = 44.dp).padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text, style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = ink, maxLines = 1)
                if (active) Text(if (descending) "↓" else "↑", style = Sb.type.title.copy(lineHeight = 1.em), color = ink)
            }
        }
    }
}

@Composable
private fun ChipRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)

/** An outline button of which the icon has a colour of its own. */
@Composable
internal fun TintButton(
    text: String, icon: ImageVector, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false,
) {
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    Row(
        modifier.graphicsLayer { alpha = if (enabled && !busy) 1f else 0.5f }.tap(enabled && !busy, shape = shape, onTap = onClick)
            .background(Sb.colors.inset).border(1.dp, Sb.colors.field, shape).heightIn(min = 44.dp).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Sb.colors.text, strokeWidth = 2.dp) else Icon(icon, null, Modifier.size(16.dp), tint = tint)
        Text(text, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RatingLabel(rating: Double, color: Color = Sb.colors.accent, size: Dp = 12.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Glyphs.Star, null, Modifier.size(size), tint = color)
        Text(ratingText(rating), style = Sb.type.small, color = color, maxLines = 1)
    }
}

/** The quiet title above a part of a page. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)

@Composable
internal fun FormLabel(text: String, modifier: Modifier = Modifier, isOptional: Boolean = false, isRequired: Boolean = false) {
    val danger = Sb.colors.danger
    val muted = Sb.colors.muted
    Text(
        buildAnnotatedString {
            append(text)
            if (isRequired) withStyle(SpanStyle(danger)) { append("  *") }
            if (isOptional) withStyle(SpanStyle(muted, fontWeight = FontWeight.Normal)) { append("  (${t("optional")})") }
        },
        modifier.clearAndSetSemantics { }, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em),
    )
}

/** A card of a form with its quiet title. */
@Composable
internal fun FormCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    SbCard(modifier) {
        SectionLabel(title, Modifier.padding(bottom = 16.dp))
        content()
    }
}

/** `components/ui/inline-alert.tsx`. */
@Composable
internal fun InlineAlert(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(Sb.colors.controlRadius)
    val color = Sb.colors.danger
    Text(
        text,
        modifier.fillMaxWidth().background(color.copy(alpha = 0.1f), shape).border(1.dp, color.copy(alpha = 0.2f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = Sb.type.text, color = color,
    )
}

/** A field that opens a menu. */
@Composable
internal fun <T> Choice(value: T, options: List<Pair<T, String>>, onSelect: (T) -> Unit, label: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        SbField(
            options.firstOrNull { it.first == value }?.second ?: value?.toString().orEmpty(), {}, label, readOnly = true, showLabel = false,
            trailing = { Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = Sb.colors.muted) },
        )
        Box(Modifier.matchParentSize().tap(label = label, scale = 1f) { open = true })
        SbMenu(open, { open = false }, options.map { (option, text) -> MenuItem(text, selected = option == value) { onSelect(option) } })
    }
}
