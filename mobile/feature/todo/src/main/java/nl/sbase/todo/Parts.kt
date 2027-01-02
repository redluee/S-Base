package nl.sbase.todo

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.OriginAnchor
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** The same icon with a fill or a heavier line, as the web gives to `fill-brand` and `strokeWidth`. */
internal fun ImageVector.drawn(width: Float = 2f, filled: Boolean = false): ImageVector = ImageVector.Builder(name + width + filled, 24.dp, 24.dp, 24f, 24f).apply {
    for (node in root) if (node is VectorPath) addPath(
        node.pathData, fill = if (filled) SolidColor(Color.Black) else null, stroke = SolidColor(Color.Black), strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
}.build()

internal val FilledFlag by lazy { Lucide.Flag.drawn(filled = true) }
internal val BoldPlus by lazy { Lucide.Plus.drawn(3f) }
internal val BoldCheck by lazy { Lucide.Check.drawn(3f) }

/** Lets the content reach into the padding around it, like a negative margin. */
internal fun Modifier.outset(start: Dp = 0.dp, top: Dp = 0.dp, end: Dp = 0.dp, bottom: Dp = 0.dp) = layout { measurable, constraints ->
    val x = (start + end).roundToPx()
    val y = (top + bottom).roundToPx()
    val placeable = measurable.measure(constraints.offset(x, y))
    layout((placeable.width - x).coerceAtLeast(0), (placeable.height - y).coerceAtLeast(0)) { placeable.place(-start.roundToPx(), -top.roundToPx()) }
}

/** `ring-1 ring-foreground/…` */
@Composable
internal fun Modifier.ring(shape: Shape, alpha: Float = 0.06f, color: Color = Sb.colors.text) = border(1.dp, color.copy(alpha = alpha), shape)

/** The round button that makes room for its sheet, with a soft green light around it. */
@Composable
internal fun GlowFab(label: String, hidden: Boolean, anchor: OriginAnchor, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shown = remember { Animatable(if (hidden) 0f else 1f) }
    LaunchedEffect(hidden) { if (hidden) shown.snapTo(0f) else shown.animateTo(1f, tween(300, 150, Motion.EaseOut)) }
    val accent = Sb.colors.accent
    Box(
        Modifier.graphicsLayer {
            alpha = shown.value
            scaleX = 0.75f + 0.25f * shown.value
            scaleY = scaleX
        }.pressable(source, 0.95f).drawBehind {
            val reach = size.width / 2 + 32.dp.toPx()
            drawCircle(
                Brush.radialGradient(0.45f to accent.copy(alpha = 0.16f), 0.62f to accent.copy(alpha = 0.07f), 0.82f to accent.copy(alpha = 0.015f), 1f to Color.Transparent, radius = reach),
                reach,
            )
        }.size(56.dp).anchor(anchor).background(accent, CircleShape)
            .clickable(source, null, enabled = !hidden, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.Plus, null, Modifier.size(24.dp), tint = Tw.zinc900) }
}

/** `headerButton` of `motion/copy-button.tsx`. */
@Composable
internal fun HeaderButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = Sb.colors.muted, enabled: Boolean = true, label: String? = null,
) {
    Row(
        modifier.tap(enabled = enabled, onTap = onClick).heightIn(min = 44.dp).padding(horizontal = 10.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(if (label == null) Modifier else Modifier.semantics { contentDescription = label }),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = color)
        Text(text, style = Sb.type.small, color = color, maxLines = 1)
    }
}

/** Says for a moment that it worked. */
@Composable
internal fun CopyButton(label: String, enabled: Boolean = true, onCopied: () -> Unit = {}, text: () -> String) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var copied by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(copied) {
        val worked = copied ?: return@LaunchedEffect
        delay(1_400)
        copied = null
        if (worked) onCopied()
    }
    HeaderButton(
        t(when (copied) { null -> "todo.copy.copy"; true -> "common.copy.copied"; false -> "common.copy.failed" }),
        {
            copied = runCatching { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(t("todo.title"), text())) }.isSuccess
            haptics.tick()
        },
        icon = when (copied) { null -> Lucide.Copy; true -> Lucide.Check; false -> Lucide.X },
        color = when (copied) { null -> Sb.colors.muted; true -> Sb.colors.accent; false -> Sb.colors.danger },
        enabled = enabled, label = label.takeIf { copied == null },
    )
}
