package nl.sbase.cashflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import java.time.LocalDate
import kotlin.Int
import kotlin.String
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.tap

/** Every kind of field in cashflow gets the keyboard it needs, and goes on to the next one. */
object Keys {
    val text = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    val name = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
    val last = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
    val long = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    val email = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
    val amount = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next)
    val code = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Next)
}

/** The label above a field. Screen readers get it from the field itself. */
@Composable
fun FieldName(label: String, optional: Boolean = false) = Text(
    buildAnnotatedString {
        append(label)
        if (optional) withStyle(SpanStyle(fontWeight = FontWeight.Normal)) { append(" (${t("optioneel")})") }
    },
    Modifier.clearAndSetSemantics { }, style = Sb.type.label, color = Sb.colors.muted,
)

/** A field of cashflow: its name as a sentence above it, and what is wrong or worth knowing below. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    input: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showName: Boolean = true,
) = Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (showName) FieldName(label, optional)
    SbField(
        value, onChange, label, input, placeholder = placeholder, singleLine = singleLine, minLines = minLines, maxLines = maxLines, enabled = enabled,
        readOnly = readOnly, textStyle = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 1.375.em, fontWeight = FontWeight.Medium), keyboard = keyboard, showLabel = false,
        fill = LocalFieldFill.current ?: Sb.colors.raised, leading = leading, trailing = trailing,
    )
    if (error != null || hint != null) Hint(error ?: hint!!, danger = error != null)
}

/** An amount as it is typed. The text stays as it is; what cannot be read is said under the field. */
@Composable
fun AmountField(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    optional: Boolean = false,
    isMoney: Boolean = true,
    unit: String? = null,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    keyboard: KeyboardOptions = Keys.amount,
) {
    val unreadable = text.isNotBlank() && text.trim() != "-" && parseAmount(text) == null
    Field(
        text, onChange, label, modifier, optional, placeholder, if (unreadable) t("cashflow.notANumber") else error, hint, keyboard = keyboard,
        leading = if (isMoney) { -> Text("€", style = Sb.type.text.copy(fontSize = 14.sp), color = Sb.colors.muted) } else null,
        trailing = unit?.let { { Text(it, Modifier.padding(end = 10.dp), style = Sb.type.small, color = Sb.colors.subtle, maxLines = 1) } },
    )
}

/** A date as a field that opens the calendar. */
@Composable
fun DateField(
    day: LocalDate?, onPick: (LocalDate?) -> Unit, label: String, modifier: Modifier = Modifier, clearable: Boolean = false, error: String? = null, hint: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    OpeningField(day?.let { Dates.medium(it) }.orEmpty(), label, Lucide.Calendar, modifier, placeholder = t("app.noDate"), error = error, hint = hint) { open = true }
    if (open) DayDialog(day, { open = false }, clearable, onPick)
}

/** A field that is not typed in but opens something to choose from. */
@Composable
fun OpeningField(
    value: String, label: String, icon: ImageVector, modifier: Modifier = Modifier, placeholder: String? = null, error: String? = null, hint: String? = null,
    showName: Boolean = true, onOpen: () -> Unit,
) = Box(modifier) {
    Field(
        value, {}, label, readOnly = true, placeholder = placeholder, error = error, hint = hint,
        trailing = { Icon(icon, null, Modifier.size(16.dp), tint = Sb.colors.muted) }, showName = showName,
    )
    Box(Modifier.matchParentSize().tap(label = label, scale = 1f, onTap = onOpen))
}

/** One line to search a list with. */
@Composable
fun FindField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    val style = Sb.type.text.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium)
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(if (focused) Sb.colors.accent else Color.Transparent, tween(150, easing = Motion.InOut), label = "edge")
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = true, textStyle = style.copy(color = Sb.colors.text),
        cursorBrush = SolidColor(Sb.colors.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), interactionSource = source,
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(if (LocalInWindow.current) Sb.colors.raised else Sb.colors.surface).border(2.dp, edge, CircleShape)
                    .padding(start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Search, null, Modifier.size(16.dp), tint = Sb.colors.muted)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(label, style = style.copy(fontWeight = FontWeight.Normal), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (value.isNotEmpty()) SbIconButton(Lucide.X, t("app.clear"), { onChange("") }, size = 44.dp, iconSize = 16.dp, tint = Sb.colors.muted)
            }
        },
    )
}
