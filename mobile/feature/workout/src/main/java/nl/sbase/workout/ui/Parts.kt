package nl.sbase.workout.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Pause
import nl.sbase.core.ui.icons.Play
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap

// What the workout pages of the web app are built from: round cards (`rounded-[1.75rem]`), pill buttons and soft layers.

internal val CardShape = RoundedCornerShape(28.dp)
internal val BoxShape = RoundedCornerShape(16.dp)

/** `bg-white/[0.06]`, and the ring of the same strength. */
internal val Soft: Color get() = Tw.white.copy(alpha = 0.06f)
internal val Softer: Color get() = Tw.white.copy(alpha = 0.04f)
internal val SoftLine: Color get() = Tw.white.copy(alpha = 0.1f)

/** A Tailwind text size with its own line height. */
@Composable
@ReadOnlyComposable
internal fun css(size: Int, weight: Int = 400, tabular: Boolean = false, height: Int = LINES[size] ?: (size * 3 / 2)): TextStyle = Sb.type.text.copy(
    fontSize = size.sp, lineHeight = height.sp, fontWeight = FontWeight(weight), fontFeatureSettings = if (tabular) "tnum" else null,
)

private val LINES = mapOf(10 to 15, 11 to 16, 12 to 16, 14 to 20, 16 to 24, 18 to 28, 20 to 28, 24 to 32, 30 to 36, 36 to 40)

@Composable
internal fun RoundCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    ring: Color? = Soft,
    padding: PaddingValues = PaddingValues(16.dp),
    gap: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.fillMaxWidth()
        .then(if (onClick != null) Modifier.tap(shape = CardShape, scale = 0.985f, onTap = onClick) else Modifier)
        .clip(CardShape).background(Sb.colors.surface)
        .then(if (ring != null) Modifier.border(1.dp, ring, CardShape) else Modifier)
        .padding(padding),
    verticalArrangement = Arrangement.spacedBy(gap),
    content = content,
)

@Composable
internal fun SectionHeading(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) = Row(
    modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f).semantics { heading() }, style = css(20, 600))
    trailing()
}

/** `text-xs font-medium uppercase tracking-[0.08em] text-muted-foreground`. */
@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier, size: Int = 12, weight: Int = 500, color: Color = Sb.colors.muted) =
    Text(text.uppercase(), modifier, style = css(size, weight).copy(letterSpacing = (size * 0.08f).sp, hyphens = Hyphens.Auto), color = color, maxLines = 3, overflow = TextOverflow.Ellipsis)

/** A small round label: `rounded-full bg-white/[0.06] px-2.5 py-1 text-xs font-medium`. */
@Composable
internal fun Tag(text: String, modifier: Modifier = Modifier, color: Color = Sb.colors.text, size: Int = 12, fill: Color = Soft, edge: Color? = null) = Text(
    text,
    modifier.clip(CircleShape).background(fill).then(if (edge != null) Modifier.border(1.dp, edge, CircleShape) else Modifier)
        .padding(horizontal = if (size < 12) 8.dp else 10.dp, vertical = if (size < 12) 2.dp else 4.dp),
    style = css(size, 500), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

internal enum class PillKind { Brand, Outline, Soft, Ghost, Danger, DangerOutline }

/** A button as a pill, which is what most buttons of this module are. [glow] is for the one that ends a workout. */
@Composable
internal fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: PillKind = PillKind.Brand,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    iconSize: Dp = 16.dp,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 44.dp,
    padding: Dp = 20.dp,
    style: TextStyle = css(14, 600),
    ink: Color? = null,
    glow: Dp = 0.dp,
    label: String? = null,
) {
    val color = ink ?: when (kind) {
        PillKind.Brand -> Sb.colors.onAccent
        PillKind.Danger, PillKind.DangerOutline -> Sb.colors.danger
        PillKind.Soft -> Sb.colors.accent
        else -> Sb.colors.text
    }
    val fill = when (kind) {
        PillKind.Brand -> Sb.colors.accent
        PillKind.Outline, PillKind.DangerOutline -> Sb.colors.inset
        PillKind.Soft -> Soft
        PillKind.Danger -> Sb.colors.danger.copy(alpha = 0.2f)
        PillKind.Ghost -> Color.Transparent
    }
    val accent = Sb.colors.accent
    Row(
        modifier.then(if (glow > 0.dp) Modifier.glow(accent.copy(alpha = 0.35f), glow) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .tap(enabled = enabled && !busy, shape = CircleShape, onTap = onClick)
            .background(fill)
            .then(if (kind == PillKind.Outline || kind == PillKind.DangerOutline) Modifier.border(1.dp, Sb.colors.field, CircleShape) else Modifier)
            .defaultMinSize(minWidth = 44.dp, minHeight = height)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .padding(horizontal = padding, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = color, strokeWidth = 2.dp)
        else if (icon != null) Icon(icon, null, Modifier.size(iconSize), tint = iconTint ?: color)
        if (text.isNotEmpty()) Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A choice out of a few: ranges, metrics, charts. */
@Composable
internal fun ChoicePill(
    text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    fill: Color = SoftLine, ink: Color = Sb.colors.text, size: Int = 14, padding: Dp = 16.dp, idle: Color = Color.Transparent,
) = Box(
    modifier.tap(shape = CircleShape, onTap = onClick).background(if (selected) fill else idle)
        .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = selected }
        .heightIn(min = 44.dp).padding(horizontal = padding),
    contentAlignment = Alignment.Center,
) { Text(text, style = css(size, 500), color = if (selected) ink else Sb.colors.muted, maxLines = 1) }

/** `box-shadow: 0 0 <blur>` around a pill or circle. */
internal fun Modifier.glow(color: Color, blur: Dp): Modifier = drawBehind {
    val sigma = blur.toPx() / 2
    val paint = Paint().apply {
        asFrameworkPaint().apply {
            this.color = color.toArgb()
            maskFilter = BlurMaskFilter(maxOf(1f, (sigma - 0.5f) / 0.57735f), BlurMaskFilter.Blur.NORMAL)
        }
    }
    drawIntoCanvas { it.drawRoundRect(0f, 0f, size.width, size.height, size.height / 2, size.height / 2, paint) }
}

internal fun Modifier.dashed(color: Color, radius: Dp, stroke: Dp = 1.dp): Modifier = drawBehind {
    val width = stroke.toPx()
    drawRoundRect(
        color, Offset(width / 2, width / 2), androidx.compose.ui.geometry.Size(size.width - width, size.height - width),
        androidx.compose.ui.geometry.CornerRadius(radius.toPx()), Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(width * 3, width * 3))),
    )
}

/** The same icon with another line, or filled as `fill-current` does. */
internal fun ImageVector.drawn(fill: Float = 0f, line: Float? = null): ImageVector = ImageVector.Builder(
    name, defaultWidth, defaultHeight, viewportWidth, viewportHeight,
).apply {
    for (node in root) if (node is VectorPath) addPath(
        node.pathData, fill = if (fill > 0f) SolidColor(Color.Black) else node.fill, fillAlpha = if (fill > 0f) fill else node.fillAlpha,
        stroke = node.stroke, strokeLineWidth = line ?: node.strokeLineWidth, strokeLineCap = node.strokeLineCap, strokeLineJoin = node.strokeLineJoin,
    )
}.build()

internal val PlayFilled by lazy { Lucide.Play.drawn(fill = 1f) }
internal val PauseFilled by lazy { Lucide.Pause.drawn(fill = 1f) }
internal val BoldCheck by lazy { Lucide.Check.drawn(line = 3f) }

/** `animate-scale-in`: 300 ms, each part of the keyframes along the overshooting curve. */
@Composable
internal fun Modifier.scaleIn(): Modifier {
    if (Sb.reducedMotion) return this
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(1f, tween(300, easing = LinearEasing)) }
    return graphicsLayer {
        val now = time.value
        val size = scaleInAt(now)
        scaleX = size
        scaleY = size
        alpha = Motion.Back.transform(now).coerceIn(0f, 1f)
    }
}

internal fun scaleInAt(now: Float): Float =
    if (now < 0.7f) 1.1f * Motion.Back.transform(now / 0.7f) else 1.1f - 0.1f * Motion.Back.transform(((now - 0.7f) / 0.3f).coerceAtMost(1f))

/** Runs to [target] in 700 ms, slower at the end: `exercise-volume-counter.tsx`. */
@Composable
internal fun rememberCountUp(target: Double): Double {
    val calm = Sb.reducedMotion
    var shown by remember { mutableFloatStateOf(target.toFloat()) }
    LaunchedEffect(target) {
        val from = shown
        if (calm || from == target.toFloat()) shown = target.toFloat()
        else Animatable(0f).animateTo(1f, tween(700, easing = LinearEasing)) { shown = nl.sbase.workout.countUp(from, target.toFloat(), value) }
    }
    return if (shown == target.toFloat()) target else shown.toDouble()
}
