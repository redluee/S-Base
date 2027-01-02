package nl.sbase.minecraft.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Radio
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.SwitchKnob
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap
import nl.sbase.minecraft.Input
import nl.sbase.minecraft.Property
import nl.sbase.minecraft.Section

internal enum class Lock { Live, Stop }

/**
 * The field that fits a line of `server.properties`. [lock] tells that it works at once, or only when the server stands
 * still. [keys] shows the name of the line in the file.
 */
@Composable
internal fun PropertyInput(
    property: Property,
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean = true,
    lock: Lock? = null,
    keys: Boolean = true,
    placeholder: String? = property.placeholder?.let { t(it) },
) {
    val input = property.input
    if (input is Input.Flag) return FlagBox(property, value, input, onChange, enabled, lock, keys)
    val modifier = if (keys && input is Input.Choice && property.section == Section.Gameplay) Modifier.fillMaxWidth().well().padding(14.dp) else Modifier.fillMaxWidth()
    Box(modifier) {
        // A list keeps its own label, with the badge over the free room next to it.
        val apart = lock != null && input !is Input.Choice
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (apart) Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(t(property.label), Modifier.weight(1f).clearAndSetSemantics { }, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em))
                LockBadge(lock!!)
            }
            when (input) {
                is Input.Choice -> {
                    val options = input.options.map { (key, label) -> key to t(label) }
                    SelectField(value, if (options.any { it.first == value }) options else options + (value to value), onChange, t(property.label), enabled = enabled)
                }
                is Input.Number -> SbField(
                    value, { onChange(it.filter(Char::isDigit).take(6)) }, t(property.label), enabled = enabled, placeholder = property.standard,
                    error = property.brokenLimit(value)?.let { t("minecraft.propertyOutOfRange", "property" to t(property.label), "min" to it.min, "max" to it.max) },
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), showLabel = !apart,
                )
                is Input.Flag -> Unit
                is Input.Text -> SbField(
                    value, { onChange(it.take(input.max)) }, t(property.label), enabled = enabled, placeholder = placeholder, showLabel = !apart,
                    keyboard = KeyboardOptions(imeAction = ImeAction.Next),
                )
            }
            val hint = property.hint
            val style = Sb.type.tiny.copy(fontWeight = FontWeight.Normal)
            if (hint != null) Text(t(hint), style = style, color = Tw.zinc500)
            else if (keys) Text(if (input is Input.Number) "${property.key} (${input.min}-${input.max})" else property.key, style = monoText(), color = Tw.zinc500)
        }
        if (lock != null && !apart) LockBadge(lock, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun FlagBox(property: Property, value: String, input: Input.Flag, onChange: (String) -> Unit, enabled: Boolean, lock: Lock?, keys: Boolean) {
    val on = (value != "false" && value.isNotEmpty()) != input.inverted
    Row(
        Modifier.fillMaxWidth().well().tap(enabled, role = Role.Switch, scale = 1f) { onChange((!on != input.inverted).toString()) }
            .semantics { toggleableState = ToggleableState(on) }.padding(14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(t(property.label), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Tw.zinc100)
                if (lock != null) LockBadge(lock)
            }
            property.hint?.let { Text(t(it), style = if (keys) Sb.type.tiny.copy(fontWeight = FontWeight.Normal) else Sb.type.small, color = if (keys) Tw.zinc400 else Tw.zinc500) }
            if (keys) Text("${property.key}=${value.ifEmpty { property.standard }}", Modifier.padding(top = 4.dp), style = monoText(10), color = Tw.zinc500)
        }
        Box(Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }) { SwitchKnob(on) }
    }
}

@Composable
internal fun LockBadge(lock: Lock, modifier: Modifier = Modifier) {
    val live = lock == Lock.Live
    val ink = if (live) Tw.emerald400 else Tw.zinc400
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier.clip(shape).background(if (live) Tw.emerald500.copy(alpha = 0.1f) else Tw.zinc800).border(1.dp, if (live) Tw.emerald500.copy(alpha = 0.2f) else Mc.thin, shape).padding(horizontal = 8.dp, vertical = 2.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        val pulse = rememberPulse(live)
        Icon(if (live) Lucide.Radio else Lucide.Lock, null, Modifier.size(12.dp).graphicsLayer { alpha = pulse?.value ?: 1f }, tint = ink)
        Text(t(if (live) "Live Command" else "Requires Server Stop"), style = tinyText(600), color = ink, maxLines = 1)
    }
}
