package nl.sbase.minor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.tap

internal val Small = RoundedCornerShape(4.dp)
internal val Control = RoundedCornerShape(8.dp)
internal val Inner = RoundedCornerShape(12.dp)
internal val Outer = RoundedCornerShape(16.dp)

/** Tailwind's `transition-all`. */
@Composable
internal fun Color.eased(): Color = animateColorAsState(this, tween(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut), label = "colour").value

/** [Brand] is the one green button, [Grey] the `zinc-800` one, [Plain] only text. */
internal enum class Look { Brand, Grey, Plain, Red, Amber }

/** A button of this module: at least 44 high, `text-xs font-semibold`. Without [text] it is a square with its name in [label]. */
@Composable
internal fun Push(
    text: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    look: Look = Look.Grey,
    icon: ImageVector? = null,
    label: String? = null,
    enabled: Boolean = true,
    iconTint: Color? = null,
    color: Color? = null,
    fill: Color? = null,
    iconSize: Dp = 14.dp,
    padding: Dp = 14.dp,
    radius: Dp = 8.dp,
) {
    val ink = LocalInk.current
    val shape = RoundedCornerShape(radius)
    val ground = fill ?: when (look) {
        Look.Brand -> ink.brand
        Look.Grey -> ink.zinc800
        Look.Amber -> tw.amber500
        else -> Color.Transparent
    }
    val tint = color ?: when (look) {
        Look.Brand -> Sb.colors.onAccent
        Look.Amber -> ink.zinc950
        Look.Grey -> ink.zinc200
        Look.Plain -> ink.zinc400
        Look.Red -> ink.red400
    }
    Row(
        modifier.alpha(if (enabled) 1f else 0.5f).tap(enabled, shape = shape, onTap = onClick)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
            .background(ground.eased(), shape).then(if (look == Look.Grey) Modifier.border(1.dp, ink.edge, shape) else Modifier)
            .defaultMinSize(44.dp, 44.dp).padding(horizontal = if (text == null) 0.dp else padding, vertical = 4.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(iconSize), tint = (iconTint ?: tint).eased())
        if (text != null) Text(text, style = type(12, if (look == Look.Plain) 400 else 600), color = tint.eased(), textAlign = TextAlign.Center)
    }
}

/** An icon that can be pressed, without a fill. */
@Composable
internal fun Glyph(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalInk.current.zinc400, size: Dp = 16.dp, enabled: Boolean = true) =
    Box(modifier.size(44.dp).alpha(if (enabled) 1f else 0.3f).tap(enabled, shape = Control, onTap = onClick).semantics { contentDescription = label }, Alignment.Center) {
        Icon(icon, null, Modifier.size(size), tint = tint.eased())
    }

/** A text with an arrow that leads to another page. */
@Composable
internal fun More(text: String, onClick: () -> Unit, color: Color = LocalInk.current.brand, arrow: Boolean = true) = Row(
    Modifier.heightIn(min = 44.dp).tap(shape = Small, onTap = onClick), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    Text(text, style = type(12, 600), color = color)
    if (arrow) Icon(Lucide.ArrowRight, null, Modifier.size(12.dp), tint = color)
}

/** `rounded-2xl bg-zinc-900/80 border-white/10`, the card of every page. */
@Composable
internal fun Panel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    shape: RoundedCornerShape = Outer,
    fill: Color = LocalInk.current.zinc900.copy(alpha = 0.8f),
    edge: Color = LocalInk.current.edge,
    gap: Dp = 0.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.fillMaxWidth().then(if (onClick != null) Modifier.tap(shape = shape, onTap = onClick) else Modifier)
        .clip(shape).background(fill).border(1.dp, edge, shape).padding(padding),
    Arrangement.spacedBy(gap), content = content,
)

/** The darker block inside a window or a card. */
@Composable
internal fun Well(modifier: Modifier = Modifier, padding: Dp = 16.dp, gap: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) = Panel(
    modifier, PaddingValues(padding), Inner, LocalInk.current.zinc950, LocalInk.current.faint, gap, content = content,
)

@Composable
internal fun Line(modifier: Modifier = Modifier, color: Color = LocalInk.current.faint) = Box(modifier.fillMaxWidth().height(1.dp).background(color))

/** The heading of a part of a page, with an icon in the brand colour. */
@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, size: Int = 18, tint: Color = LocalInk.current.brand) = Row(
    modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(if (size > 16) 20.dp else 16.dp), tint = tint)
    Text(text, Modifier.semantics { heading() }, style = type(size, 700, spacing = -0.025f), color = LocalInk.current.white)
}

/** The sentence below the title of a page. */
@Composable
internal fun Lead(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = type(14), color = LocalInk.current.zinc400)

/** A small label with an edge and a tint. */
@Composable
internal fun Tag(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalInk.current.zinc300,
    fill: Color = LocalInk.current.zinc950,
    edge: Color = LocalInk.current.faint,
    size: Int = 10,
    isMono: Boolean = true,
    weight: Int = 700,
    shape: RoundedCornerShape = Small,
    horizontal: Dp = 8.dp,
    vertical: Dp = 2.dp,
) = Text(
    text, modifier.background(fill, shape).border(1.dp, edge, shape).padding(horizontal = horizontal, vertical = vertical),
    style = if (isMono) mono(size, weight) else type(size, weight), color = color, maxLines = 1,
)

/** A bar that fills in [millis]. */
@Composable
internal fun Bar(part: Float, modifier: Modifier = Modifier, color: Color = LocalInk.current.brand, track: Color = LocalInk.current.zinc900, height: Dp = 4.dp, millis: Int = 500) {
    val shown = animateFloatAsState(part.coerceIn(0f, 1f), tween(if (Sb.reducedMotion) 0 else millis, easing = Motion.InOut), label = "bar")
    Box(modifier.height(height).clip(CircleShape).background(track)) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight().drawBehind {
                if (shown.value > 0f) drawRoundRect(color, size = Size(size.width * shown.value, size.height), cornerRadius = CornerRadius(size.height / 2))
            },
        )
    }
}

/** An empty list: an icon, a sentence and what to do about it. */
@Composable
internal fun Nothing(text: String, icon: ImageVector? = null, title: String? = null, modifier: Modifier = Modifier, buttons: @Composable () -> Unit = {}) = Panel(
    modifier, PaddingValues(if (icon == null) 32.dp else 40.dp), fill = LocalInk.current.zinc900.copy(alpha = 0.4f),
) {
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        if (icon != null) Icon(icon, null, Modifier.size(32.dp), tint = LocalInk.current.zinc600)
        if (title != null) Text(title, style = type(14, 600), color = LocalInk.current.zinc300, textAlign = TextAlign.Center)
        Text(text, style = type(12), color = LocalInk.current.zinc400, textAlign = TextAlign.Center)
        buttons()
    }
}
