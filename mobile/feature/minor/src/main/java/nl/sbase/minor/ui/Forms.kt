package nl.sbase.minor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.SignalPalette
import nl.sbase.core.ui.tap

/** A field in the looks of this module: dark, with an edge that turns green. [label] is above it unless [showLabel] is off. */
@Composable
internal fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    lines: Int = 1,
    maxLines: Int = if (lines > 1) 30 else 1,
    isMono: Boolean = false,
    enabled: Boolean = true,
    showLabel: Boolean = true,
    strong: Boolean = false,
    fill: Color = LocalInk.current.zinc950,
    radius: Dp = 8.dp,
    icon: ImageVector? = null,
    style: TextStyle = if (isMono) mono(16) else type(16),
    keyboard: KeyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
    actions: KeyboardActions = KeyboardActions.Default,
) {
    val ink = LocalInk.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge = (if (error != null) ink.red400 else if (focused) ink.brand else ink.edge).eased()
    val shape = RoundedCornerShape(radius)
    val single = maxLines == 1
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        if (showLabel) Caption(label, strong, Modifier.clearAndSetSemantics { })
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f).semantics {
                contentDescription = label
                if (error != null) error(error)
            },
            enabled, textStyle = style.copy(color = ink.white), keyboardOptions = keyboard, keyboardActions = actions, singleLine = single,
            minLines = lines, maxLines = maxLines, interactionSource = source, cursorBrush = SolidColor(ink.brand),
            decorationBox = { field ->
                Row(
                    Modifier.background(fill, shape).border(1.dp, edge, shape).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 9.dp),
                    Arrangement.spacedBy(8.dp), if (single) Alignment.CenterVertically else Alignment.Top,
                ) {
                    if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = ink.zinc500)
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder != null) Text(
                            placeholder, style = style, color = ink.zinc500, maxLines = if (single) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis,
                        )
                        field()
                    }
                }
            },
        )
        (error ?: hint)?.let { Text(it, style = type(11), color = if (error != null) ink.red400 else ink.zinc500) }
    }
}

@Composable
internal fun Caption(text: String, strong: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, modifier, style = type(12, if (strong) 600 else 400), color = if (strong) LocalInk.current.zinc300 else LocalInk.current.zinc400)

/** A choice from a list. The list itself stays dark, like the menus of the app. */
@Composable
internal fun <T> Select(
    value: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    strong: Boolean = false,
    color: Color = LocalInk.current.white,
    fill: Color = LocalInk.current.zinc950,
    edge: Color = LocalInk.current.edge,
    style: TextStyle = type(16),
    wide: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        if (showLabel) Caption(label, strong, Modifier.clearAndSetSemantics { })
        Box {
            Row(
                (if (wide) Modifier.fillMaxWidth() else Modifier).tap(shape = Control) { open = true }.semantics { contentDescription = label }
                    .background(fill.eased(), Control).border(1.dp, edge.eased(), Control).heightIn(min = 44.dp).padding(start = 12.dp, end = 8.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                Text(
                    options.firstOrNull { it.first == value }?.second.orEmpty(), if (wide) Modifier.weight(1f) else Modifier.weight(1f, fill = false),
                    style = style, color = color.eased(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = color)
            }
            DarkMenu(open, { open = false }, options.map { (option, text) -> MenuItem(text, selected = option == value) { onSelect(option) } })
        }
    }
}

@Composable
internal fun DarkMenu(open: Boolean, onClose: () -> Unit, items: List<MenuItem>) {
    if (LocalInk.current.isLight) SbTheme(SignalPalette) { SbMenu(open, onClose, items) } else SbMenu(open, onClose, items)
}

private val DAY = DateTimeFormatter.ofPattern("dd-MM-yyyy")

/** A date, as the date field of a Dutch browser shows it. A tap opens the calendar. */
@Composable
internal fun Day(day: LocalDate?, onPick: (LocalDate) -> Unit, label: String, modifier: Modifier = Modifier, error: String? = null, fill: Color = LocalInk.current.zinc950) {
    val ink = LocalInk.current
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        Caption(label, modifier = Modifier.clearAndSetSemantics { })
        Row(
            Modifier.fillMaxWidth().tap(shape = Control) { open = true }.semantics { contentDescription = label }
                .background(fill, Control).border(1.dp, if (error != null) ink.red400 else ink.edge, Control).heightIn(min = 44.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(day?.format(DAY) ?: "dd-mm-jjjj", Modifier.weight(1f), style = mono(16), color = if (day == null) ink.zinc500 else ink.white)
            Icon(Lucide.Calendar, null, Modifier.size(16.dp), tint = ink.white)
        }
        if (error != null) Text(error, style = type(11), color = ink.red400)
    }
    if (open) SbTheme(SignalPalette) { DayDialog(day, { open = false }) { if (it != null) onPick(it) } }
}

/** What a [Saved] field holds and has not sent yet, for a button that sends everything at once. */
internal class Unsaved {
    private val fields = mutableListOf<() -> Unit>()
    fun add(save: () -> Unit): () -> Unit {
        fields += save
        return { fields -= save }
    }
    fun flush() = fields.toList().forEach { it() }
}

/** Text that saves itself while typing, when the field is left, when the page closes and when [unsaved] is told to. */
@Composable
internal fun Saved(
    value: String,
    onSave: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    hint: String? = null,
    lines: Int = 1,
    maxLines: Int = if (lines > 1) 30 else 1,
    showLabel: Boolean = true,
    strong: Boolean = false,
    radius: Dp = 8.dp,
    unsaved: Unsaved? = null,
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
    DisposableEffect(unsaved) {
        val remove = unsaved?.add { save() }
        onDispose {
            remove?.invoke()
            if (focused) save()
        }
    }
    Field(
        text, { text = it }, label,
        modifier.onFocusChanged {
            if (focused && !it.hasFocus) save()
            focused = it.hasFocus
        },
        placeholder, null, hint, lines, maxLines, showLabel = showLabel, strong = strong, radius = radius, keyboard = keyboard,
    )
}
