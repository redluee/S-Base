package nl.sbase.cashflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SearchX
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.math.sign
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.tap

val GROUP_SHAPE = RoundedCornerShape(20.dp)

/** Rows are one tone lighter inside a window than on the page. */
val LocalInWindow = staticCompositionLocalOf { false }

@Composable
fun rowFill() = if (LocalInWindow.current) Sb.colors.inset else Sb.colors.surface

@Composable
fun RowIcon(look: Look, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val tint by animateColorAsState(look.hue.color, tween(300, easing = Motion.InOut), label = "icon")
    Box(modifier.size(size + 2.dp), contentAlignment = Alignment.Center) { Icon(look.icon, null, Modifier.size(size), tint = tint) }
}

/** An icon on a tile of its own colour. [solid] is for the one thing to do next. */
@Composable
fun IconTile(look: Look, modifier: Modifier = Modifier, size: Dp = 40.dp, solid: Boolean = false) {
    val shape = RoundedCornerShape(if (size < 40.dp) 10.dp else if (size < 48.dp) 13.dp else 16.dp)
    Box(modifier.size(size).clip(shape).background(if (solid) look.hue.color else look.hue.tint), contentAlignment = Alignment.Center) {
        Icon(look.icon, null, Modifier.size(size * 0.5f), tint = if (solid) look.hue.ink else look.hue.color)
    }
}

@Composable
fun ClientAvatar(id: Long, name: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(modifier.size(size).clip(CircleShape).background(clientHue(id).tint), contentAlignment = Alignment.Center) {
        // A letter in a circle keeps its size, whatever the size of the text around it.
        val letter = with(LocalDensity.current) { (if (size > 48.dp) 18.dp else if (size < 40.dp) 12.dp else 14.dp).toSp() }
        Text(initials(name), style = Sb.type.number.copy(fontSize = letter, fontWeight = FontWeight.Bold), color = FinColors.strong, maxLines = 1)
    }
}

/** Figures in the font for numbers. */
@Composable
fun figures(size: Int, weight: Int = 700) = Sb.type.number.copy(fontSize = size.sp, fontWeight = FontWeight(weight))

/** The head of a group of rows: what they share, and their sum. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier, total: String? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CapsTitle(text, Modifier.weight(1f))
        if (total != null) Text(total, style = Sb.type.label.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
    }
}

@Composable
fun CapsTitle(text: String, modifier: Modifier = Modifier) = Text(
    text.uppercase(),
    modifier.semantics {
        heading()
        contentDescription = text
    },
    style = Sb.type.label.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em), color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
)

/** A heading with the rows that belong to it. */
@Composable
fun Titled(title: String, modifier: Modifier = Modifier, total: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupTitle(title, total = total)
        content()
    }

/** Rows that belong together: each on its own surface, a thin gap in between. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(GROUP_SHAPE), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)

/** The place of a row in its group, for rows that each are an item of a lazy list. */
fun Modifier.groupRow(index: Int, count: Int): Modifier {
    val top = if (index == 0) 20.dp else 0.dp
    val bottom = if (index == count - 1) 20.dp else 0.dp
    return padding(top = if (index == 0) 0.dp else 2.dp).clip(RoundedCornerShape(top, top, bottom, bottom))
}

/** A row lights up while it is held; it does not shrink, as its neighbours touch it. */
@Composable
fun Modifier.rowTap(enabled: Boolean = true, role: Role? = Role.Button, fill: Color = rowFill(), onLongPress: (() -> Unit)? = null, onTap: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val held by source.collectIsPressedAsState()
    val shown by animateColorAsState(if (held) Sb.colors.raised else fill, tween(150, easing = Motion.InOut), label = "row")
    return fillMaxWidth().background(shown).combinedClickable(source, null, enabled, role = role, onLongClick = onLongPress, onClick = onTap)
}

/** One thing in a list: name, one short line, an amount and one word. A press opens it. */
@Composable
fun ListRow(
    title: String,
    meta: String,
    modifier: Modifier = Modifier,
    metaDanger: Boolean = false,
    value: String? = null,
    note: String? = null,
    noteDanger: Boolean = false,
    lead: @Composable () -> Unit,
    onLongPress: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier.rowTap(onLongPress = onLongPress, onTap = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.5.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(meta, style = Sb.type.label, color = if (metaDanger) Sb.colors.danger else Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (value != null || note != null) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (value != null) Text(value, style = figures(16).copy(lineHeight = 1.5.em), maxLines = 1)
            if (note != null) Text(note, style = Sb.type.label, color = if (noteDanger) Sb.colors.danger else Sb.colors.muted, maxLines = 1)
        }
    }
}

/** A row that leads somewhere or does something. [below] puts the detail under the label instead of after it; [end] is at the end of the row. */
@Composable
fun LinkRow(
    label: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    end: String? = null,
    look: Look? = null,
    chevron: Boolean = true,
    danger: Boolean = false,
    below: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier.rowTap(onTap = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = if (below) 12.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (look != null) RowIcon(look)
        val style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 1.4.em)
        Column(Modifier.weight(1f)) {
            val muted = Sb.colors.muted
            Text(
                buildAnnotatedString {
                    append(label)
                    if (detail != null && !below) withStyle(SpanStyle(muted, fontWeight = FontWeight.Medium)) { append(" · $detail") }
                },
                style = style, color = if (danger) Sb.colors.danger else Sb.colors.text,
            )
            if (detail != null && below) Text(detail, style = Sb.type.label, color = muted)
        }
        if (end != null) Text(end, style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
        if (chevron) Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = Sb.colors.muted)
    }
}

/** The quiet button that is only text, next to a heading or under a list. */
@Composable
fun TextAction(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, after: Boolean = false, onClick: () -> Unit) = Row(
    modifier.tap(shape = CircleShape, scale = 0.96f, onTap = onClick).heightIn(min = 44.dp).padding(horizontal = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val sign = @Composable { if (icon != null) Icon(icon, null, Modifier.size(16.dp), tint = Sb.colors.subtle) }
    if (!after) sign()
    Text(text, style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = Sb.colors.subtle, maxLines = 1)
    if (after) sign()
}

/** A page without anything on it yet, or a list in which nothing was found. */
@Composable
fun Nothing(title: String, text: String, look: Look, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) = Column(
    modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
) {
    Box(Modifier.padding(bottom = 8.dp).comesIn(Entrance.Popped).size(80.dp).background(look.hue.tint, CircleShape), contentAlignment = Alignment.Center) {
        Icon(look.icon, null, Modifier.size(32.dp), tint = look.hue.color)
    }
    Text(title, Modifier.semantics { heading() }, style = Sb.type.sheet.copy(fontSize = 20.sp, lineHeight = 1.25.em, textAlign = TextAlign.Center), color = FinColors.strong)
    Text(text, Modifier.widthIn(max = 384.dp), style = Sb.type.text.copy(textAlign = TextAlign.Center), color = Sb.colors.subtle)
    if (action != null) Box(Modifier.padding(top = 12.dp)) { action() }
}

@Composable
fun NoMatch(onlySearched: Boolean, modifier: Modifier = Modifier, onClear: () -> Unit) {
    Nothing(t("cashflow.noMatchTitle"), t(if (onlySearched) "cashflow.noMatchSearchText" else "cashflow.noMatchText"), Look(Lucide.SearchX, Hue.Grey), modifier) {
        SbButton(t(if (onlySearched) "cashflow.clearSearch" else "Wis filters"), onClear, compact = true)
    }
}

/** What goes with a field and is worth reading, such as a limit that is near. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, danger: Boolean = false, color: Color = if (danger) Sb.colors.danger else Sb.colors.muted) =
    Text(text, modifier, style = Sb.type.label.copy(lineHeight = 1.4.em), color = color)
