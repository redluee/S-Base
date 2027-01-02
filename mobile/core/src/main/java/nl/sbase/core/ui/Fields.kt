package nl.sbase.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t

/** The label above a field: `components/ui/label.tsx`, or the small capitals of Finance. */
@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    if (Sb.isFin) Text(text.uppercase(), modifier.semantics { contentDescription = text }, style = Sb.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em), color = Sb.colors.muted)
    else Text(text, modifier, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, lineHeight = 1.2.em))
}

/** A text field with its label above it. [error] is a text, not a key. Without [showLabel] only screen readers get it. */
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
    textStyle: TextStyle = Sb.type.text.copy(fontSize = 16.sp, lineHeight = 1.375.em, fontWeight = if (Sb.isFin) FontWeight.SemiBold else null),
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    visual: VisualTransformation = VisualTransformation.None,
    prefix: String? = null,
    suffix: String? = null,
    showLabel: Boolean = true,
    fill: Color = if (Sb.isFin) Sb.colors.raised else Sb.colors.inset,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = Sb.colors
    val fin = Sb.isFin
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val edge by animateColorAsState(
        when {
            error != null -> colors.danger.copy(alpha = 0.5f)
            focused -> if (fin) colors.accent else Color(0xFF737373)
            else -> colors.field
        },
        tween(150, easing = Motion.InOut), label = "fieldEdge",
    )
    val halo by animateColorAsState(
        if (fin) Color.Transparent else if (error != null) colors.danger.copy(alpha = 0.4f) else if (focused) Color(0x80737373) else Color.Transparent,
        tween(150, easing = Motion.InOut), label = "fieldHalo",
    )
    val radius = colors.controlRadius
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (fin) 6.dp else 8.dp)) {
        if (showLabel && label.isNotEmpty()) FieldLabel(label, Modifier.clearAndSetSemantics { })
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.5f }.semantics {
                contentDescription = label
                if (error != null) error(error)
            },
            enabled = enabled,
            readOnly = readOnly,
            textStyle = textStyle.copy(color = colors.text),
            keyboardOptions = keyboard,
            keyboardActions = actions,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visual,
            interactionSource = source,
            cursorBrush = SolidColor(colors.accent),
            decorationBox = { field ->
                Row(
                    Modifier
                        .drawBehind {
                            val ring = 3.dp.toPx()
                            if (halo.alpha > 0f) drawRoundRect(
                                halo, Offset(-ring / 2, -ring / 2), Size(size.width + ring, size.height + ring),
                                CornerRadius(radius.toPx() + ring / 2), Stroke(ring),
                            )
                        }
                        .clip(RoundedCornerShape(radius)).background(fill)
                        .border(if (fin) 2.dp else 1.dp, edge, RoundedCornerShape(radius))
                        .heightIn(min = if (fin) 48.dp else 44.dp)
                        .padding(start = if (leading != null) 12.dp else if (fin) 14.dp else 10.dp, end = if (trailing != null) 4.dp else 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    leading?.invoke()
                    if (prefix != null) Text(prefix, style = textStyle, color = colors.muted)
                    Box(Modifier.weight(1f).padding(vertical = if (singleLine) 4.dp else 11.dp)) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = textStyle.copy(fontWeight = if (fin) FontWeight.Medium else textStyle.fontWeight), color = colors.muted, maxLines = if (singleLine) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                        }
                        field()
                    }
                    if (suffix != null) Text(suffix, Modifier.padding(end = 4.dp), style = textStyle, color = colors.muted)
                    if (trailing != null) Box(Modifier.defaultMinSize(minWidth = 36.dp), contentAlignment = Alignment.Center) { trailing() }
                }
            },
        )
        (error ?: hint)?.let { Text(it, style = Sb.type.small, color = if (error != null) colors.danger else colors.muted) }
    }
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

