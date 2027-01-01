package nl.sbase.minecraft.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.ChipRow
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.SelectField
import nl.sbase.minecraft.Collector
import nl.sbase.minecraft.Input
import nl.sbase.minecraft.JavaArgs
import nl.sbase.minecraft.MEMORY_SIZES
import nl.sbase.minecraft.MEMORY_TAGS
import nl.sbase.minecraft.Property
import nl.sbase.minecraft.jarName

/** The field that fits a line of `server.properties`. [note] tells when it works or why it is locked. */
@Composable
internal fun PropertyInput(
    property: Property,
    value: String,
    onChange: (String) -> Unit,
    enabled: Boolean = true,
    note: String? = null,
    placeholder: String? = property.placeholder?.let { t(it) },
) {
    val hint = listOfNotNull(property.hint?.let { t(it) }, note).joinToString("\n").ifEmpty { null }
    when (val input = property.input) {
        is Input.Flag -> {
            val on = value != "false" && value.isNotEmpty()
            SbSwitch(t(property.label), on != input.inverted, { onChange((it != input.inverted).toString()) }, detail = hint, enabled = enabled)
        }
        is Input.Choice -> Column {
            val options = input.options.map { (key, label) -> key to t(label) }
            SelectField(value, if (options.any { it.first == value }) options else options + (value to value), onChange, t(property.label), enabled = enabled)
            if (hint != null) Text(hint, Modifier.padding(start = 4.dp, top = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
        }
        is Input.Number -> {
            val broken = property.brokenLimit(value)
            SbField(
                value, { onChange(it.filter(Char::isDigit).take(6)) }, t(property.label), enabled = enabled, placeholder = property.standard,
                hint = listOfNotNull("${input.min} – ${input.max}", hint).joinToString("\n"),
                error = broken?.let { t("minecraft.propertyOutOfRange", "property" to t(property.label), "min" to it.min, "max" to it.max) },
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            )
        }
        is Input.Text -> SbField(
            value, { onChange(it.take(input.max)) }, t(property.label), enabled = enabled, hint = hint, placeholder = placeholder,
            keyboard = KeyboardOptions(imeAction = ImeAction.Next),
        )
    }
}

/** Memory and garbage collection, and the command that comes out of it. */
@Composable
internal fun MemoryPicker(line: String, engine: String, onChange: (String) -> Unit, enabled: Boolean = true) {
    var args by remember { mutableStateOf(JavaArgs.parse(line)) }
    if (args.line() != line.trim() && JavaArgs.parse(line) != args) args = JavaArgs.parse(line)
    fun set(next: JavaArgs) {
        args = next
        onChange(next.line())
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(t("RAM Allocation"), style = Sb.type.label)
            Text(t("Select standard memory allocation or customize Java arguments for optimal server performance."), style = Sb.type.small, color = Sb.colors.muted)
        }
        ChipRow(padding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            for (size in MEMORY_SIZES) SbChip(
                listOfNotNull("$size GB", MEMORY_TAGS[size]?.let { t(it) }).joinToString(" · "), args.custom == null && args.gigabytes == size,
                { if (enabled) set(args.copy(gigabytes = size, custom = null)) },
            )
            SbChip(t("Custom"), args.custom != null, { if (enabled && args.custom == null) set(JavaArgs(custom = args.line())) })
        }
        if (args.custom == null) {
            SelectField(
                args.collector, Collector.entries.map { it to listOfNotNull(t(it.title), it.badge?.let { badge -> t(badge) }).joinToString(" · ") },
                { set(args.copy(collector = it)) }, t("Garbage Collector & Performance"), enabled = enabled,
            )
            Text(t(args.collector.text), Modifier.padding(start = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
            SbField(
                args.extra, { set(args.copy(extra = it)) }, "${t("Additional Java Arguments")} (${t("Optional").lowercase()})", enabled = enabled,
                placeholder = "-Duser.timezone=Europe/Amsterdam", hint = t("RAM and GC optimizations are configured automatically. Add extra JVM flags here."),
                keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
            )
        } else SbField(
            args.custom!!, { set(args.copy(custom = it)) }, t("Custom Java Arguments"), enabled = enabled, singleLine = false, minLines = 3, maxLines = 12,
            hint = t("Include -Xms and -Xmx memory flags and any custom JVM parameters."),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii),
        )
        var open by remember { mutableStateOf(false) }
        Inset(Modifier.fillMaxWidth()) {
            Row {
                Text(t("Launch Command Preview"), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
                nl.sbase.core.ui.SbButton(t(if (open) "minecraft.app.less" else "app.more"), { open = !open }, kind = nl.sbase.core.ui.ButtonKind.Ghost, compact = true)
            }
            Text(
                "java ${args.line().ifEmpty { nl.sbase.minecraft.DEFAULT_JAVA_ARGS }} -jar ${jarName(engine)} nogui",
                style = Sb.type.small.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = Sb.colors.subtle,
                maxLines = if (open) Int.MAX_VALUE else 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
    }
}
