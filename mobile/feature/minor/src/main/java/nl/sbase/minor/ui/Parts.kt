package nl.sbase.minor.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Github
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.hex
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.minor.Criterion
import nl.sbase.minor.Evidence
import nl.sbase.minor.NOT_RATED
import nl.sbase.minor.Sprint
import nl.sbase.minor.SprintInfo
import nl.sbase.minor.SprintStatus
import nl.sbase.minor.StoryStatus
import nl.sbase.minor.StoryType
import nl.sbase.minor.outcomeShort

internal val Violet = Color(0xFFB3B1FF)
internal val Busy = Color(0xFF7DB7FF)

/** The colour of a story type, light enough to read on black. */
internal fun typeColor(type: StoryType): Color {
    val color = if (type.color == "brand") Color(0xFF00E3A4) else hex(type.color, Color(0xFF71717A))
    return if (color.luminance() < 0.2f) lerp(color, Color.White, 0.35f) else color
}

@Composable
internal fun statusColor(status: StoryStatus) = when (status) {
    StoryStatus.Todo -> Sb.colors.muted
    StoryStatus.InProgress -> Busy
    StoryStatus.Done -> Sb.colors.accent
}

@Composable
internal fun levelColor(level: String) = when (level) {
    "V" -> Sb.colors.accent
    "NV", "O" -> Sb.colors.danger
    else -> Sb.colors.muted
}

internal fun day(value: String) = Dates.day(value)?.let(Dates::short) ?: value
internal fun period(sprint: SprintInfo) = "${day(sprint.startDate)} t/m ${day(sprint.endDate)}"

@Composable
internal fun SprintPill(status: SprintStatus) =
    Pill(t("minor.sprintStatus.${status.key}"), color = if (status == SprintStatus.Active) Sb.colors.accent else Sb.colors.muted)

@Composable
internal fun TypeBadge(type: StoryType, modifier: Modifier = Modifier, name: Boolean = false) {
    val color = typeColor(type)
    Text(
        if (name) type.name else type.code,
        modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 3.dp),
        style = Sb.type.tiny, color = color, maxLines = 1,
    )
}

/** The status of a story; a tap opens the three choices. */
@Composable
internal fun StatusButton(status: StoryStatus, onSelect: (StoryStatus) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val color by animateColorAsState(statusColor(status), label = "status")
    Box(modifier) {
        Row(
            Modifier.heightIn(min = 48.dp).tap(label = "${t("Status")}: ${t(status.text)}", shape = CircleShape) { open = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(start = 10.dp, end = 7.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).background(color, CircleShape))
                Text(t(status.text), style = Sb.type.label, color = color)
                Icon(Lucide.ChevronDown, null, Modifier.size(14.dp), tint = color)
            }
        }
        SbMenu(open, { open = false }, StoryStatus.entries.map { option ->
            MenuItem(t(option.text), if (option == status) Lucide.Check else null) {
                if (option == StoryStatus.Done) haptics.confirm() else haptics.tick()
                onSelect(option)
            }
        })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Outcomes(numbers: List<Int>, modifier: Modifier = Modifier, names: Boolean = false) {
    if (numbers.isEmpty()) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (number in numbers.sorted()) Pill(if (names) "LU $number · ${t(outcomeShort(number))}" else "LU $number", color = Violet)
    }
}

/** A box that can be ticked, with its text struck through when done. */
@Composable
internal fun CriterionRow(item: Criterion, number: Int, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val fill by animateColorAsState(if (item.isCompleted) Sb.colors.accent else Color.Transparent, label = "box")
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .tap(role = Role.Checkbox, label = null) {
                if (item.isCompleted) haptics.tick() else haptics.confirm()
                onToggle(!item.isCompleted)
            }
            .padding(start = if (item.indent > 0) 26.dp else 0.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.padding(top = 1.dp).size(20.dp).clip(RoundedCornerShape(6.dp)).background(fill)
                .border(1.5.dp, if (item.isCompleted) Sb.colors.accent else Sb.colors.subtle, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) { if (item.isCompleted) Icon(Lucide.Check, t("Voltooid"), Modifier.size(14.dp), tint = Sb.colors.onAccent) }
        Text(
            (if (item.indent > 0) "↳ " else "$number. ") + item.text, Modifier.weight(1f), style = Sb.type.text,
            color = if (item.isCompleted) Sb.colors.muted else Sb.colors.text,
            textDecoration = if (item.isCompleted) TextDecoration.LineThrough else null,
        )
    }
}

internal fun evidenceName(type: String) = when (type) {
    "github" -> "GitHub"
    "document" -> "Document"
    "app" -> "Live URL"
    else -> "Link"
}

internal fun evidenceIcon(type: String) = when (type) {
    "github" -> Lucide.Github
    "document" -> Lucide.FileText
    "app" -> Lucide.Globe
    else -> Lucide.Link
}

@Composable
internal fun EvidenceRow(item: Evidence, onOpen: () -> Unit, trailing: @Composable () -> Unit = { Icon(Lucide.ExternalLink, null, Modifier.size(16.dp), tint = Sb.colors.subtle) }) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(onTap = onOpen),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(evidenceIcon(item.type), null, Modifier.size(18.dp), tint = Violet)
        Column(Modifier.weight(1f)) {
            Text(item.title, style = Sb.type.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(t(evidenceName(item.type)), style = Sb.type.tiny, color = Sb.colors.muted)
        }
        trailing()
    }
}

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Sb.type.label, color = Sb.colors.muted)

/** A quiet coloured note. */
@Composable
internal fun Notice(color: Color, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.controlRadius)).background(color.copy(alpha = 0.1f)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp), content = content,
)

/** Text that saves itself while typing, when the field is left and when the screen closes. */
@Composable
internal fun SavedField(
    value: String,
    onSave: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    hint: String? = null,
    minLines: Int = 1,
    maxLines: Int = 30,
    singleLine: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
) {
    var text by remember { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(value) }
    val save by rememberUpdatedState { if (text != saved) { saved = text; onSave(text) } }
    LaunchedEffect(value) {
        if (!focused || text == saved) text = value
        saved = value
    }
    LaunchedEffect(text) {
        if (!focused) return@LaunchedEffect
        delay(800)
        save()
    }
    DisposableEffect(Unit) { onDispose { if (focused) save() } }
    SbField(
        text, { text = it }, label,
        modifier.onFocusChanged {
            if (focused && !it.isFocused) save()
            focused = it.isFocused
        },
        placeholder = placeholder, hint = hint, singleLine = singleLine, minLines = minLines, maxLines = if (singleLine) 1 else maxLines, keyboard = keyboard,
    )
}

internal fun sprintName(sprint: Sprint) = sprint.name.ifBlank { "Sprint ${sprint.sprintNumber}" }
