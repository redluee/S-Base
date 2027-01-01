package nl.sbase.lists.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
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
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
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
fun QuickAddSheet(request: AddRequest, onClose: () -> Unit) {
    val list = LocalHere.current.index.list(request.listId)
    if (list == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    SbSheet(onClose) { QuickAdd(list, request) }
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(ListLook.icon(list.icon), null, Modifier.size(16.dp), tint = list.tone)
            Text(t("lists.add.title", "name" to list.name), Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            AnimatedVisibility(added > 0) {
                Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Check, null, Modifier.size(15.dp), tint = list.tone)
                    Text(t("lists.add.added", "count" to added), style = Sb.type.label, color = Sb.colors.muted)
                }
            }
        }
        AnimatedContent(pasted, label = "paste") { lines ->
            if (lines != null) PastedLines(lines, { pasted = null }) {
                add(lines)
                pasted = null
            } else {
                AddField(text, t("lists.add.placeholder.${list.kind}"), list, focus, submit) { next ->
                    // One more character that is a line break is the Enter key; more at once was pasted.
                    when {
                        '\n' !in next -> text = next.take(Limits.TITLE)
                        next.length == text.length + 1 -> submit()
                        else -> pastedLines(next).let { if (it != null) pasted = it else text = next.replace('\n', ' ').trim().take(Limits.TITLE) }
                    }
                }
            }
        }
        if (pasted == null) Recognised(if (text.isBlank()) null else parseFor(list, text))
        if (list.style == Style.STAGES) {
            ChipRow(padding = PaddingValues(0.dp)) {
                for (value in Status.all) SbChip(t("lists.status.$value"), status == value, { status = value }, color = list.tone)
            }
        } else if (groups.isNotEmpty()) {
            ChipRow(Modifier.semantics { contentDescription = t("lists.add.where") }, PaddingValues(0.dp)) {
                SbChip(t("lists.group.none"), groupId == null, { groupId = null }, color = list.tone)
                for (group in groups) SbChip(group.name, groupId == group.id, { groupId = group.id }, color = list.tone)
            }
        }
    }
}

@Composable
private fun AddField(text: String, hint: String, list: SList, focus: FocusRequester, onSubmit: () -> Unit, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Sb.colors.raised, RoundedCornerShape(24.dp)).padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            text, onChange,
            Modifier.weight(1f).focusRequester(focus).padding(vertical = 15.dp).semantics { contentDescription = hint },
            textStyle = Sb.type.text.copy(color = Sb.colors.text, fontSize = Sb.type.title.fontSize), maxLines = 6, cursorBrush = SolidColor(list.tone),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmit() }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) Text(hint, style = Sb.type.text.copy(fontSize = Sb.type.title.fontSize), color = Sb.colors.muted, maxLines = 1)
                    field()
                }
            },
        )
        SbIconButton(
            Lucide.ArrowUp, t("lists.add.submit"), onSubmit, Modifier.padding(vertical = 4.dp),
            tint = Sb.colors.onAccent, fill = list.tone.copy(alpha = if (text.isBlank()) 0.35f else 1f), enabled = text.isNotBlank(),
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
    AnimatedVisibility(facts.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("lists.app.recognised"), style = Sb.type.small, color = Sb.colors.subtle)
            for ((icon, fact) in facts) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(14.dp), tint = Sb.colors.muted)
                Text(fact, style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PastedLines(lines: List<String>, onCancel: () -> Unit, onAdd: () -> Unit) {
    Inset(padding = PaddingValues(14.dp)) {
        Text(t("lists.add.pasteCount", "count" to lines.size), style = Sb.type.text)
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (line in lines.take(6)) Text(line, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (lines.size > 6) Text(t("lists.add.pasteMore", "count" to lines.size - 6), style = Sb.type.small, color = Sb.colors.subtle)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t("lists.add.pasteCancel"), onCancel, Modifier.weight(1f), ButtonKind.Outline, compact = true)
            SbButton(t("lists.add.pasteConfirm", "count" to lines.size), onAdd, Modifier.weight(1f), ButtonKind.Primary, compact = true)
        }
    }
}
