package nl.sbase.lists.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import nl.sbase.core.text.t
import nl.sbase.core.ui.DustBurst
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap

/** How long a finished row shows that it is done before it leaves. */
const val CELEBRATE_MS = 380L

/** How the circle in front of a row behaves. */
data class RowCheck(
    val checked: Boolean,
    /** The row leaves the list when it is ticked, so it shows that it is done first. */
    val leaves: Boolean,
    val onChange: (Boolean) -> Unit,
)

/**
 * A row of a list: tap to open, swipe right to finish, swipe left to delete, hold to drag (the modifier of the caller).
 * Rows of one section form one card, see [RowPlace].
 */
@Composable
fun ListRow(
    title: String,
    place: RowPlace,
    color: Color,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    check: RowCheck? = null,
    toRight: SwipeAction? = null,
    onDelete: (() -> Unit)? = null,
    detail: String? = null,
    lifted: Boolean = false,
    muted: Boolean = false,
    maxLines: Int = 2,
    /** Plays a wave over the row when it changes; the row knows its turn by its place in the section. */
    wave: Int = 0,
    turn: Int = 0,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    var leaving by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val done = check?.checked == true || leaving
    val finish = {
        if (check != null && !leaving) {
            val next = !check.checked
            if (next) haptics.confirm() else haptics.tick()
            if (next && check.leaves) leaving = true
            check.onChange(next)
        }
    }
    LaunchedEffect(leaving) {
        if (leaving) {
            delay(CELEBRATE_MS * 4)
            leaving = false
        }
    }
    val swipe = toRight ?: check?.let {
        SwipeAction(if (it.checked) Lucide.RotateCcw else Lucide.Check, color, t(if (it.checked) "lists.row.uncheck" else "lists.row.complete", "title" to title), false) { finish() }
    }
    val fill by animateColorAsState(if (lifted) Sb.colors.raised else Sb.colors.surface, label = "rowFill")
    val shape = if (lifted) RowPlace(true, true).shape() else place.shape()
    SwipeRow(
        modifier.clip(shape),
        toRight = swipe,
        toLeft = onDelete?.let { SwipeAction(Lucide.Trash2, Sb.colors.danger, t("lists.row.delete", "title" to title), run = it) },
        radius = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().background(fill).wave(wave, turn, color)) {
            if (!place.isFirst) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(Sb.colors.line.copy(alpha = 0.06f)))
            Row(
                Modifier.tap(shape = RectangleShape, role = null, onTap = onOpen).heightIn(min = 56.dp)
                    .padding(start = if (check == null) 16.dp else 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (check != null) CheckCircle(done, color, title, finish)
                leading?.invoke(this)
                Column(Modifier.weight(1f).padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title,
                        style = Sb.type.text,
                        color = if (muted || done) Sb.colors.muted else Sb.colors.text,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
                    )
                    if (!detail.isNullOrBlank()) {
                        Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (trailing != null) trailing() else Box(Modifier.size(10.dp))
            }
        }
    }
}

@Composable
private fun CheckCircle(checked: Boolean, color: Color, title: String, onClick: () -> Unit) {
    var bursts by remember { mutableIntStateOf(0) }
    val fill by animateFloatAsState(if (checked) 1f else 0f, spring(0.5f, 600f), label = "check")
    val edge = Sb.colors.subtle
    Box(
        Modifier.size(48.dp).tap(shape = CircleShape, role = Role.Checkbox) {
            if (!checked) bursts++
            onClick()
        }.semantics {
            toggleableState = ToggleableState(checked)
            contentDescription = t(if (checked) "lists.row.uncheck" else "lists.row.complete", "title" to title)
        },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).border(2.dp, if (checked) color else edge, CircleShape))
        Box(
            Modifier.size(24.dp).graphicsLayer { scaleX = fill; scaleY = fill; alpha = fill.coerceIn(0f, 1f) }.background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Lucide.Check, null, Modifier.size(15.dp), tint = Sb.colors.onAccent) }
        DustBurst(bursts, color, Modifier.size(24.dp))
    }
}

/** A flash of colour that runs down the rows of a section. */
@Composable
private fun Modifier.wave(trigger: Int, turn: Int, color: Color): Modifier {
    if (trigger == 0 || Sb.reducedMotion) return this
    val light = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        delay(turn * 45L)
        light.animateTo(0.34f, tween(120, easing = LinearEasing))
        light.animateTo(0f, tween(420))
    }
    return drawWithContent {
        drawContent()
        drawRect(color, alpha = light.value)
    }
}

/** A line that shows or hides what is under it. */
@Composable
fun FoldHeader(text: String, count: Int, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val turn by animateFloatAsState(if (open) 0f else -90f, label = "fold")
    val state = t(if (open) "lists.app.collapse" else "lists.app.expand")
    Row(
        modifier.fillMaxWidth().tap(label = state, onTap = onToggle).heightIn(min = 48.dp).padding(horizontal = 4.dp).semantics { stateDescription = state },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.ChevronDown, null, Modifier.size(18.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        Text(text, style = Sb.type.label, color = Sb.colors.muted)
        Text(count.toString(), style = Sb.type.label, color = Sb.colors.subtle)
    }
}

/** What a list says when there is nothing in it. */
@Composable
fun EmptyCard(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RowPlace(true, true).shape()).background(Sb.colors.surface).padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Sb.type.text, color = Sb.colors.muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
