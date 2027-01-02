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

/**
 * Shrinks a little while it is held, so a tap is answered before anything else happens. Finance, Cashflow and Filmavond
 * spring (`fin-press`), the rest is short and quiet (`active:scale-[0.97]`).
 */
@Composable
fun Modifier.pressable(source: MutableInteractionSource, scale: Float = if (Sb.isFin) 0.94f else 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(
        if (pressed && !Sb.reducedMotion) scale else 1f,
        if (Sb.isFin) tween(450, easing = Motion.Press) else tween(150, easing = Motion.Out),
        label = "press",
    )
    return graphicsLayer {
        scaleX = size
        scaleY = size
    }
}

/** Tap (and long press) with the press effect. Wide rows take a [scale] close to 1. */
@Composable
fun Modifier.tap(
    enabled: Boolean = true,
    label: String? = null,
    role: Role? = Role.Button,
    shape: Shape = RoundedCornerShape(Sb.colors.controlRadius),
    onLongPress: (() -> Unit)? = null,
    scale: Float = if (Sb.isFin) 0.94f else 0.97f,
    onTap: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    return pressable(source, scale).clip(shape).combinedClickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        onClickLabel = label,
        role = role,
        onLongClick = onLongPress,
        onClick = onTap,
    )
}

/**
 * [Primary] is green. [Light] is the web's plain `<Button>`. [Default] is its `secondary`. [Danger] is the quiet red of
 * "delete", [Destroy] the solid one in a question.
 */
enum class ButtonKind { Primary, Light, Default, Outline, Ghost, Danger, Destroy }

private class ButtonLook(val fill: Color, val ink: Color, val edge: Color? = null)

@Composable
private fun look(kind: ButtonKind): ButtonLook {
    val colors = Sb.colors
    return if (Sb.isFin) when (kind) {
        ButtonKind.Primary -> ButtonLook(colors.accent, colors.onAccent)
        ButtonKind.Light -> ButtonLook(colors.text, colors.background)
        ButtonKind.Default, ButtonKind.Outline -> ButtonLook(colors.raised, colors.text)
        ButtonKind.Ghost -> ButtonLook(Color.Transparent, colors.subtle)
        ButtonKind.Danger -> ButtonLook(Color.Transparent, colors.danger, colors.danger.copy(alpha = 0.45f))
        ButtonKind.Destroy -> ButtonLook(colors.danger, FinColors.dangerInk)
    } else when (kind) {
        ButtonKind.Primary -> ButtonLook(colors.accent, Tw.zinc900)
        ButtonKind.Light -> ButtonLook(Color(0xFFE5E5E5), Color(0xFF171717))
        ButtonKind.Default -> ButtonLook(colors.raised, colors.text)
        ButtonKind.Outline -> ButtonLook(colors.inset, colors.text, colors.field)
        ButtonKind.Ghost -> ButtonLook(Color.Transparent, colors.text)
        ButtonKind.Danger -> ButtonLook(colors.danger.copy(alpha = 0.2f), colors.danger)
        ButtonKind.Destroy -> ButtonLook(colors.danger, Tw.zinc950)
    }
}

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
    val fin = Sb.isFin
    val look = look(kind)
    val shape = if (fin) CircleShape else RoundedCornerShape(Sb.colors.controlRadius)
    val active = enabled && !busy
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = if (fin && !compact) 48.dp else 44.dp)
            .then(if (fin) Modifier.pressable(source) else Modifier.graphicsLayer { translationY = if (pressed) 1.dp.toPx() else 0f })
            .graphicsLayer { alpha = if (enabled) 1f else if (fin) 0.4f else 0.5f }
            .clip(shape)
            .background(look.fill)
            .then(if (pressed && !fin) Modifier.background(Color.White.copy(alpha = 0.06f)) else Modifier)
            .then(if (look.edge != null) Modifier.border(if (fin) 1.5.dp else 1.dp, look.edge, shape) else Modifier)
            .clickable(source, null, active, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (fin) (if (compact) 18.dp else 20.dp) else if (compact) 12.dp else 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (fin) 8.dp else 6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = look.ink, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, Modifier.size(if (fin) 18.dp else 16.dp), tint = look.ink)
        val weight = if (!fin) 500 else if (kind == ButtonKind.Primary || kind == ButtonKind.Destroy) 700 else 600
        Text(
            text, style = Sb.type.text.copy(fontWeight = FontWeight(weight), fontSize = if (fin && !compact) 15.sp else 14.sp, lineHeight = 1.2.em),
            color = look.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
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
    SbIconButton(icon, label, onClick, modifier, tint = Sb.colors.onAccent, fill = color, size = 56.dp, iconSize = 24.dp)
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

/**
 * A filter or choice that is on or off: `components/motion/chip.tsx`, a round `fin-` pill in Finance, Cashflow and
 * Filmavond. [color] tints the icon.
 */
@Composable
fun SbChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color? = null,
    count: Int? = null,
    onLongPress: (() -> Unit)? = null,
) {
    val fin = Sb.isFin
    val base = Sb.colors.text
    val quick = tween<Color>(if (fin) 200 else 150, easing = Motion.Out)
    val fill by animateColorAsState(
        if (fin) (if (selected) Sb.colors.accent else Sb.colors.surface) else base.copy(alpha = if (selected) 0.12f else 0.04f), quick, label = "chip",
    )
    val edge by animateColorAsState(base.copy(alpha = if (selected && !fin) 0.15f else 0f), quick, label = "chipEdge")
    val ink by animateColorAsState(
        if (fin) (if (selected) Sb.colors.onAccent else Sb.colors.subtle) else if (selected) base else Sb.colors.muted, quick, label = "chipInk",
    )
    val shape = if (fin) CircleShape else RoundedCornerShape(10.dp)
    Box(modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .tap(shape = shape, onLongPress = onLongPress, onTap = onClick)
                .background(fill, shape)
                .border(1.dp, edge, shape)
                .semantics { this.selected = selected }
                .heightIn(min = if (fin) 40.dp else 32.dp)
                .padding(horizontal = if (fin) 16.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = color ?: ink)
            Text(text, style = Sb.type.label.copy(fontWeight = FontWeight(if (fin) 600 else 500)), color = ink, maxLines = 1)
            if (count != null && count > 0) Text(count.toString(), style = Sb.type.tiny, color = ink.copy(alpha = 0.6f))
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

/** One choice out of a few, with a thumb that slides along: `finance/segmented.tsx`. With [accent] the thumb is green. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    val haptics = rememberHaptics()
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val place by animateFloatAsState(
        index.toFloat(),
        if (Sb.reducedMotion) androidx.compose.animation.core.snap() else tween(560, easing = Motion.Slide),
        label = "segment",
    )
    BoxWithConstraints(
        modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Sb.colors.surface).padding(4.dp),
    ) {
        val width = maxWidth / options.size
        Box(Modifier.offset(x = width * place).width(width).fillMaxHeight().clip(CircleShape).background(if (accent) Sb.colors.accent else Sb.colors.raised))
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
                    val ink by animateColorAsState(
                        if (value != selected) Sb.colors.subtle else if (accent) Sb.colors.onAccent else Sb.colors.text, tween(300, easing = Motion.Ease), label = "segmentInk",
                    )
                    Text(
                        text,
                        Modifier.padding(horizontal = 4.dp),
                        style = Sb.type.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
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
        SwitchKnob(checked, Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f })
    }
}

/** `components/ui/switch.tsx`, without a label or touch handling of its own. */
@Composable
fun SwitchKnob(checked: Boolean, modifier: Modifier = Modifier) {
    val place by animateFloatAsState(if (checked) 1f else 0f, tween(150, easing = Motion.InOut), label = "switch")
    val track by animateColorAsState(if (checked) Sb.colors.accent else Color.White.copy(alpha = 0.1f), tween(150, easing = Motion.InOut), label = "switchTrack")
    Box(modifier.size(44.dp, 24.dp).background(track, CircleShape).padding(2.dp)) {
        Box(Modifier.size(20.dp).graphicsLayer { translationX = 20.dp.toPx() * place }.background(Color.White, CircleShape))
    }
}

/** App-icon style badge: the identity colour of the module with a dark glyph. */
@Composable
fun ModuleBadge(module: AppModule, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val color = module.color
    val shine = remember(color) {
        Brush.verticalGradient(0f to lerp(color, Color.White, 0.14f), 0.45f to color, 1f to lerp(color, Color.Black, 0.12f))
    }
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(shine).drawWithContent {
            drawContent()
            drawLine(Color.White.copy(alpha = 0.35f), Offset(this.size.width * 0.2f, 0.5.dp.toPx()), Offset(this.size.width * 0.8f, 0.5.dp.toPx()), 1.dp.toPx())
        },
        contentAlignment = Alignment.Center,
    ) { Icon(module.icon, null, Modifier.size(size / 2), tint = Tw.zinc950) }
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
