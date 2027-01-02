package nl.sbase.lists.ui

import nl.sbase.core.ui.Accents
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Euro
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserRound
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Origin
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.lists.ItemInput
import nl.sbase.lists.Limits
import nl.sbase.lists.PriceRange
import nl.sbase.lists.SList
import nl.sbase.lists.Status
import nl.sbase.lists.Style
import nl.sbase.lists.domainOf
import nl.sbase.lists.formatRange
import nl.sbase.lists.parseFor
import nl.sbase.lists.parseLines
import nl.sbase.lists.pastedLines

@Composable
fun QuickAddSheet(request: AddRequest, origin: Origin?, onClose: () -> Unit) {
    val list = LocalHere.current.index.list(request.listId)
    if (list == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    SbSheet(onClose, origin = origin) { QuickAdd(list, request) }
}

/** Stays open: every line that is sent becomes an item and the field is ready for the next. */
@Composable
fun QuickAdd(list: SList, request: AddRequest, start: String = "") {
    val here = LocalHere.current
    val haptics = rememberHaptics()
    val groups = here.index.groupsOf(list.id)
    var text by rememberSaveable { mutableStateOf(start) }
    var pasted by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var groupId by rememberSaveable { mutableStateOf(request.groupId) }
    var status by rememberSaveable { mutableStateOf(request.status) }
    var added by rememberSaveable { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val add = { lines: List<String> ->
        val inputs = parseLines(list, lines)
        if (inputs.isNotEmpty()) {
            here.actions.createItems(list.id, inputs, groupId, if (list.style == Style.STAGES) status else Status.OPEN)
            added += inputs.size
            haptics.confirm()
        }
    }
    val submit = {
        if (text.isNotBlank()) add(listOf(text))
        text = ""
    }
    LaunchedEffect(pasted == null) {
        if (pasted == null) {
            withFrameNanos {}
            runCatching { focus.requestFocus() }
        }
    }
    SheetBody(8.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ListLook.icon(list.icon), null, Modifier.size(14.dp), tint = list.tone)
            Text(list.name, Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val seen by animateFloatAsState(if (added > 0) 1f else 0f, tween(150, easing = Motion.InOut), label = "added")
            if (added > 0) Row(
                Modifier.graphicsLayer { alpha = seen }.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Check, null, Modifier.size(14.dp), tint = list.tone)
                Text(t("lists.add.added", "count" to added), style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
            }
        }
        val lines = pasted
        if (lines != null) PastedLines(lines, list.tone, { pasted = null }) {
            add(lines)
            pasted = null
        } else {
            AddField(text, t("lists.add.placeholder.${list.kind}"), list.tone, focus, submit) { next ->
                // One more character that is a line break is the Enter key; more at once was pasted.
                when {
                    '\n' !in next -> text = next.take(Limits.TITLE)
                    next.length == text.length + 1 -> submit()
                    else -> pastedLines(next).let { if (it != null) pasted = it else text = next.replace('\n', ' ').trim().take(Limits.TITLE) }
                }
            }
            Recognised(if (text.isBlank()) null else parseFor(list, text))
        }
        if (list.style == Style.STAGES || groups.isNotEmpty()) ChipLine(t("lists.add.where"), Modifier.padding(bottom = 4.dp)) {
            if (list.style == Style.STAGES) for (value in Status.all) Chip(t("lists.status.$value"), status == value, { status = value })
            else {
                Chip(t("lists.group.none"), groupId == null, { groupId = null })
                for (group in groups) Chip(group.name, groupId == group.id, { groupId = group.id })
            }
        }
    }
}

@Composable
private fun AddField(text: String, hint: String, color: Color, focus: FocusRequester, onSubmit: () -> Unit, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        PlainField(
            text, onChange, hint, Modifier.weight(1f).focusRequester(focus), hint, height = 48.dp, fill = 0f, inset = 0.dp, maxLines = 6,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = onSubmit,
        )
        val ready = text.isNotBlank()
        SbIconButton(
            Lucide.ArrowUp, t("lists.add.submit"), onSubmit, Modifier.padding(bottom = 2.dp).graphicsLayer { alpha = if (ready) 1f else 0.3f }, tint = Accents.inkOn(color), fill = color,
            enabled = ready, size = 44.dp, iconSize = 20.dp,
        )
    }
}

/** What the line will become, while it is being typed. */
@Composable
private fun Recognised(input: ItemInput?) {
    val facts = listOfNotNull(
        input?.url?.let { Lucide.Link to domainOf(it).orEmpty() },
        input?.priceCents?.let { Lucide.Euro to formatRange(PriceRange(it, input.priceMaxCents ?: it)) },
        input?.author?.let { Lucide.UserRound to it },
    )
    if (facts.isEmpty()) return
    FlowRow(Modifier.enter(Entrance.FadeUp), horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Text(t("lists.app.recognised"), style = Sb.type.small, color = if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.7f))
        for ((icon, fact) in facts) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(14.dp), tint = Sb.colors.muted)
            Text(fact, style = Sb.type.small, color = Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PastedLines(lines: List<String>, color: Color, onCancel: () -> Unit, onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Sb.colors.text.copy(alpha = 0.06f), RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(t("lists.add.pasteCount", "count" to lines.size), style = Sb.type.text)
        Column {
            for (line in lines.take(6)) Text(line, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (lines.size > 6) Text(t("lists.add.pasteMore", "count" to lines.size - 6), style = Sb.type.small, color = Sb.colors.muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(t("lists.add.pasteCancel"), onCancel, Modifier.weight(1f))
            Pill(t("lists.add.pasteConfirm", "count" to lines.size), onAdd, Modifier.weight(1f), fill = color)
        }
    }
}
