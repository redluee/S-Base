package nl.sbase.finance

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Ellipsis
import kotlin.Unit
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** `text-fin-*` with `fin-num`: numbers in the display font. */
internal object Num {
    private val base: TextStyle @Composable get() = Sb.type.number.copy(fontWeight = FontWeight.Bold)
    @Composable private fun of(size: Int, height: Float, spacing: Float) = base.copy(fontSize = size.sp, lineHeight = height.em, letterSpacing = spacing.em)

    val hero: TextStyle @Composable get() = of(60, 0.95f, -0.045f)
    val total: TextStyle @Composable get() = of(52, 1f, -0.04f)
    val figure: TextStyle @Composable get() = of(30, 1.1f, -0.02f)
    val amount: TextStyle @Composable get() = of(24, 1.1f, -0.02f)
    val stat: TextStyle @Composable get() = of(20, 1.2f, -0.01f)
    val step: TextStyle @Composable get() = of(18, 1.3f, 0f)
}

/** The sizes of Inter in this module, with the weight that most texts have. */
internal object Say {
    /** `text-fin-body font-semibold` */
    val name: TextStyle @Composable get() = Sb.type.text.copy(fontWeight = FontWeight.SemiBold)
    /** `text-sm` */
    val note: TextStyle @Composable get() = Sb.type.text.copy(fontSize = 14.sp, lineHeight = 1.43.em)
    /** `text-fin-meta font-medium` */
    val meta: TextStyle @Composable get() = Sb.type.small.copy(fontWeight = FontWeight.Medium)
    /** `text-xs` */
    val tiny: TextStyle @Composable get() = Sb.type.small.copy(fontSize = 12.sp, lineHeight = 1.33.em)
}

internal val amountStyle: TextStyle
    @Composable get() = Sb.type.number.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)

/** `fin-eyebrow`, or `fin-eyebrow-sm` with [small]. */
@Composable
internal fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = Sb.colors.muted, small: Boolean = false, lines: Int = 1) = Text(
    text.uppercase(), modifier.semantics { contentDescription = text },
    style = Sb.type.small.copy(fontSize = if (small) 12.sp else 13.sp, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em),
    color = color, maxLines = lines, overflow = TextOverflow.Ellipsis,
)

/** A figure on one line: as large as [style] says, or smaller when [template] does not fit. Never cut off, and exactly as high as its line. */
@Composable
internal fun Figure(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = FinColors.strong, template: String = text) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val wanted = remember(template, style, density) { measurer.measure(template, style, maxLines = 1, softWrap = false).size.width }
        val room = constraints.maxWidth
        // In pixels, because Android enlarges small text more than large text.
        val size = if (wanted > room) with(density) { (style.fontSize.toPx() * room * 0.98f / wanted).toSp() } else style.fontSize
        val height = with(density) { size.toDp() } * (if (style.lineHeight.isEm) style.lineHeight.value else 1.2f)
        Text(text, Modifier.height(height).wrapContentHeight(unbounded = true), style = style.copy(fontSize = size), color = color, maxLines = 1, softWrap = false)
    }
}

internal const val TWEEN_MS = 820
private val EaseCubic = Easing { part -> 1 - (1 - part) * (1 - part) * (1 - part) }
/** The back-out of `easeBack` in `finance-overview.ts`, for shapes. */
internal val EaseBack = Easing { part -> 1 + 2.15f * (part - 1) * (part - 1) * (part - 1) + 1.15f * (part - 1) * (part - 1) }

/** `use-tween.ts` for an amount: counts from zero at first, then from what is on the screen to each new value. */
@Stable
internal class Tween(private val calm: Boolean) {
    private var from = 0L
    var target by mutableLongStateOf(0L)
        private set
    private val progress = Animatable(1f)
    private var started = false
    val value: Long get() = if (calm || progress.value >= 1f) target else from + ((target - from) * progress.value.toDouble()).toLong()

    suspend fun run(next: Long) {
        if (started && next == target) return
        from = if (started) value else 0L
        started = true
        progress.snapTo(0f)
        target = next
        if (calm) progress.snapTo(1f) else progress.animateTo(1f, tween(TWEEN_MS, easing = EaseCubic))
    }
}

@Composable
internal fun rememberTween(cents: Long): Tween {
    val calm = Sb.reducedMotion
    val tween = remember { Tween(calm) }
    LaunchedEffect(cents) { tween.run(cents) }
    return tween
}

/** An amount that counts to its value. Only the text inside recomposes while it runs. */
@Composable
internal fun CountingFigure(tween: Tween, style: TextStyle, modifier: Modifier = Modifier, color: Color = FinColors.strong, format: (Long) -> String = Money::exact) =
    Figure(format(tween.value), style, modifier, color, template = format(tween.target))

/** `RoundButton`: a round button of 44, 48 or 52. */
@Composable
internal fun RoundButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Color = Sb.colors.surface, size: Dp = 48.dp,
    content: @Composable () -> Unit,
) = Box(
    modifier.size(size).graphicsLayer { alpha = if (enabled) 1f else 0.35f }.tap(enabled, shape = CircleShape, onTap = onClick)
        .background(fill, CircleShape).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { content() }

@Composable
internal fun RoundButton(
    icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Color = Sb.colors.surface,
    size: Dp = 48.dp, tint: Color = Sb.colors.text,
) = RoundButton(label, onClick, modifier, enabled, fill, size) { Icon(icon, null, Modifier.size(20.dp), tint = tint) }

/** One line of context: what is missing, or what was counted. */
@Composable
internal fun NoticeRow(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.padding(top = 7.dp).size(6.dp).background(if (strong) FinColors.soft else FinColors.ring, CircleShape))
        Text(text, style = Say.meta, color = if (strong) FinColors.soft else Sb.colors.muted)
    }
}

/** `ImportHint`: a quiet block in a card or sheet; coral when something is wrong. */
@Composable
internal fun Hint(text: String, modifier: Modifier = Modifier, error: Boolean = false) = Text(
    text,
    modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (error) Sb.colors.dangerSurface else Sb.colors.inset)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    style = Sb.type.small.copy(lineHeight = 1.625.em), color = if (error) FinColors.dangerText else FinColors.soft,
)

/** `EmptyNote`: a quiet line in the middle of an empty list. */
@Composable
internal fun EmptyNote(text: String) =
    Text(text, Modifier.fillMaxWidth().padding(vertical = 32.dp), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)

/** One choice out of a few. Green for what the whole page shows, quiet for a filter. */
@Composable
internal fun <T> Pills(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, accent: Boolean = false) {
    val haptics = rememberHaptics()
    val place by animateFloatAsState(
        options.indexOfFirst { it.first == selected }.coerceAtLeast(0).toFloat(),
        if (Sb.reducedMotion) snap() else tween(560, easing = Motion.Slide), label = "pill",
    )
    BoxWithConstraints(modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Sb.colors.surface).padding(4.dp)) {
        val width = maxWidth / options.size
        Box(
            Modifier.width(width).fillMaxHeight().graphicsLayer { translationX = size.width * place }
                .background(if (accent) Sb.colors.accent else Sb.colors.raised, CircleShape),
        )
        Row {
            for ((value, text) in options) {
                val isOn = value == selected
                val ink by animateColorAsState(
                    when {
                        isOn && accent -> Sb.colors.onAccent
                        isOn -> FinColors.strong
                        accent -> FinColors.seg
                        else -> Sb.colors.subtle
                    },
                    tween(300, easing = Motion.Ease), label = "pillInk",
                )
                val source = remember { MutableInteractionSource() }
                Box(
                    Modifier.width(width).fillMaxHeight().then(if (accent) Modifier.pressable(source) else Modifier).clip(CircleShape)
                        .clickable(source, null, role = Role.Tab) {
                            if (!isOn) haptics.tick()
                            onSelect(value)
                        }
                        .semantics { this.selected = isOn },
                    contentAlignment = Alignment.Center,
                ) { FittedText(text, Say.note.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center), ink, Modifier.padding(horizontal = 6.dp)) }
            }
        }
    }
}

/** A large shape that bleeds off the corner of a card, without making the card larger. */
@Composable
internal fun BoxScope.Ghost(path: Path, color: Color, size: Dp, side: Alignment, x: Dp, y: Dp) =
    Glyph(path, color, Modifier.matchParentSize().wrapContentSize(side, unbounded = true).offset(x, y).size(size))

/** One line that gets smaller instead of losing its end, for labels in a fixed width. */
@Composable
internal fun FittedText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = BasicText(
    text, modifier, style.copy(color = color), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
    autoSize = TextAutoSize.StepBased(5.sp, style.fontSize, 0.5.sp),
)

/** With large text an amount goes under the name instead of next to it. */
internal val hasLargeText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.25f

internal fun groupShape(isFirst: Boolean, isLast: Boolean, radius: Dp = 20.dp): Shape {
    val top = if (isFirst) radius else 0.dp
    val bottom = if (isLast) radius else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** A line in a list in a sheet. */
@Composable
internal fun PlainRow(title: String, detail: String, amount: String, shape: Shape, color: Color = Sb.colors.text, fill: Color = Sb.colors.surface) {
    Row(
        Modifier.fillMaxWidth().clip(shape).background(fill).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title.trim().ifEmpty { t("finance.transactions.unnamed") }, style = Say.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = Say.meta, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (hasLargeText) Text(amount, style = amountStyle, color = color, maxLines = 1)
        }
        if (!hasLargeText) Text(amount, style = amountStyle, color = color, maxLines = 1)
    }
}

/** The box that shows whether something is chosen. */
@Composable
internal fun Tick(checked: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp, radius: Dp = 7.dp) {
    val grown by animateFloatAsState(if (checked) 1f else 0.9f, tween(420, easing = Motion.Press), label = "tick")
    val fill by animateColorAsState(if (checked) Sb.colors.accent else Color.Transparent, tween(420, easing = Motion.Ease), label = "tickFill")
    val edge by animateColorAsState(if (checked) Sb.colors.accent else FinColors.ring, tween(420, easing = Motion.Ease), label = "tickEdge")
    val calm = Sb.reducedMotion
    Box(
        modifier.size(size).graphicsLayer {
            scaleX = if (calm) 1f else grown
            scaleY = scaleX
        }.background(fill, RoundedCornerShape(radius)).border(2.dp, edge, RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) { if (checked) LineIcon(Lines.CHECK, Sb.colors.onAccent, Modifier.size(size * 0.58f), 3.5f) }
}

/** The dot of a choice out of a list. */
@Composable
internal fun Radio(checked: Boolean) {
    val fill by animateColorAsState(if (checked) Sb.colors.accent else Color.Transparent, tween(200, easing = Motion.InOut), label = "radio")
    val edge by animateColorAsState(if (checked) Sb.colors.accent else Sb.colors.line, tween(200, easing = Motion.InOut), label = "radioEdge")
    Box(Modifier.size(24.dp).background(fill, CircleShape).border(2.dp, edge, CircleShape), contentAlignment = Alignment.Center) {
        if (checked) Box(Modifier.size(8.dp).background(Sb.colors.onAccent, CircleShape))
    }
}

/** The thin line that separates parts of a card. */
@Composable
internal fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(FinColors.divider))
