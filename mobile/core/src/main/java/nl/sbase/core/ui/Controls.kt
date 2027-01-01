package nl.sbase.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t

/** Shrinks a little while it is held, so a tap is answered before anything else happens. */
@Composable
fun Modifier.pressable(source: MutableInteractionSource, scale: Float = 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(
        if (pressed && !Sb.reducedMotion) scale else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )
    return graphicsLayer {
        scaleX = size
        scaleY = size
    }
}

/** Tap (and long press) with the press effect. */
@Composable
fun Modifier.tap(
    enabled: Boolean = true,
    label: String? = null,
    role: Role? = Role.Button,
    shape: Shape = RoundedCornerShape(Sb.colors.controlRadius),
    onLongPress: (() -> Unit)? = null,
    onTap: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressable(source).clip(shape).combinedClickable(
        interactionSource = source,
        indication = androidx.compose.material3.ripple(color = Sb.colors.text),
        enabled = enabled,
        onClickLabel = label,
        role = role,
        onLongClick = onLongPress,
        onClick = onTap,
    )
}

enum class ButtonKind { Primary, Default, Outline, Ghost, Danger }

@Composable
fun SbButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Default,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    compact: Boolean = false,
) {
    val colors = Sb.colors
    val (fill, ink, edge) = when (kind) {
        ButtonKind.Primary -> Triple(colors.accent, colors.onAccent, null)
        ButtonKind.Default -> Triple(colors.raised, colors.text, null)
        ButtonKind.Outline -> Triple(Color.Transparent, colors.text, colors.line)
        ButtonKind.Ghost -> Triple(Color.Transparent, colors.text, null)
        ButtonKind.Danger -> Triple(colors.dangerSurface, colors.danger, null)
    }
    val shape = if (colors === FinPalette) CircleShape else RoundedCornerShape(colors.controlRadius)
    val active = enabled && !busy
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .pressable(source)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(shape)
            .background(fill)
            .then(if (edge != null) Modifier.border(1.dp, edge, shape) else Modifier)
            .clickable(source, androidx.compose.material3.ripple(color = ink), active, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 14.dp else 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = ink, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = ink)
        Text(text, style = Sb.type.title.copy(fontSize = Sb.type.text.fontSize), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An icon with a name for screen readers and a 48dp touch area. */
@Composable
fun SbIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Sb.colors.text,
    fill: Color = Color.Transparent,
    enabled: Boolean = true,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier
            .size(size)
            .tap(enabled = enabled, shape = CircleShape, onTap = onClick)
            .background(fill, CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = if (enabled) tint else tint.copy(alpha = 0.4f))
    }
}

/** The one round action of a screen, in the thumb zone. */
@Composable
fun SbFab(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Sb.colors.accent) {
    SbIconButton(icon, label, onClick, modifier, tint = Sb.colors.onAccent, fill = color, size = 60.dp, iconSize = 26.dp)
}

/** A surface for one thing. Never put a card in a card; use [Inset] rows. */
@Composable
fun SbCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Sb.colors
    val shape = RoundedCornerShape(colors.cardRadius)
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tap(shape = shape, onLongPress = onLongPress, onTap = onClick) else Modifier)
            .clip(shape)
            .background(colors.surface)
            .then(if (colors.cardEdge.alpha > 0f) Modifier.border(1.dp, colors.cardEdge, shape) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** A tonal block inside a card or sheet. */
@Composable
fun Inset(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(12.dp), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.controlRadius)).background(Sb.colors.inset).padding(padding),
        content = content,
    )
}

/** A line of a list: what it is, what goes with it, and something at the end. */
@Composable
fun SbRow(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.tap(onLongPress = onLongPress, onTap = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, style = Sb.type.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke(this)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).semantics { }, style = Sb.type.title)
        action?.invoke()
    }
}

/** A filter or choice that is on or off. */
@Composable
fun SbChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = Sb.colors.accent,
    onLongPress: (() -> Unit)? = null,
) {
    val fill by animateColorAsState(if (selected) color.copy(alpha = 0.18f) else Sb.colors.raised, label = "chip")
    val edge by animateColorAsState(if (selected) color.copy(alpha = 0.7f) else Color.Transparent, label = "chipEdge")
    Box(modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .tap(shape = CircleShape, onLongPress = onLongPress, onTap = onClick)
                .background(fill, CircleShape)
                .border(1.dp, edge, CircleShape)
                .semantics { this.selected = selected }
                .heightIn(min = 38.dp)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = if (selected) color else Sb.colors.muted)
            Text(text, style = Sb.type.label, color = if (selected) Sb.colors.text else Sb.colors.subtle, maxLines = 1)
        }
    }
}

/** Chips that scroll sideways. */
@Composable
fun ChipRow(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(horizontal = 16.dp), content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(padding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** One choice out of a few, with a thumb that slides along. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val place by animateFloatAsState(
        index.toFloat(),
        if (Sb.reducedMotion) androidx.compose.animation.core.snap() else spring(0.72f, Spring.StiffnessMediumLow),
        label = "segment",
    )
    BoxWithConstraints(
        modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Sb.colors.surface).padding(4.dp),
    ) {
        val width = maxWidth / options.size
        Box(Modifier.offset(x = width * place).width(width).fillMaxHeight().clip(CircleShape).background(Sb.colors.raised))
        Row(Modifier.fillMaxWidth()) {
            for ((value, text) in options) {
                Box(
                    Modifier.width(width).fillMaxHeight().clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) {
                            if (value != selected) haptics.tick()
                            onSelect(value)
                        }
                        .semantics { this.selected = value == selected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text,
                        Modifier.padding(horizontal = 4.dp),
                        style = Sb.type.label,
                        color = if (value == selected) Sb.colors.text else Sb.colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** A labelled text field. [error] is a text, not a key. */
@Composable
fun SbField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = Sb.type.text.copy(fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)),
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    visual: VisualTransformation = VisualTransformation.None,
    prefix: String? = null,
    suffix: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Sb.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = colors.subtle) } },
        supportingText = (error ?: hint)?.let { { Text(it, style = Sb.type.small) } },
        isError = error != null,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        keyboardOptions = keyboard,
        keyboardActions = actions,
        visualTransformation = visual,
        prefix = prefix?.let { { Text(it, color = colors.muted) } },
        suffix = suffix?.let { { Text(it, color = colors.muted) } },
        leadingIcon = leading,
        trailingIcon = trailing,
        shape = RoundedCornerShape(colors.controlRadius),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.line,
            focusedLabelColor = colors.text,
            unfocusedLabelColor = colors.muted,
            focusedContainerColor = colors.inset,
            unfocusedContainerColor = colors.inset,
            disabledContainerColor = colors.inset,
            cursorColor = colors.accent,
        ),
    )
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        singleLine = true,
        textStyle = Sb.type.text.copy(color = Sb.colors.text, fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp)),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Sb.colors.raised).padding(start = 16.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Search, null, Modifier.size(18.dp), tint = Sb.colors.muted)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (value.isNotEmpty()) SbIconButton(Lucide.X, t("app.clear"), { onChange("") }, size = 44.dp, iconSize = 18.dp)
            }
        },
    )
}

@Composable
fun SbSwitch(text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, detail: String? = null, enabled: Boolean = true) {
    val haptics = rememberHaptics()
    Row(
        modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch) {
                haptics.tick()
                onChange(it)
            }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = Sb.type.text)
            if (detail != null) Text(detail, style = Sb.type.small, color = Sb.colors.muted)
        }
        Switch(
            checked, null, enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Sb.colors.accent, checkedThumbColor = Sb.colors.onAccent,
                uncheckedTrackColor = Sb.colors.raised, uncheckedThumbColor = Sb.colors.muted, uncheckedBorderColor = Sb.colors.line,
            ),
        )
    }
}

/** App-icon style badge: the identity colour of the module with a dark glyph. */
@Composable
fun ModuleBadge(module: AppModule, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(module.color),
        contentAlignment = Alignment.Center,
    ) { Icon(module.icon, null, Modifier.size(size / 2), tint = Color(0xFF09090B)) }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Sb.colors.muted) {
    Text(
        text,
        modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp),
        style = Sb.type.tiny, color = color, maxLines = 1,
    )
}

@Composable
fun HairLine(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Sb.colors.line.let { it.copy(alpha = it.alpha * 0.7f) }))

@Composable
fun Gap(size: Dp) = Spacer(Modifier.size(size))

@Composable
internal fun Inked(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides color, content = content)
