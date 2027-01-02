package nl.sbase.minor.ui

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Github
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareCheckBig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.Criterion
import nl.sbase.minor.Evidence
import nl.sbase.minor.Sprint
import nl.sbase.minor.SprintStatus
import nl.sbase.minor.Story
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.outcomeShort

internal fun sprintName(sprint: Sprint) = sprint.name.ifBlank { "Sprint ${sprint.sprintNumber}" }

/** `sprint-status-badge.tsx`. */
@Composable
internal fun SprintBadge(status: SprintStatus) {
    val ink = LocalInk.current
    val active = status == SprintStatus.Active
    Tag(
        t("minor.sprintStatus.${status.key}").uppercase(), color = if (active) ink.brand else if (status == SprintStatus.Planned) ink.zinc300 else ink.zinc400,
        fill = if (active) ink.brand.copy(alpha = 0.1f) else ink.zinc800, edge = if (active) ink.brand.copy(alpha = 0.2f) else ink.faint,
        isMono = false, weight = 600, horizontal = 10.dp,
    )
}

/** `story-type-badge.tsx`, in its sizes `sm` and `md`. */
@Composable
internal fun TypeBadge(type: StoryType, modifier: Modifier = Modifier, name: Boolean = false, large: Boolean = false) {
    val color = typeColor(type)
    Tag(
        if (name) type.name else type.code, modifier, LocalInk.current.readable(color), color.copy(alpha = 0.125f), color.copy(alpha = 0.25f),
        if (large) 12 else 10, !name, if (name) 600 else 700, Control, if (large) 10.dp else 6.dp, if (large) 4.dp else 2.dp,
    )
}

/** The number of a story or a sprint. */
@Composable
internal fun NumberBadge(text: String, modifier: Modifier = Modifier) = Tag(text, modifier, size = 12)

@Composable
internal fun statusColor(status: StoryStatus): Color = when (status) {
    StoryStatus.Todo -> LocalInk.current.zinc300
    StoryStatus.InProgress -> LocalInk.current.amber400
    StoryStatus.Done -> LocalInk.current.emerald400
}

/** The status of a story; a tap opens the three choices. */
@Composable
internal fun StatusSelect(status: StoryStatus, onSelect: (StoryStatus) -> Unit, modifier: Modifier = Modifier, title: String = "", shape: RoundedCornerShape = Control) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val ink = LocalInk.current
    val color = statusColor(status).eased()
    val tint = when (status) {
        StoryStatus.Done -> Tw.emerald500
        StoryStatus.InProgress -> Tw.amber500
        StoryStatus.Todo -> null
    }
    Box(modifier) {
        Row(
            Modifier.tap(shape = shape) { open = true }.semantics { contentDescription = "${t("Status")}: ${title.ifEmpty { t(status.text) }}" }
                .background((tint?.copy(alpha = 0.1f) ?: ink.zinc800).eased(), shape).border(1.dp, (tint?.copy(alpha = 0.3f) ?: ink.edge).eased(), shape)
                .heightIn(min = 44.dp).padding(start = 12.dp, end = 6.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            Text(t(status.text).uppercase(), style = type(16, 600), color = color, maxLines = 1)
            Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = color)
        }
        DarkMenu(open, { open = false }, StoryStatus.entries.map { option ->
            MenuItem(t(option.text), selected = option == status) {
                if (option == StoryStatus.Done) haptics.confirm() else haptics.tick()
                onSelect(option)
            }
        })
    }
}

@Composable
internal fun OutcomeChip(number: Int, size: Int = 10, color: Color = LocalInk.current.zinc400) = Tag(
    "LU $number", Modifier.semantics { contentDescription = "LU $number · ${t(outcomeShort(number))}" }, color, size = size, horizontal = 6.dp,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Flow(modifier: Modifier = Modifier, gap: Dp = 6.dp, row: Dp = gap, content: @Composable () -> Unit) =
    FlowRow(modifier, Arrangement.spacedBy(gap), Arrangement.spacedBy(row), Alignment.CenterVertically) { content() }

/** The learning outcomes of a story in full, as in its window. */
@Composable
internal fun OutcomeNames(numbers: List<Int>) = Flow(gap = 8.dp) {
    val brand = LocalInk.current.brand
    for (number in numbers.sorted()) Row(
        Modifier.background(brand.copy(alpha = 0.1f), Control).border(1.dp, brand.copy(alpha = 0.3f), Control).padding(horizontal = 12.dp, vertical = 5.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Lucide.SquareCheckBig, null, Modifier.size(14.dp), tint = brand)
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("LU $number") }
            withStyle(SpanStyle(color = brand.copy(alpha = 0.8f))) { append(" · ${t(outcomeShort(number))}") }
        }, style = type(12), color = brand)
    }
}

/** Criteria as checkboxes: `criteria-list.tsx`. */
@Composable
internal fun CriteriaList(items: List<Criterion>, accent: Color = LocalInk.current.brand, onToggle: (Criterion, Boolean) -> Unit) {
    val ink = LocalInk.current
    val haptics = rememberHaptics()
    if (items.isEmpty()) return Text(t("Geen criteria opgegeven."), Modifier.padding(vertical = 4.dp), style = type(14).copy(fontStyle = FontStyle.Italic), color = ink.zinc400)
    Column {
        items.forEachIndexed { index, item ->
            val isSub = item.indent > 0
            val done = item.isCompleted
            Row(
                Modifier.fillMaxWidth().then(if (isSub) Modifier.drawBehind { drawRect(accent.copy(alpha = 0.4f), Offset(8.dp.toPx(), 0f), Size(2.dp.toPx(), size.height)) } else Modifier)
                    .tap(shape = Control, role = Role.Checkbox) {
                        if (done) haptics.tick() else haptics.confirm()
                        onToggle(item, !done)
                    }
                    .semantics { toggleableState = if (done) ToggleableState.On else ToggleableState.Off }
                    .heightIn(min = 44.dp).padding(start = if (isSub) 24.dp else 0.dp, top = 8.dp, bottom = 8.dp),
                Arrangement.spacedBy(10.dp),
            ) {
                Icon(if (done) Lucide.SquareCheckBig else Lucide.Square, null, Modifier.padding(top = 2.dp).size(18.dp), tint = (if (done) accent else ink.zinc400).eased())
                Text(
                    buildAnnotatedString {
                        val line = if (done) TextDecoration.LineThrough else TextDecoration.None
                        withStyle(SpanStyle(fontFamily = Fonts.mono, fontSize = 12.sp, color = ink.zinc400, textDecoration = line)) { append(if (isSub) "↳" else "${index + 1}.") }
                        append("  ")
                        withStyle(SpanStyle(textDecoration = line)) { append(item.text) }
                    },
                    Modifier.weight(1f), style = type(14, line = 22.75), color = if (done) ink.zinc400 else ink.zinc200,
                )
            }
        }
    }
}

internal fun evidenceName(type: String) = when (type) {
    "github" -> "GitHub"
    "document" -> "Document"
    "app" -> "Live URL"
    else -> "Link"
}

internal fun evidenceIcon(type: String): ImageVector = when (type) {
    "github" -> Lucide.Github
    "document" -> Lucide.FileText
    "app" -> Lucide.Globe
    else -> Lucide.Link
}

/** Pieces of evidence as small links. */
@Composable
internal fun EvidenceLinks(items: List<Evidence>, onOpen: (Evidence) -> Unit) = Flow(gap = 8.dp) {
    val ink = LocalInk.current
    for (item in items) Row(
        Modifier.tap(shape = Control) { onOpen(item) }.background(ink.zinc950, Control).border(1.dp, ink.edge, Control).heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Lucide.ExternalLink, null, Modifier.size(14.dp), tint = ink.sky400)
        Text("(${t(evidenceName(item.type))}) ${item.title}", Modifier.widthIn(max = 260.dp), style = type(12), color = ink.sky400, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A coloured note with an icon. */
@Composable
internal fun Banner(icon: ImageVector?, color: Color, tint: Color, modifier: Modifier = Modifier, text: Color = color, content: @Composable ColumnScope.() -> Unit) = Row(
    modifier.fillMaxWidth().clip(Inner).background(tint.copy(alpha = 0.1f)).border(1.dp, tint.copy(alpha = 0.2f), Inner).padding(14.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = color)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides text) { content() }
    }
}

@Composable
internal fun Warning(icon: ImageVector?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Banner(icon, LocalInk.current.amber400, Tw.amber500, modifier, LocalInk.current.amber300, content)

/** The button that copies a thing and then shows for a moment that it did. */
@Composable
internal fun CopyButton(label: String, enabled: Boolean = true, framed: Boolean = false, onCopy: () -> Unit) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(2500)
        copied = false
    }
    val ink = LocalInk.current
    val press = {
        onCopy()
        copied = true
    }
    val icon = if (copied) Lucide.Check else Lucide.Copy
    val tint = if (copied) ink.brand else ink.zinc400
    if (framed) Push(null, press, icon = icon, label = label, enabled = enabled, iconTint = tint) else Glyph(icon, label, press, tint = tint, enabled = enabled)
}

/** "Als … wil ik … zodat …" of a story. */
@Composable
internal fun Narrative(story: Story, size: Int = 14, bright: Boolean = false) {
    val ink = LocalInk.current
    for ((label, value) in listOf("Als [rol]" to story.asA, "wil ik [wens]" to story.iWant, "zodat [doel]" to story.soThat)) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = ink.zinc400, fontWeight = FontWeight.SemiBold)) { append("${t(label)}: ") }
            append(value?.ifBlank { null } ?: "-")
        }, style = type(size, line = size * 1.625), color = if (bright) ink.zinc200 else ink.zinc300)
    }
}

internal val Story.hasNarrative get() = listOf(asA, iWant, soThat).any { !it.isNullOrBlank() }

/** One row of a card that is a list: the first and the last have the round corners, a line separates the others. */
@Composable
internal fun Modifier.slice(isFirst: Boolean, isLast: Boolean, fill: Color = LocalInk.current.zinc900.copy(alpha = 0.6f)): Modifier {
    val ink = LocalInk.current
    return fillMaxWidth().clipToBounds().drawBehind {
        val radius = 16.dp.toPx()
        val line = 1.dp.toPx()
        val top = if (isFirst) 0f else -2 * radius
        val height = size.height - top + if (isLast) 0f else 2 * radius
        drawRoundRect(fill, Offset(0f, top), Size(size.width, height), CornerRadius(radius))
        drawRoundRect(ink.edge, Offset(line / 2, top + line / 2), Size(size.width - line, height - line), CornerRadius(radius), Stroke(line))
        if (!isFirst) drawRect(ink.faint, Offset(line, 0f), Size(size.width - 2 * line, line))
    }
}
