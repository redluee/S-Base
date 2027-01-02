package nl.sbase.lists.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.ImagePlus
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.lists.Limits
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
 * [save] gets the text when it differs from [value]. With [typing] it already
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
        delay(400)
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

/** `bg-foreground/[0.06]` with the green line around it while it has the focus. */
@Composable
internal fun PlainField(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String = "",
    style: TextStyle = FieldText,
    height: Dp = 44.dp,
    radius: Dp = 10.dp,
    fill: Float = 0.06f,
    inset: Dp = 12.dp,
    pad: Dp = 12.dp,
    isWrong: Boolean = false,
    maxLines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
    onDone: (() -> Unit)? = null,
    lead: String? = null,
) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(radius)
    val edge = when {
        focused && fill > 0 -> Modifier.border(2.dp, Sb.colors.accent, shape)
        isWrong -> Modifier.border(1.dp, Sb.colors.danger, shape)
        else -> Modifier
    }
    BasicTextField(
        text, onChange, modifier.onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        singleLine = maxLines == 1, maxLines = maxLines, textStyle = style, cursorBrush = SolidColor(Sb.colors.accent), keyboardOptions = keyboard,
        keyboardActions = KeyboardActions(onDone = { if (onDone != null) onDone() else focus.clearFocus() }),
        decorationBox = { field ->
            Row(
                Modifier.background(Sb.colors.text.copy(alpha = fill), shape).then(edge).heightIn(min = height).padding(horizontal = inset, vertical = if (maxLines == 1) 0.dp else pad),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = if (maxLines == 1) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (lead != null) Text(lead, style = style, color = Sb.colors.muted)
                Box(Modifier.weight(1f)) {
                    if (text.isEmpty()) Text(hint, style = style, color = Sb.colors.muted, maxLines = if (maxLines == 1) 1 else 3, overflow = TextOverflow.Ellipsis)
                    field()
                }
            }
        },
    )
}

/** Fields have text of 16 on a phone. */
internal val FieldText: TextStyle @Composable get() = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 24.sp, color = Sb.colors.text)

@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier, strong: Boolean = false) =
    Text(text, modifier, style = if (strong) Sb.type.small.copy(fontWeight = FontWeight.Medium) else Sb.type.small, color = Sb.colors.muted)

/** One line of text that saves itself. Empty is only saved when that is allowed. */
@Composable
internal fun LineField(
    value: String,
    label: String,
    onSave: (String) -> Unit,
    modifier: Modifier = Modifier,
    max: Int = Limits.TITLE,
    hint: String = "",
    mayBeEmpty: Boolean = false,
    style: TextStyle = FieldText,
    height: Dp = 44.dp,
    radius: Dp = 10.dp,
    fill: Float = 0.06f,
    inset: Dp = 12.dp,
    pad: Dp = 12.dp,
    maxLines: Int = 1,
    capitals: KeyboardCapitalization = KeyboardCapitalization.Sentences,
) {
    val save = { text: String ->
        val clean = normalizeLine(text)
        if (clean != value && (clean.isNotEmpty() || mayBeEmpty)) onSave(clean)
    }
    val draft = rememberDraft(value, save = save)
    PlainField(
        draft.text, { draft.text = it.replace('\n', ' ').take(max) }, label, modifier.saves(draft, save), hint, style, height, radius, fill, inset, pad,
        maxLines = maxLines, keyboard = KeyboardOptions(capitals, imeAction = ImeAction.Done),
    )
}

/** An amount; the caller tells with [isWrong] when it could not be read. */
@Composable
internal fun PriceField(value: String, label: String, onSave: (String) -> Unit, modifier: Modifier = Modifier, isWrong: Boolean = false) {
    val save = { text: String -> if (text != value) onSave(text) }
    val draft = rememberDraft(value, typing = false, save = save)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FieldLabel(label)
        PlainField(
            draft.text, { draft.text = it.take(20) }, label, Modifier.fillMaxWidth().saves(draft, save), "0,00", FieldText.copy(fontFeatureSettings = "tnum"), isWrong = isWrong,
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), lead = "€",
        )
    }
}

/** Notes with light markdown: read them, tap to write. */
@Composable
internal fun NotesField(value: String, onSave: (String) -> Unit, label: String = t("lists.card.notes"), hint: String = t("lists.card.notesPlaceholder")) {
    val copy = rememberCopy()
    var editing by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val save = { text: String -> if (text != value) onSave(text) }
    val draft = rememberDraft(value, save = save)
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            FieldLabel(label, Modifier.weight(1f).padding(horizontal = 4.dp))
            if (draft.text.isNotBlank()) CopyButton(t("lists.copy.notes")) { copy(draft.text) }
        }
        if (!editing) {
            Box(
                Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, onClickLabel = t("lists.app.note.edit")) { editing = true }
                    .heightIn(min = 44.dp).padding(12.dp),
            ) { if (draft.text.isBlank()) Text(hint, style = Sb.type.text, color = Sb.colors.muted) else NoteText(draft.text) }
            return
        }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        PlainField(
            draft.text, { draft.text = it.take(Limits.NOTE) }, label,
            Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged {
                if (wasFocused && !it.isFocused) editing = false
                wasFocused = it.isFocused
            }.saves(draft, save),
            hint, Sb.type.text.copy(lineHeight = 1.625.em, color = Sb.colors.text), 96.dp, maxLines = Int.MAX_VALUE, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
        )
    }
}

/** A web address with a button to open it and one that lets the server read the page. */
@Composable
internal fun LinkField(entity: String, id: String, url: String?, onSave: (String?) -> Unit) {
    val here = LocalHere.current
    val browse = rememberBrowse()
    var wrong by remember { mutableStateOf(false) }
    val save = { text: String ->
        val clean = text.trim()
        val address = normalizeUrl(clean)
        wrong = clean.isNotEmpty() && address == null
        if (!wrong && address != url) onSave(address)
    }
    val draft = rememberDraft(url.orEmpty(), typing = false, save = save)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            PlainField(
                draft.text, {
                    draft.text = it.take(Limits.URL)
                    wrong = false
                }, t("lists.link.label"), Modifier.weight(1f).saves(draft, save), t("lists.link.placeholder"), isWrong = wrong,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            )
            if (url != null) {
                SbIconButton(Lucide.ExternalLink, t("lists.link.open", "domain" to (domainOf(url) ?: url)), { browse(url) }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
                if (id in here.busy) Spinner(Modifier.size(44.dp).semantics { contentDescription = t("lists.app.reading") })
                else SbIconButton(Lucide.Sparkles, t("lists.link.preview"), { here.actions.preview(entity, id) }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            }
        }
        if (wrong) Text(t("lists.link.invalid"), Modifier.padding(horizontal = 4.dp), style = Sb.type.small, color = Sb.colors.danger)
    }
}

/** `LoaderCircle` that spins. */
@Composable
private fun Spinner(modifier: Modifier) {
    val turn by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "spin")
    Box(modifier, contentAlignment = Alignment.Center) {
        Icon(Lucide.LoaderCircle, null, Modifier.size(20.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
    }
}

/** A photo that can be taken or chosen, also without a connection. */
@Composable
internal fun ImageField(entity: String, id: String, imageUrl: String?, label: String) {
    val actions = LocalHere.current.actions
    var asking by remember { mutableStateOf(false) }
    val picker = rememberFilePicker { actions.setImage(entity, id, it) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (imageUrl != null) Photo(imageUrl, label, Modifier.fillMaxWidth().aspectRatio(1.6f), 14.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(t(if (imageUrl == null) "lists.image.add" else "lists.image.replace"), { asking = true }, icon = Lucide.ImagePlus)
            if (imageUrl != null) Pill(t("lists.image.remove"), { actions.removeImage(entity, id) }, icon = Lucide.Trash2, color = Sb.colors.muted)
        }
    }
    if (asking) FileSourceSheet(picker, { asking = false })
}

@Composable
internal fun Photo(url: String, label: String?, modifier: Modifier, radius: Dp) =
    SbImage(url, label, modifier.clip(RoundedCornerShape(radius)).background(Sb.colors.text.copy(alpha = 0.06f)))
