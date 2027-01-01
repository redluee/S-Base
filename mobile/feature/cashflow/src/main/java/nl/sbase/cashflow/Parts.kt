package nl.sbase.cashflow

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SearchX
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.RollingNumber
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.tap

val GROUP_SHAPE = RoundedCornerShape(20.dp)

@Composable
fun RowIcon(look: Look, modifier: Modifier = Modifier, size: Dp = 22.dp) =
    Icon(look.icon, null, modifier.size(size), tint = look.hue.color)

@Composable
fun IconTile(look: Look, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(look.hue.tint), contentAlignment = Alignment.Center) {
        Icon(look.icon, null, Modifier.size(size * 0.5f), tint = look.hue.color)
    }
}

@Composable
fun ClientAvatar(id: Long, name: String, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val hue = clientHue(id)
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(hue.tint), contentAlignment = Alignment.Center) {
        Text(initials(name), style = Sb.type.label.copy(fontWeight = FontWeight.Bold), color = hue.color, maxLines = 1)
    }
}

/** An amount that rolls to its new value. */
@Composable
fun Amount(amount: Double, modifier: Modifier = Modifier, style: TextStyle = Sb.type.number, color: Color = Sb.colors.text) =
    RollingNumber(euro(amount), modifier, style, color)

/** The head of a group of rows: what they share, and their sum. */
@Composable
fun GroupTitle(text: String, modifier: Modifier = Modifier, total: String? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text.uppercase(), Modifier.weight(1f).semantics { heading() },
            style = Sb.type.tiny.copy(letterSpacing = 0.9.sp), color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (total != null) Text(total, style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
    }
}

/** Rows that belong together on one surface. */
@Composable
fun Group(modifier: Modifier = Modifier, fill: Color = Sb.colors.surface, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(GROUP_SHAPE).background(fill), content = content)

/** The place of a row in its group, for rows that each are an item of a lazy list. */
@Composable
fun Modifier.groupRow(index: Int, count: Int): Modifier {
    val top = if (index == 0) 20.dp else 0.dp
    val bottom = if (index == count - 1) 20.dp else 0.dp
    return clip(RoundedCornerShape(top, top, bottom, bottom)).background(Sb.colors.surface)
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
        modifier.fillMaxWidth().tap(shape = RectangleShape, onLongPress = onLongPress, onTap = onClick)
            .heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        lead()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) Text(
                meta, style = Sb.type.small, color = if (metaDanger) Sb.colors.danger else Sb.colors.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (value != null || note != null) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (value != null) Text(value, style = Sb.type.number, maxLines = 1)
            if (note != null) Text(note, style = Sb.type.small, color = if (noteDanger) Sb.colors.danger else Sb.colors.muted, maxLines = 1)
        }
    }
}

/** A row that leads somewhere or does something. */
@Composable
fun LinkRow(
    label: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    look: Look? = null,
    danger: Boolean = false,
    chevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().tap(shape = RectangleShape, onTap = onClick).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (look != null) RowIcon(look)
        Text(
            label, Modifier.weight(1f), style = Sb.type.text.copy(fontWeight = FontWeight.Medium),
            color = if (danger) Sb.colors.danger else Sb.colors.text,
        )
        if (detail != null) Text(detail, style = Sb.type.small, color = Sb.colors.muted)
        if (chevron) Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.muted)
    }
}

data class Stat(
    val look: Look,
    val label: String,
    val amount: Double? = null,
    /** For what is not an amount of money. */
    val value: String = "",
    val note: String? = null,
    val noteDanger: Boolean = false,
    val count: String? = null,
    val selected: Boolean? = null,
    val onClick: (() -> Unit)? = null,
) {
    val text get() = amount?.let(::euro) ?: value
}

/** Figures that belong together on one surface, two next to each other. */
@Composable
fun StatGrid(stats: List<Stat>, modifier: Modifier = Modifier, fill: Color = Sb.colors.surface) {
    val longest = stats.maxOf { it.text.length }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Sb.colors.cardRadius)).background(fill).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (pair in stats.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (stat in pair) StatCell(stat, Modifier.weight(1f), longest)
            if (pair.size == 1 && stats.size > 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
fun StatCell(stat: Stat, modifier: Modifier = Modifier, longest: Int = stat.text.length) {
    val shape = RoundedCornerShape(16.dp)
    val bar by animateFloatAsState(if (stat.selected == true) 1f else 0f, label = "chosen")
    Column(
        modifier
            .then(if (stat.onClick != null) Modifier.tap(shape = shape, onTap = stat.onClick) else Modifier)
            .then(if (stat.selected == true) Modifier.background(Color.White.copy(alpha = 0.07f), shape) else Modifier)
            .then(if (stat.selected != null) Modifier.semantics { stateDescription = t(if (stat.selected) "cashflow.app.on" else "cashflow.app.off") } else Modifier)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(stat.look.icon, null, Modifier.size(17.dp), tint = stat.look.hue.color)
            Text(stat.label, Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (stat.count != null) Text(stat.count, style = Sb.type.label, color = Sb.colors.muted)
        }
        // Figures are large already: two next to each other have no room to grow along with the letters.
        val scale = LocalDensity.current.fontScale
        // As large as the longest one next to it fits on one line of half a phone.
        val size = when {
            longest <= 10 -> 21.sp
            longest <= 12 -> 18.sp
            else -> 16.sp
        }
        RollingNumber(stat.text, style = Sb.type.number.copy(fontSize = size * (minOf(scale, 1.1f) / scale), fontWeight = FontWeight.Bold), color = STRONG)
        if (stat.note != null) Text(stat.note, style = Sb.type.small, color = if (stat.noteDanger) Sb.colors.danger else Sb.colors.muted)
        if (stat.selected != null) Box(
            Modifier.fillMaxWidth(bar.coerceAtLeast(0.001f)).heightIn(min = 3.dp).clip(CircleShape).background(stat.look.hue.color.copy(alpha = bar)),
        )
    }
}

/** One line above everything else for what has to be dealt with, leading to where that is done. */
@Composable
fun Attention(text: String, modifier: Modifier = Modifier, soon: Boolean = false, onClick: () -> Unit) {
    val ink = if (soon) Hue.Yellow.color else Sb.colors.danger
    Row(
        modifier.fillMaxWidth().tap(shape = RoundedCornerShape(16.dp), onTap = onClick)
            .background(if (soon) ink.copy(alpha = 0.1f) else Sb.colors.dangerSurface).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.CircleAlert, null, Modifier.size(20.dp), tint = ink)
        Text(text, Modifier.weight(1f), style = Sb.type.label, color = if (soon) Sb.colors.text else Color(0xFFF2D4CF))
        Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = Sb.colors.muted)
    }
}

/** A part that is folded with its value in view. It stays open by itself while [force] is true, such as for an error in it. */
@Composable
fun Disclosure(
    label: String,
    look: Look,
    value: String,
    modifier: Modifier = Modifier,
    attention: String? = null,
    force: Boolean = false,
    startsOpen: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(startsOpen) }
    val isOpen = open || force
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, label = "chevron")
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .tap(shape = RectangleShape) { open = !isOpen }
                .semantics { stateDescription = t(if (isOpen) "cashflow.app.opened" else "cashflow.app.folded") }
                .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            RowIcon(look)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(label, style = Sb.type.text.copy(fontWeight = FontWeight.Medium))
                val shown = attention ?: value
                if (!isOpen && shown.isNotEmpty()) Text(
                    shown, style = Sb.type.small, color = if (attention != null) Sb.colors.danger else Sb.colors.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).rotate(turn), tint = Sb.colors.muted)
        }
        AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).animateContentSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
            )
        }
    }
}

data class Fact(val label: String, val value: String?, val danger: Boolean = false, val icon: ImageVector? = null, val onClick: (() -> Unit)? = null)

/** Label and value, one per line. What is empty is left out. */
@Composable
fun Facts(facts: List<Fact>, modifier: Modifier = Modifier) {
    val shown = facts.filterNot { it.value.isNullOrBlank() }
    Column(modifier.fillMaxWidth()) {
        shown.forEachIndexed { index, fact ->
            if (index > 0) HairLine()
            Row(
                Modifier.fillMaxWidth().then(if (fact.onClick != null) Modifier.tap(onTap = fact.onClick) else Modifier)
                    .heightIn(min = 48.dp).padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (fact.icon != null) Icon(fact.icon, null, Modifier.size(18.dp), tint = Sb.colors.muted)
                Text(fact.label, Modifier.weight(0.8f), style = Sb.type.small, color = Sb.colors.muted)
                Text(
                    fact.value!!, Modifier.weight(1.4f), style = Sb.type.text.copy(fontWeight = FontWeight.Medium),
                    color = if (fact.danger) Sb.colors.danger else if (fact.onClick != null) Sb.colors.accent else Sb.colors.text,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }
}

@Composable
fun NoMatch(onlySearched: Boolean, onClear: () -> Unit) {
    EmptyState(
        t("cashflow.noMatchTitle"), icon = Lucide.SearchX,
        text = t(if (onlySearched) "cashflow.noMatchSearchText" else "cashflow.noMatchText"),
    ) { SbButton(t(if (onlySearched) "cashflow.clearSearch" else "Wis filters"), onClear) }
}

/** What goes with a field and is worth reading, such as a limit that is near. */
@Composable
fun Hint(text: String, modifier: Modifier = Modifier, danger: Boolean = false) =
    Text(text, modifier, style = Sb.type.small, color = if (danger) Sb.colors.danger else Sb.colors.muted)

val PAGE_PADDING = PaddingValues(horizontal = 16.dp)