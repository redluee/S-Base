package nl.sbase.resume.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserRound
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.resume.DESCRIPTION_ADVISED
import nl.sbase.resume.Entry
import nl.sbase.resume.Profile
import nl.sbase.resume.StepRange
import nl.sbase.core.ui.Look

/** `--module-resume`: the identity colour of the module. */
internal val Identity: Color get() = Look.identity("resume")
internal val Edge: Color get() = Tw.white.copy(alpha = if (Look.isLight) 0.15f else 0.2f)
internal val Panel = RoundedCornerShape(18.dp)
internal val Rounded = RoundedCornerShape(14.dp)
internal val Small = RoundedCornerShape(10.dp)

internal val semiBold @Composable get() = Sb.type.text.copy(fontWeight = FontWeight.SemiBold)

/** The pages of the module: `frontend/src/app/resume/subnav.tsx`. */
internal enum class Place(val href: String, val text: String, val icon: ImageVector) {
    Resumes("/resume", "Mijn CV's", Lucide.FileText),
    Profile("/resume/profile", "Profiel", Lucide.UserRound),
    Experience("/resume/experience", "Ervaring", Lucide.Briefcase),
    Education("/resume/education", "Opleidingen", Lucide.GraduationCap),
}

/** Stays where it is when another page opens, because the web keeps the same bar on every page. */
private val place = ScrollState(0)

@Composable
internal fun Subnav(current: Place) {
    val navigate = LocalNavigate.current
    Column {
        Row(Modifier.horizontalScroll(place).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            for (item in Place.entries) Option(t(item.text), item == current, { navigate(item.href) }, icon = item.icon, hasEdge = false, role = Role.Tab)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Edge))
    }
}

/** A choice that takes the colour of the module when it is on. [hasEdge] also draws the edge of one that is off. */
@Composable
internal fun Option(
    text: String,
    isOn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    hasEdge: Boolean = true,
    shape: RoundedCornerShape = Small,
    style: TextStyle = Sb.type.small.copy(fontWeight = FontWeight.SemiBold),
    role: Role = Role.RadioButton,
) {
    val spec = tween<Color>(if (Sb.reducedMotion) 0 else 150, easing = Motion.InOut)
    val ink by animateColorAsState(if (isOn) Identity else Tw.zinc400, spec, label = "ink")
    val fill by animateColorAsState(Identity.copy(alpha = if (!isOn) 0f else if (Sb.colors.isLight) 0.07f else 0.15f), spec, label = "fill")
    val edge by animateColorAsState(if (isOn) Identity.copy(alpha = 0.3f) else if (hasEdge) Edge else Identity.copy(alpha = 0f), spec, label = "edge")
    Row(
        modifier.tap(role = role, shape = shape, onTap = onClick).semantics { selected = isOn }.background(fill).border(1.dp, edge, shape)
            .heightIn(min = 44.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = ink)
        Text(text, style = style, color = ink, maxLines = 1)
    }
}

/** A card of the web module. */
@Composable
internal fun Block(modifier: Modifier = Modifier, title: String? = null, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().background(Tw.zinc900, Panel).border(1.dp, Edge, Panel).padding(16.dp), Arrangement.spacedBy(gap),
) {
    if (title != null) Text(title, Modifier.semantics { heading() }, style = semiBold, color = Tw.zinc100)
    content()
}

@Composable
internal fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Edge))

@Composable
internal fun Label(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = Sb.type.small, color = Tw.zinc400)

/** A dark field with a small label above it. */
@Composable
internal fun Entry(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    enabled: Boolean = true,
    lines: Int = 1,
    maxLines: Int = lines,
    fill: Color = Tw.zinc950,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
) = Column(modifier, Arrangement.spacedBy(4.dp)) {
    if (showLabel) Label(label, Modifier.clearAndSetSemantics { })
    SbField(
        value, onChange, label, placeholder = placeholder, error = error, hint = hint, singleLine = lines == 1, minLines = lines, maxLines = maxLines,
        enabled = enabled, showLabel = false, fill = fill, keyboard = keyboard, actions = actions,
    )
}

/** A `<select>`. */
@Composable
internal fun <T> Choice(
    value: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        if (showLabel) Label(label, Modifier.clearAndSetSemantics { })
        Box {
            SbField(
                options.firstOrNull { it.first == value }?.second.orEmpty(), {}, label, readOnly = true, enabled = enabled, showLabel = false, fill = Tw.zinc950,
                trailing = { Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = Tw.zinc100) },
            )
            Box(Modifier.matchParentSize().tap(enabled = enabled, label = label, scale = 1f) { open = true })
            SbMenu(open, { open = false }, options.map { (option, text) -> MenuItem(text, selected = option == value) { onSelect(option) } })
        }
    }
}

/** The green button of the module. */
@Composable
internal fun GreenButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) = Row(
    modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }.tap(enabled = enabled, shape = Rounded, onTap = onClick).background(Sb.colors.accent)
        .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = Sb.colors.onAccent)
    Text(text, style = semiBold, color = Sb.colors.onAccent)
}

/** A button with only an edge. */
@Composable
internal fun EdgeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    ink: Color = Tw.zinc300,
    style: TextStyle = Sb.type.small,
    shape: RoundedCornerShape = Small,
    side: Dp = 12.dp,
) = Row(
    modifier.graphicsLayer { alpha = if (enabled) 1f else 0.5f }.tap(enabled = enabled, shape = shape, onTap = onClick).border(1.dp, Edge, shape)
        .heightIn(min = 44.dp).padding(horizontal = side, vertical = 8.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(if (style.fontSize.value < 14) 14.dp else 16.dp), tint = ink)
    Text(text, style = style, color = ink)
}

@Composable
internal fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true, tint: Color = Tw.zinc400) = Box(
    Modifier.size(44.dp).graphicsLayer { alpha = if (enabled) 1f else 0.3f }.tap(enabled = enabled, shape = Small, onTap = onClick)
        .semantics { contentDescription = label },
    Alignment.Center,
) { Icon(icon, null, Modifier.size(16.dp), tint = tint) }

/** The browser's checkbox with the green of the app. [onChange] is left out when the row around it is the control. */
@Composable
internal fun Tick(checked: Boolean, size: Dp, modifier: Modifier = Modifier) = Box(
    modifier.size(size)
        .background(if (checked) Sb.colors.accent else if (Sb.colors.isLight) Color.White else Color(0xFF3B3B3B), RoundedCornerShape(3.dp))
        .then(if (checked) Modifier else Modifier.border(1.dp, if (Sb.colors.isLight) Color(0xFF767676) else Color(0xFF858585), RoundedCornerShape(3.dp))),
    Alignment.Center,
) { if (checked) Icon(Lucide.Check, null, Modifier.size(size * 0.85f), tint = Sb.colors.onAccent) }

@Composable
internal fun TickRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit, size: Dp, style: TextStyle, gap: Dp) = Row(
    Modifier.fillMaxWidth().toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 44.dp),
    Arrangement.spacedBy(gap), Alignment.CenterVertically,
) {
    Tick(checked, size)
    Text(text, style = style, color = Tw.zinc300)
}

/** `SliderField` of the web: stops at the values of [range] and saves when it is let go. */
@Composable
internal fun StepSlider(label: String, range: StepRange, value: Int, text: (Int) -> String, mirrored: Boolean = false, onDone: (Int) -> Unit) {
    val haptics = rememberHaptics()
    var amount by remember(value) { mutableIntStateOf(value) }
    val done by rememberUpdatedState(onDone)
    val isMirrored by rememberUpdatedState(mirrored)
    val accent = Sb.colors.accent
    // The range track of a browser in each colour scheme.
    val track = if (Sb.colors.isLight) Color(0xFFEFEFEF) else Color(0xFF3B3B3B)
    val rim = if (Sb.colors.isLight) Color(0xFFB2B2B2) else Color(0xFF858585)
    fun place(x: Float, width: Int, thumb: Float) {
        val at = ((x - thumb) / (width - 2 * thumb)).coerceIn(0f, 1f).let { if (isMirrored) 1 - it else it }
        val next = range.snap(range.min + at * (range.max - range.min))
        if (next != amount) haptics.tick()
        amount = next
    }
    Column {
        Row {
            Label(label, Modifier.weight(1f))
            Text(text(amount), style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Tw.zinc300)
        }
        Canvas(
            Modifier.fillMaxWidth().height(44.dp)
                .pointerInput(range) {
                    detectTapGestures {
                        place(it.x, size.width, 8.dp.toPx())
                        done(amount)
                    }
                }
                .pointerInput(range) {
                    detectHorizontalDragGestures(onDragEnd = { done(amount) }, onDragCancel = { done(amount) }) { pointer, _ ->
                        place(pointer.position.x, size.width, 8.dp.toPx())
                        pointer.consume()
                    }
                }
                .clearAndSetSemantics {
                    contentDescription = label
                    stateDescription = text(amount)
                    progressBarRangeInfo = ProgressBarRangeInfo(amount.toFloat(), range.min.toFloat()..range.max.toFloat(), range.stops)
                    setProgress { target ->
                        amount = range.snap(target)
                        done(amount)
                        true
                    }
                },
        ) {
            val thumb = 8.dp.toPx()
            val bar = 8.dp.toPx()
            val part = (amount - range.min) / (range.max - range.min).toFloat()
            val at = thumb + (size.width - 2 * thumb) * if (mirrored) 1 - part else part
            val top = center.y - bar / 2
            drawRoundRect(track, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2))
            drawRoundRect(rim, Offset(0f, top), Size(size.width, bar), CornerRadius(bar / 2), Stroke(1.dp.toPx()))
            drawRoundRect(accent, Offset(if (mirrored) at else 0f, top), Size(if (mirrored) size.width - at else at, bar), CornerRadius(bar / 2))
            drawCircle(accent, thumb, Offset(at, center.y))
        }
    }
}

/** A word in a text that opens a page. */
@Composable
internal fun linked(before: String, link: String, after: String = "", onClick: () -> Unit) = buildAnnotatedString {
    append(before)
    withLink(LinkAnnotation.Clickable(link, TextLinkStyles(SpanStyle(Identity, textDecoration = TextDecoration.Underline))) { onClick() }) { append(link) }
    append(after)
}

/** How long a description is, in a warning colour once it gets too long for a CV. */
@Composable
internal fun Count(text: String) = Text(
    "${text.length} / $DESCRIPTION_ADVISED " + t("tekens aanbevolen"), style = Sb.type.small,
    color = if (text.length > DESCRIPTION_ADVISED) Tw.amber400 else Tw.zinc500,
)

/** The title in bold with where it was behind it. */
@Composable
internal fun itemLine(title: String, whereabouts: String) = buildAnnotatedString {
    withStyle(SpanStyle(Tw.zinc100, fontWeight = FontWeight.SemiBold)) { append(title) }
    withStyle(SpanStyle(Tw.zinc400)) { append(" — $whereabouts") }
}
