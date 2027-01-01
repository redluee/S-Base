package nl.sbase.finance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics

/** Colours of `frontend/src/app/finance/finance.css` that the shared palette does not have. */
internal object Fin {
    val strong = Color(0xFFF1F5F4)
    val soft = Color(0xFFC9D1CF)
    val seg = Color(0xFFB4BEBB)
    val label = Color(0xFF9FB0AB)
    val out = Color(0xFF9AA6A3)
    val transfer = Color(0xFFD9CBB0)
    val ring = Color(0xFF4A5552)
    val budget = Color(0xFF10231E)
    val budgetTrack = Color(0xFF1C3630)
    val budgetLabel = Color(0xFF8FA9A1)
    val budgetNote = Color(0xFFA3BAB3)
    val dangerText = Color(0xFFF2D4CF)
    val grid = Color(0x12E6EBEA)
    val hairline = Color(0x14E6EBEA)
    val dash = Color(0x29E6EBEA)
    val cursor = Color(0x59E6EBEA)
    val glass = Color(0xFF161C1B)
    val tooltip = Color(0xF7141A19)
    val group = RoundedCornerShape(20.dp)

    private val accounts = mapOf(
        "green" to Color(0xFF00E3A4), "lime" to Color(0xFFA8EB3C), "yellow" to Color(0xFFFFD84A), "orange" to Color(0xFFFF9A3D),
        "pink" to Color(0xFFFF5FB0), "violet" to Color(0xFFA07CFF), "blue" to Color(0xFF4D9DFF), "cyan" to Color(0xFF2ED3F0),
    )

    fun account(color: String) = accounts[color] ?: accounts.getValue("green")
}

/** Shapes of `shapes.tsx` and `account-icon.tsx`, in a field of 24 by 24. */
internal object Shapes {
    private fun path(data: String): Path = PathParser().parsePathString(data).toPath().apply { fillType = PathFillType.EvenOdd }
    val circle = path("M12 2a10 10 0 1 0 .001 0Z")
    val square = path("M3 3h18v18H3Z")
    val triangle = path("M12 2L22.5 21H1.5Z")
    val diamond = path("M12 1L23 12L12 23L1 12Z")
    val ring = path("M12 2a10 10 0 1 0 .001 0ZM12 7a5 5 0 1 1-.001 0Z")
    val toggle = path("M12 2a10 10 0 1 0 .001 0ZM12 6.5a5.5 5.5 0 1 1-.001 0Z")
    val thinRing = path("M12 2a10 10 0 1 0 .001 0ZM12 4a8 8 0 1 1-.001 0Z")

    /** Back and front. */
    val accounts: Map<String, Pair<Path, Path>> = mapOf(
        "piggy" to ("M13 5c-5 0-9 3-9 7.5 0 2.2 1 4 2.5 5.2V21h3v-2.2a11 11 0 0 1 4 0V21h3v-2.7c1.5-1.3 3-2.8 3.4-4.3H22v-4h-1.7C19.4 7.1 16.6 5 13 5ZM12 0.4a2.2 2.2 0 1 0 .001 0Z" to
            "M13 5c-5 0-9 3-9 7.5 0 2.2 1 4 2.5 5.2V21h3v-2.2a11 11 0 0 1 4 0V21h3v-2.7c1.5-1.3 3-2.8 3.4-4.3H22v-4h-1.7C19.4 7.1 16.6 5 13 5ZM17 9a1.2 1.2 0 1 0 .001 0ZM9.5 7.2h5v1.8h-5Z"),
        "cap" to ("M12 3L23 8.5L12 14L1 8.5Z" to "M6 11.5v4.5c0 1.7 2.7 3 6 3s6-1.3 6-3v-4.5l-6 3ZM20 9.5h1.6v6.5H20Z"),
        "coin" to ("M12 2a10 10 0 1 0 .001 0Z" to "M12 2a10 10 0 1 0 .001 0ZM12 4.6a7.4 7.4 0 1 1-.001 0ZM10.8 7.5h2.4v9h-2.4Z"),
        "note" to ("M2 6h20v12H2Z" to "M12 9a3 3 0 1 0 .001 0ZM4.5 8.5h3v2h-3ZM16.5 13.5h3v2h-3Z"),
        "invoice" to ("M5 2h14v20l-2.33-1.5L14.33 22 12 20.5 9.67 22l-2.34-1.5L5 22Z" to "M8 6.5h8v2H8ZM8 10.5h8v2H8ZM8 14.5h5v2H8Z"),
        "hand" to ("M5 14h6.5c1.4 0 2.5 1 2.5 2.3h4.3l2.9-1.7c.9-.5 2 .1 2 1.1 0 .4-.2.8-.5 1.1L18 21H5Z" to "M1 13h4v9H1ZM14 3a3.5 3.5 0 1 0 .001 0Z"),
        "wallet" to ("M2 7h18a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2Z" to "M2 7V6a3 3 0 0 1 3-3h11v4ZM15.5 11H22v5h-6.5a2.5 2.5 0 0 1 0-5Z"),
        "card" to ("M2 5h20v14H2Z" to "M2 8h20v3H2ZM5 14h5v2H5Z"),
        "house" to ("M12 2L22 10.5V22H2V10.5Z" to "M12 2L22 10.5V22H2V10.5ZM9.5 14h5v8h-5Z"),
        "case" to ("M2 7h20v13H2Z" to "M8 7V4.5A1.5 1.5 0 0 1 9.5 3h5A1.5 1.5 0 0 1 16 4.5V7h-2V5h-4v2ZM2 12h20v2H2Z"),
    ).mapValues { (_, parts) -> path(parts.first) to path(parts.second) }
}

private fun DrawScope.glyph(path: Path, color: Color) =
    scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(path, color) }

@Composable
internal fun Glyph(path: Path, color: Color, modifier: Modifier = Modifier.size(16.dp)) = Canvas(modifier) { glyph(path, color) }

@Composable
internal fun AccountGlyph(look: Appearance, modifier: Modifier = Modifier.size(28.dp), back: Float = 0.45f, front: Float = 1f) {
    val (behind, ahead) = Shapes.accounts.getValue(look.icon)
    val color by animateColorAsState(Fin.account(look.color), label = "accountColor")
    Canvas(modifier) {
        glyph(behind, color.copy(alpha = back))
        glyph(ahead, color.copy(alpha = front))
    }
}

@Composable
internal fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = Sb.colors.muted) = Text(
    text.uppercase(), modifier.semantics { contentDescription = text },
    style = Sb.type.small.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em), color = color,
    maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/** The width of a figure in the display font, in em. */
private fun widthOf(text: String): Float {
    var width = 0f
    for (char in text) width += if (char.isDigit()) 0.6f else if (char in "., \u00a0") 0.26f else 0.64f
    return width.coerceAtLeast(1f)
}

/** A figure on one line: as large as [style] says, or smaller when that does not fit. Never cut off. */
@Composable
internal fun Figure(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Fin.strong, template: String = text) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier.heightIn(min = with(density) { style.fontSize.toDp() * 1.08f }), contentAlignment = Alignment.CenterStart) {
        val fits = with(density) { (maxWidth / (widthOf(template) * 1.04f)).toSp() }
        val size: TextUnit = if (fits.value < style.fontSize.value) fits else style.fontSize
        Text(text, style = style.copy(fontSize = size, lineHeight = 1.05.em), color = color, maxLines = 1, softWrap = false)
    }
}

/** An amount that counts to its new value. Only the text inside recomposes while it runs. */
@Composable
internal fun CountingFigure(
    cents: Long, style: TextStyle, modifier: Modifier = Modifier, color: Color = Fin.strong, format: (Long) -> String = Money::exact,
) {
    var from by remember { mutableLongStateOf(cents) }
    var to by remember { mutableLongStateOf(cents) }
    val progress = remember { Animatable(1f) }
    val calm = Sb.reducedMotion
    LaunchedEffect(cents) {
        if (cents == to) return@LaunchedEffect
        from = between(from, to, progress.value)
        to = cents
        if (calm) progress.snapTo(1f) else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(700, easing = EaseOutCubic))
        }
    }
    Figure(format(between(from, to, progress.value)), style, modifier, color, template = format(to))
}

private fun between(from: Long, to: Long, progress: Float) =
    if (progress >= 1f) to else from + ((to - from) * progress.toDouble()).toLong()

internal val EaseOutCubic = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

@Composable
internal fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true, fill: Color = Sb.colors.surface) =
    SbIconButton(icon, label, onClick, fill = fill, enabled = enabled, iconSize = 20.dp)

/** One line of context: what is missing, or what was counted. */
@Composable
internal fun NoticeRow(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(top = 6.dp).size(6.dp).background(if (strong) Fin.soft else Fin.ring, CircleShape))
        Text(text, style = Sb.type.small, color = if (strong) Fin.soft else Sb.colors.muted)
    }
}

/** A quiet block in a card or sheet; coral when something is wrong. */
@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier, error: Boolean = false) = Text(
    text,
    modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (error) Sb.colors.dangerSurface else Sb.colors.inset)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    style = Sb.type.small, color = if (error) Fin.dangerText else Fin.soft,
)

/** One choice out of a few. Green for what the whole page shows, quiet for a filter. */
@Composable
internal fun <T> Pills(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    val haptics = rememberHaptics()
    val place by animateFloatAsState(
        options.indexOfFirst { it.first == selected }.coerceAtLeast(0).toFloat(),
        if (Sb.reducedMotion) snap() else spring(0.68f, Spring.StiffnessMediumLow), label = "pill",
    )
    BoxWithConstraints(modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Sb.colors.surface).padding(4.dp)) {
        val width = maxWidth / options.size
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset((width * place).roundToPx(), 0) }.width(width).fillMaxHeight().clip(CircleShape)
                .background(if (accent) Sb.colors.accent else Sb.colors.raised),
        )
        Row {
            for ((value, text) in options) {
                val isOn = value == selected
                val ink by animateColorAsState(
                    when {
                        isOn && accent -> Sb.colors.onAccent
                        isOn -> Fin.strong
                        accent -> Fin.seg
                        else -> Sb.colors.subtle
                    },
                    label = "pillInk",
                )
                Box(
                    Modifier.width(width).fillMaxHeight().clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) {
                            if (!isOn) haptics.tick()
                            onSelect(value)
                        }
                        .semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = isOn },
                    contentAlignment = Alignment.Center,
                ) {
                    FittedText(text, Sb.type.label.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, textAlign = TextAlign.Center), ink, Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

/** A large shape that bleeds off the corner of a card, without making the card larger. */
@Composable
internal fun BoxScope.Ghost(path: Path, color: Color, size: Dp, side: Alignment, x: Dp, y: Dp) =
    Glyph(path, color, Modifier.matchParentSize().wrapContentSize(side, unbounded = true).offset(x, y).size(size))

internal val amountStyle: TextStyle
    @Composable get() = Sb.type.number.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)

/** One line that gets smaller instead of losing its end, for labels in a fixed width. */
@Composable
internal fun FittedText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = BasicText(
    text, modifier, style.copy(color = color), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
    autoSize = TextAutoSize.StepBased(5.sp, style.fontSize, 0.5.sp),
)

/** With large text an amount goes under the name instead of next to it. */
internal val hasLargeText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.25f

internal fun groupShape(isFirst: Boolean, isLast: Boolean): Shape {
    val top = if (isFirst) 20.dp else 0.dp
    val bottom = if (isLast) 20.dp else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** A line in a list in a sheet. */
@Composable
internal fun PlainRow(title: String, detail: String, amount: String, shape: Shape, color: Color = Sb.colors.text, fill: Color = Sb.colors.surface) {
    Row(
        Modifier.fillMaxWidth().clip(shape).background(fill).padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title.trim().ifEmpty { t("finance.transactions.unnamed") }, style = Sb.type.label.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hasLargeText) Text(amount, style = amountStyle, color = color, maxLines = 1)
        }
        if (!hasLargeText) Text(amount, style = amountStyle, color = color, maxLines = 1)
    }
}

/** The square that shows whether something is chosen. */
@Composable
internal fun Tick(checked: Boolean, modifier: Modifier = Modifier, round: Boolean = false) {
    val size by animateFloatAsState(if (checked) 1f else 0.88f, spring(0.5f, 700f), label = "tick")
    val shape = if (round) CircleShape else RoundedCornerShape(8.dp)
    Box(
        modifier.size(24.dp).graphicsLayer {
            scaleX = size
            scaleY = size
        }.background(if (checked) Sb.colors.accent else Color.Transparent, shape).border(2.dp, if (checked) Sb.colors.accent else Fin.ring, shape),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.onAccent) }
}
