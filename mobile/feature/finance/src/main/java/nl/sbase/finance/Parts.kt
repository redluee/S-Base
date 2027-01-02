package nl.sbase.finance

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import kotlin.Unit
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.DayDialog
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Skeleton
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.tap

private val counter = AtomicInteger()

/** Lets the rows that are there when a list appears come in one after the other. Rows that are scrolled to later just are there. */
@Stable
internal class Stagger {
    val id = counter.incrementAndGet()
    var isFresh = true
}

@Composable
internal fun rememberStagger(vararg keys: Any?): Stagger {
    val stagger = remember(*keys) { Stagger() }
    LaunchedEffect(stagger) {
        delay(120)
        stagger.isFresh = false
    }
    return stagger
}

/** `animate-fin-row`, 28 ms after the one before, up to 14 rows. */
@Composable
internal fun Modifier.staggered(stagger: Stagger, index: Int): Modifier {
    val plays = remember(stagger) { stagger.isFresh }
    return if (!plays) this else key(stagger.id) { enter(Entrance.Row, index.coerceAtMost(14) * 28) }
}

/** Plays [entrance] every time this comes into the composition, also when its tab was open before. */
@Composable
internal fun Modifier.arrive(entrance: Entrance, again: Any? = Unit): Modifier {
    val id = remember(again) { counter.incrementAndGet() }
    return key(id) { enter(entrance) }
}

/** A chevron that turns over: `transition-transform`. */
@Composable
internal fun Turning(open: Boolean, size: Dp, color: Color, millis: Int = 460, easing: Easing = Motion.Pop) {
    val turn by animateFloatAsState(if (open) 180f else 0f, if (Sb.reducedMotion) snap() else tween(millis, easing = easing), label = "turn")
    LineIcon(Lines.DOWN, color, Modifier.size(size).graphicsLayer { rotationZ = turn })
}

@Composable
private fun FieldBox(
    label: String, text: String, onTap: () -> Unit, modifier: Modifier, fill: Color, radius: Dp, enabled: Boolean, invalid: Boolean, head: @Composable () -> Unit,
    dim: Boolean = false, icon: @Composable () -> Unit,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    head()
    Row(
        Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.5f }.tap(enabled, shape = RoundedCornerShape(radius), scale = 1f, onTap = onTap).background(fill)
            .then(if (invalid) Modifier.border(1.dp, Sb.colors.danger.copy(alpha = 0.6f), RoundedCornerShape(radius)) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 14.dp).semantics { contentDescription = "$label: $text" },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text, Modifier.weight(1f).clearAndSetSemantics { }, style = Say.name.copy(fontSize = 16.sp), color = if (dim) Sb.colors.muted else Sb.colors.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        icon()
    }
}

/** `Select` of `ui.tsx`. */
@Composable
internal fun <T> Choice(
    label: String, value: T, options: List<Pair<T, String>>, onSelect: (T) -> Unit, modifier: Modifier = Modifier, fill: Color = Sb.colors.raised,
    enabled: Boolean = true, showLabel: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        FieldBox(
            label, options.firstOrNull { it.first == value }?.second.orEmpty(), { open = true }, Modifier, fill, 14.dp, enabled, false,
            head = { if (showLabel) Eyebrow(label, Modifier.clearAndSetSemantics { }, small = true) },
        ) { LineIcon(Lines.DOWN, Sb.colors.text, Modifier.size(14.dp), 3f) }
        SbMenu(open, { open = false }, options.map { (option, text) -> MenuItem(text, selected = option == value) { onSelect(option) } })
    }
}

/** A day, as a date field of the web looks. */
@Composable
internal fun DateBox(
    label: String, day: LocalDate?, onPick: (LocalDate?) -> Unit, modifier: Modifier = Modifier, fill: Color = Sb.colors.raised, radius: Dp = 14.dp,
    small: Boolean = true, clearable: Boolean = false, invalid: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    FieldBox(
        label, day?.let(Days::full) ?: t("app.noDate"), { open = true }, modifier, fill, radius, true, invalid,
        head = { Eyebrow(label, Modifier.clearAndSetSemantics { }, small = small) }, dim = day == null,
    ) { Icon(Lucide.Calendar, null, Modifier.size(18.dp), tint = Sb.colors.text) }
    if (open) DayDialog(day, { open = false }, clearable, onPick)
}

/** `loading-state.tsx`: the shape of the overview while nothing is there yet. */
@Composable
internal fun FinanceSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clearAndSetSemantics { }, verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Skeleton(Modifier.size(128.dp, 16.dp), 8.dp)
                Skeleton(Modifier.fillMaxWidth(0.8f).height(56.dp), 28.dp)
                Skeleton(Modifier.size(192.dp, 16.dp), 8.dp)
            }
            Skeleton(Modifier.fillMaxWidth().height(52.dp), 26.dp)
            Skeleton(Modifier.fillMaxWidth().height(48.dp), 24.dp)
            Skeleton(Modifier.fillMaxWidth().aspectRatio(1.25f), 24.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { Skeleton(Modifier.weight(1f).height(124.dp), 24.dp) } }
    }
}

/** Rows that are still being looked up. */
@Composable
internal fun RowsSkeleton(rows: Int, height: Dp, radius: Dp = 20.dp) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(rows) { Skeleton(Modifier.fillMaxWidth().height(height), 0.dp) }
    }

/** A green light that runs along the bar at the top while something is brought up to date. */
@Composable
internal fun ProgressLine(active: Boolean, modifier: Modifier = Modifier) = AnimatedVisibility(
    active, modifier, enter = fadeIn(tween(300, 150, Motion.InOut)), exit = fadeOut(tween(300, easing = Motion.InOut)),
) {
    val place by rememberInfiniteTransition(label = "progress").animateFloat(-1f, 2.5f, infiniteRepeatable(tween(1100, easing = Motion.Draw)), label = "progressPlace")
    val accent = Sb.colors.accent
    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        val width = size.width * 0.4f
        val left = width * place
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent), left, left + width), Offset(left, 0f), Size(width, size.height))
    }
}

/** A plain field of 48 with text of 16, as `inputClass`. [icon] stands before the text. */
@Composable
internal fun SearchBox(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, fill: Color = Sb.colors.raised, hasIcon: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val accent = Sb.colors.accent
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = placeholder }, singleLine = true, interactionSource = source,
        textStyle = Say.name.copy(fontSize = 16.sp, color = Sb.colors.text), cursorBrush = SolidColor(accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { field ->
            Row(
                Modifier.drawBehind {
                    if (focused) drawRoundRect(accent, Offset(-4.dp.toPx(), -4.dp.toPx()), Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), CornerRadius(18.dp.toPx()), Stroke(2.dp.toPx()))
                }.fillMaxWidth().heightIn(min = 48.dp).background(fill, RoundedCornerShape(14.dp)).padding(start = if (hasIcon) 16.dp else 14.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasIcon) LineIcon(Lines.SEARCH, Sb.colors.muted, Modifier.size(16.dp), 2.25f)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = Say.name.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
                if (value.isNotEmpty()) SbIconButton(Lucide.X, t("app.clear"), { onChange("") }, iconSize = 16.dp)
            }
        },
    )
}
