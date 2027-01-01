package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.ImagePlus
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Markdown
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap
import nl.sbase.lists.Limits
import nl.sbase.lists.ListGroup
import nl.sbase.lists.domainOf
import nl.sbase.lists.normalizeLine
import nl.sbase.lists.normalizeUrl

/** Text that saves itself: while typing, when the field loses focus and when the page closes. */
@Stable
class Draft(start: String) {
    var text by mutableStateOf(start)
    var focused by mutableStateOf(false)
}

/**
 * [save] gets the text when it differs from [value] and gives false when it cannot be used. With [typing] it already
 * saves after a pause, which only suits text that is fine at every moment.
 */
@Composable
fun rememberDraft(value: String, typing: Boolean = true, save: (String) -> Unit): Draft {
    val draft = remember { Draft(value) }
    val current by rememberUpdatedState(value)
    val saving by rememberUpdatedState(save)
    LaunchedEffect(value, draft.focused) { if (!draft.focused) draft.text = value }
    if (typing) LaunchedEffect(draft.text) {
        if (!draft.focused || draft.text == current) return@LaunchedEffect
        delay(600)
        saving(draft.text)
    }
    DisposableEffect(draft) { onDispose { if (draft.focused && draft.text != current) saving(draft.text) } }
    return draft
}

/** Keeps [draft] informed and saves when the field is left. */
fun Modifier.saves(draft: Draft, save: (String) -> Unit, onLeave: () -> Unit = {}) = onFocusChanged {
    if (draft.focused && !it.isFocused) {
        save(draft.text)
        onLeave()
    }
    draft.focused = it.isFocused
}

/** One line of text, or a title that may wrap. Empty is only saved when that is allowed. */
@Composable
fun LineField(
    value: String,
    label: String,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier,
    max: Int = Limits.TITLE,
    placeholder: String? = null,
    wraps: Boolean = false,
    mayBeEmpty: Boolean = false,
    style: TextStyle? = null,
    capitals: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    val focus = LocalFocusManager.current
    val save = { text: String ->
        val clean = normalizeLine(text)
        if (clean != value && (clean.isNotEmpty() || mayBeEmpty)) onSave(clean)
    }
    val draft = rememberDraft(value, save = save)
    SbField(
        draft.text, { draft.text = it.replace('\n', ' ').take(max) }, label, modifier.saves(draft, save),
        placeholder = placeholder, singleLine = !wraps, maxLines = if (wraps) 6 else 1,
        textStyle = style ?: Sb.type.text.copy(fontSize = Sb.type.title.fontSize),
        keyboard = KeyboardOptions(capitals, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

/** An amount; [onSave] gives false when it cannot be read. */
@Composable
fun PriceField(value: String, label: String, onSave: (String) -> Unit, modifier: Modifier = Modifier, error: String? = null) {
    val focus = LocalFocusManager.current
    val save = { text: String -> if (text != value) onSave(text) }
    val draft = remember { Draft(value) }
    LaunchedEffect(value) { if (!draft.focused) draft.text = value }
    val latest by rememberUpdatedState(save)
    DisposableEffect(draft) { onDispose { if (draft.focused) latest(draft.text) } }
    SbField(
        draft.text, { draft.text = it.take(20) }, label, modifier.saves(draft, save), placeholder = "0,00", prefix = "€ ", error = error,
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        actions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Sb.type.label, color = Sb.colors.muted)

/** Notes with light markdown: read them, tap to write. */
@Composable
fun NotesField(value: String, onSave: (String) -> Unit, label: String = t("lists.card.notes"), placeholder: String = t("lists.card.notesPlaceholder")) {
    val copy = rememberCopy()
    var editing by rememberSaveable { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val save = { text: String -> if (text != value) onSave(text) }
    val draft = rememberDraft(value, save = save)
    Column {
        if (editing) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                focus.requestFocus()
            }
            SbField(
                draft.text, { draft.text = it.take(Limits.NOTE) }, label,
                Modifier.focusRequester(focus).onFocusChanged {
                    if (it.isFocused) wasFocused = true else if (wasFocused) {
                        wasFocused = false
                        editing = false
                    }
                }.saves(draft, save),
                placeholder = placeholder, singleLine = false, minLines = 4, maxLines = 14,
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            FieldLabel(label, Modifier.weight(1f))
            if (value.isNotBlank()) {
                SbIconButton(Lucide.Copy, t("lists.copy.notes"), { copy(draft.text) }, tint = Sb.colors.muted, iconSize = 18.dp)
                SbIconButton(Lucide.Pencil, t("lists.app.note.edit"), { editing = true }, tint = Sb.colors.muted, iconSize = 18.dp)
            }
        }
        Box(
            Modifier.fillMaxWidth().tap(label = t("lists.app.note.edit")) { editing = true }
                .background(Sb.colors.inset, RoundedCornerShape(Sb.colors.controlRadius)).heightIn(min = 52.dp).padding(14.dp),
        ) {
            if (draft.text.isBlank()) Text(placeholder, style = Sb.type.text, color = Sb.colors.muted) else Markdown(draft.text)
        }
    }
}

/** A web address with a button to open it and one that lets the server read the page. */
@Composable
fun LinkField(entity: String, id: String, url: String?, onSave: (String?) -> Unit) {
    val here = LocalHere.current
    val browse = rememberBrowse()
    val focus = LocalFocusManager.current
    var wrong by remember { mutableStateOf(false) }
    val save = { text: String ->
        val clean = text.trim()
        val address = normalizeUrl(clean)
        wrong = clean.isNotEmpty() && address == null
        if (!wrong && address != url) onSave(address)
    }
    val draft = rememberDraft(url.orEmpty(), typing = false, save = save)
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        SbField(
            draft.text, {
                draft.text = it.take(Limits.URL)
                wrong = false
            }, t("lists.link.label"), Modifier.weight(1f).saves(draft, save),
            placeholder = t("lists.link.placeholder"), error = if (wrong) t("lists.link.invalid") else null,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
        if (url != null) Row(Modifier.padding(top = 12.dp)) {
            SbIconButton(Lucide.ExternalLink, t("lists.link.open", "domain" to (domainOf(url) ?: url)), { browse(url) }, tint = Sb.colors.muted)
            if (id in here.busy) {
                Box(Modifier.size(48.dp).semantics { contentDescription = t("lists.app.reading") }, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Sb.colors.accent, strokeWidth = 2.dp)
                }
            } else {
                SbIconButton(Lucide.Sparkles, t("lists.link.preview"), { here.actions.preview(entity, id) }, tint = Sb.colors.muted)
            }
        }
    }
}

/** A photo that can be taken or chosen, also without a connection. */
@Composable
fun ImageField(entity: String, id: String, imageUrl: String?, label: String) {
    val actions = LocalHere.current.actions
    val confirm = rememberConfirm()
    var asking by remember { mutableStateOf(false) }
    val picker = rememberFilePicker { actions.setImage(entity, id, it) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (imageUrl != null) {
            SbImage(
                imageUrl, label,
                Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(Sb.colors.cardRadius)).background(Sb.colors.raised),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t(if (imageUrl == null) "lists.image.add" else "lists.image.replace"), { asking = true }, icon = Lucide.ImagePlus)
            if (imageUrl != null) {
                SbButton(t("lists.image.remove"), { confirm(t("lists.image.remove") + "?") { actions.removeImage(entity, id) } }, kind = ButtonKind.Ghost, icon = Lucide.Trash2)
            }
        }
    }
    if (asking) FileSourceSheet(picker, { asking = false })
}

/** A choice between the groups of a list; null is none of them. */
@Composable
fun GroupChips(groups: List<ListGroup>, selected: String?, none: String, label: String, color: androidx.compose.ui.graphics.Color, name: @Composable (ListGroup) -> String = { it.name }, onSelect: (String?) -> Unit) {
    Column {
        FieldLabel(label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbChip(none, selected == null, { onSelect(null) }, color = color)
            for (group in groups) SbChip(name(group), selected == group.id, { onSelect(group.id) }, color = color)
        }
    }
}
