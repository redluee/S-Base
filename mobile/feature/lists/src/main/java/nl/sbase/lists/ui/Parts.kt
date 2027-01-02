package nl.sbase.lists.ui

import nl.sbase.core.ui.Accents
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.OriginAnchor
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.anchor
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.Progress

/** The same icon with a fill or a heavier line, as the web gives to `fill-brand` and `strokeWidth`. */
internal fun ImageVector.drawn(width: Float = 2f, filled: Boolean = false): ImageVector = ImageVector.Builder(name + width + filled, 24.dp, 24.dp, 24f, 24f).apply {
    for (node in root) if (node is VectorPath) addPath(
        node.pathData, fill = if (filled) SolidColor(Color.Black) else null, stroke = SolidColor(Color.Black), strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    )
}.build()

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

/** `pillButton` of `shared/list-theme.ts`; with a [fill] it is the one that stands out. */
@Composable
internal fun Pill(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, fill: Color? = null, color: Color = if (fill == null) Sb.colors.text else Accents.inkOn(fill),
    enabled: Boolean = true,
) {
    Row(
        modifier.tap(enabled = enabled, shape = CircleShape, onTap = onClick).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .background(fill ?: Sb.colors.text.copy(alpha = 0.06f), CircleShape).then(if (fill == null) Modifier.ring(CircleShape, 0.1f) else Modifier)
            .heightIn(min = 44.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = color)
        Text(text, style = if (fill == null) Sb.type.text else Sb.type.text.copy(fontWeight = FontWeight.Medium), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** `shared/add-fab.tsx`: makes room while its sheet is open. */
@Composable
internal fun AddFab(label: String, color: Color, hidden: Boolean, anchor: OriginAnchor, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shown = remember { Animatable(if (hidden) 0f else 1f) }
    LaunchedEffect(hidden) { if (hidden) shown.snapTo(0f) else shown.animateTo(1f, tween(300, easing = Motion.EaseOut)) }
    Box(
        modifier.graphicsLayer {
            alpha = shown.value
            scaleX = 0.75f + 0.25f * shown.value
            scaleY = scaleX
        }.pressable(source, 0.95f).size(56.dp).anchor(anchor).background(color, CircleShape)
            .clickable(source, null, enabled = !hidden, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(Lucide.Plus, null, Modifier.size(24.dp), tint = Accents.inkOn(color)) }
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
internal fun CopyButton(label: String, text: String = t("lists.copy"), copy: () -> Boolean) {
    val haptics = rememberHaptics()
    var copied by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(copied) {
        if (copied == null) return@LaunchedEffect
        delay(1_400)
        copied = null
    }
    HeaderButton(
        when (copied) { null -> text; true -> t("common.copy.copied"); false -> t("common.copy.failed") },
        {
            copied = copy()
            haptics.tick()
        },
        icon = when (copied) { null -> Lucide.Copy; true -> Lucide.Check; false -> Lucide.X },
        color = when (copied) { null -> Sb.colors.muted; true -> Sb.colors.accent; false -> Sb.colors.danger },
        label = label.takeIf { copied == null },
    )
}

/** `motion/chip.tsx`, which may have a [count] or a [note] behind it. */
@Composable
internal fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, count: Int = 0, note: String? = null) {
    val base = Sb.colors.text
    val quick = tween<Color>(150, easing = Motion.Out)
    val fill by animateColorAsState(base.copy(alpha = if (selected) 0.12f else 0.04f), quick, label = "chip")
    val edge by animateColorAsState(base.copy(alpha = if (selected) 0.15f else 0f), quick, label = "chipEdge")
    val ink by animateColorAsState(if (selected) base else Sb.colors.muted, quick, label = "chipInk")
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(10.dp)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.clickable(source, null, role = Role.Button) {
            haptics.tick()
            onClick()
        }.semantics { this.selected = selected }.heightIn(min = 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.pressable(source).background(fill, shape).border(1.dp, edge, shape).heightIn(min = 32.dp).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, style = Sb.type.label.copy(letterSpacing = 0.em), color = ink, maxLines = 1)
            val small = Sb.type.tiny.copy(fontFeatureSettings = "tnum")
            if (count > 0) Text(count.toString(), style = small, color = if (Sb.colors.isLight) Sb.colors.muted else ink.copy(alpha = 0.6f), maxLines = 1)
            if (note != null) Text(note, style = small, color = if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.7f), maxLines = 1)
        }
    }
}

/** Chips in one line that runs on past the edges of the page. */
@Composable
internal fun ChipLine(label: String, modifier: Modifier = Modifier, bleed: Dp = 16.dp, gap: Dp = 4.dp, chips: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().outset(start = bleed, end = bleed).semantics { contentDescription = label }.horizontalScroll(rememberScrollState()).padding(horizontal = bleed),
        horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically, content = chips,
    )
}

/** The ring in the colour of the category, `todo/task-check.tsx`. It pops and sends out a wave when [checked] turns on. */
@Composable
internal fun TaskCheck(color: Color, checked: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val calm = Sb.reducedMotion
    val fill by animateFloatAsState(if (checked) 1f else 0f, tween(150, easing = Motion.Out), label = "checkFill")
    val mark by animateFloatAsState(
        if (checked) 1f else 0f, if (calm) snap() else if (checked) tween(200, 75, Motion.Out) else tween(100, easing = Motion.Out), label = "checkMark",
    )
    val play = remember { Animatable(1f) }
    var armed by remember { mutableStateOf(!checked) }
    LaunchedEffect(checked) {
        if (!checked) armed = true
        else if (armed && !calm) {
            play.snapTo(0f)
            play.animateTo(1f, tween(CHECK_RING, easing = LinearEasing))
        }
    }
    val ink = Accents.inkOn(color)
    Canvas(modifier.size(size)) {
        val now = play.value
        if (now < 1f) {
            val at = Motion.EaseOut.transform(now)
            drawCircle(color.copy(alpha = 0.55f * (1 - at)), this.size.minDimension / 2 * (1 + 0.9f * at))
        }
        val pop = (now * CHECK_RING / CHECK_POP).coerceAtMost(1f)
        val grown = if (pop < 0.6f) 0.82f + 0.26f * Motion.EaseOut.transform(pop / 0.6f) else 1.08f - 0.08f * Motion.EaseOut.transform((pop - 0.6f) / 0.4f)
        scale(if (now < 1f) grown else 1f) {
            val unit = this.size.minDimension / 24
            if (fill > 0f) drawCircle(color.copy(alpha = fill), 10.5f * unit)
            drawCircle(color.copy(alpha = 0.7f + 0.3f * fill), 10.5f * unit, style = Stroke(2 * unit))
            if (mark <= 0f) return@scale
            val check = Path().apply {
                moveTo(7.4f * unit, 12.4f * unit)
                relativeLineTo(3.1f * unit, 3.1f * unit)
                relativeLineTo(6.1f * unit, -6.6f * unit)
            }
            val part = Path()
            PathMeasure().apply { setPath(check, false) }.let { it.getSegment(0f, it.length * mark, part) }
            drawPath(part, ink, style = Stroke(2.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private const val CHECK_RING = 520
private const val CHECK_POP = 260

/** The icon of a list on a tint of its colour: `CategoryTile` of `motion/category-icon.tsx`. */
@Composable
internal fun CategoryTile(icon: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(36.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        Icon(ListLook.icon(icon), null, Modifier.size(18.dp), tint = color)
    }
}

/** The ring of a checklist with the score in it. */
@Composable
internal fun ScoreRing(progress: Progress, color: Color, size: Dp, stroke: Dp, calm: Boolean = Sb.reducedMotion, inside: @Composable () -> Unit) {
    val share by animateFloatAsState(progress.share, if (calm) snap() else tween(500, easing = Motion.EaseOut), label = "ring")
    val track = Sb.colors.text.copy(alpha = 0.1f)
    val label = t("lists.checklist.progress", "done" to progress.done, "total" to progress.total)
    Box(
        Modifier.size(size).semantics { contentDescription = label }.drawBehind {
            val line = Stroke(stroke.toPx(), cap = StrokeCap.Round)
            // The web draws it in a box of 80, or 44 for the small one, with the radius a little inside.
            val radius = this.size.width * if (size > 60.dp) 34f / 80 else 18f / 44
            val at = center - Offset(radius, radius)
            drawArc(track, 0f, 360f, false, at, Size(2 * radius, 2 * radius), style = line)
            if (share > 0f) drawArc(color, -90f, 360 * share, false, at, Size(2 * radius, 2 * radius), style = line)
        },
        contentAlignment = Alignment.Center,
    ) { inside() }
}

/** What a list says when there is nothing in it. */
@Composable
internal fun EmptyNote(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center,
)

/** The name above a sheet. */
@Composable
internal fun SheetHeading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(horizontal = 4.dp).semantics { heading() }, style = DisplayText)

/** `font-display text-xl` */
internal val DisplayText: TextStyle @Composable get() = Sb.type.bar.copy(fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = 0.em)

/** What goes in a sheet: the kit leaves a little more room at the sides than the web. */
@Composable
internal fun SheetBody(gap: Dp = 12.dp, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().outset(start = 4.dp, top = 4.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(gap), content = content)
