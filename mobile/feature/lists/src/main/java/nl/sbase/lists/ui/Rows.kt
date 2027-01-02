package nl.sbase.lists.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.lists.fold

/** How the circle in front of a row behaves. */
internal data class RowCheck(
    val checked: Boolean,
    /** The row leaves the list, so it plays its farewell first. */
    val leaves: Boolean,
    val onChange: (Boolean) -> Unit,
)

/** `text-[15px] leading-snug` */
internal val RowTitle: TextStyle @Composable get() = Sb.type.text.copy(fontSize = 15.sp, lineHeight = 1.375.em)

private val Late = Entrance(280, Motion.EaseOut, y = 6.dp)

/**
 * A row of a list: tap to open, swipe right to finish, swipe left to delete, hold to drag (the modifier of the caller).
 * Rows lie on the card that is drawn behind them, see [cards]. `shared/item-row.tsx`
 */
@Composable
internal fun ListRow(
    id: String,
    title: String,
    color: Color,
    part: CardPart,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    check: RowCheck? = null,
    /** What swiping to the right does when there is no check. */
    onComplete: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    line: Dp? = 0.dp,
    lifted: Boolean = false,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val here = LocalHere.current
    val ui = here.ui
    val calm = Sb.reducedMotion
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val motion = remember { RowMotion() }
    val late = remember { ui.isSettled }
    DisposableEffect(id) { onDispose { ui.places.remove(id) } }

    fun leave(before: suspend () -> Unit, then: () -> Unit) {
        motion.busy = true
        scope.launch {
            try {
                before()
            } finally {
                then()
            }
            delay(1_500)
            motion.reset()
        }
    }
    fun finish(lead: Int = 0) {
        if (motion.busy) return
        haptics.confirm()
        if (check != null && !check.leaves) return check.onChange(!check.checked)
        leave({ motion.complete(calm, lead) { ui.places[id]?.let { ui.bursts.add(it, color) } } }) { if (check != null) check.onChange(!check.checked) else onComplete?.invoke() }
    }

    val divider = Sb.colors.text.copy(alpha = 0.06f)
    Box(
        (if (late) Modifier.enter(Late) else Modifier).then(modifier).onGloballyPositioned { ui.places[id] = it.boundsInWindow(clipBounds = false) }
            .then(if (lifted) Modifier else Modifier.clip(part.shape)).then(remember(motion, color) { motion.frame { color } })
            .then(if (lifted) Modifier.lifted() else Modifier)
            .drawWithContent {
                drawContent()
                if (line != null && !lifted) drawRect(divider, Offset(line.toPx(), 0f), Size(size.width - 2 * line.toPx(), 1.dp.toPx()))
            },
    ) {
        SwipeRow(
            toRight = if (check == null && onComplete == null) null else SwipeAction(
                BoldCheck, color, t(if (check?.checked == true) "lists.row.uncheck" else "lists.row.complete", "title" to title), leaves = false,
            ) { finish(Motion.FILL) },
            toLeft = onDelete?.let { SwipeAction(Lucide.Trash2, Sb.colors.danger, t("lists.row.delete", "title" to title)) { if (!motion.busy) leave(motion::collapse, it) } },
            radius = 0.dp,
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (check != null) {
                    val press = remember { MutableInteractionSource() }
                    val checked = check.checked || motion.checked
                    Box(
                        Modifier.size(44.dp).clickable(press, null, enabled = !motion.busy, role = Role.Checkbox) { finish() }.semantics {
                            toggleableState = ToggleableState(checked)
                            contentDescription = t(if (check.checked) "lists.row.uncheck" else "lists.row.complete", "title" to title)
                        },
                        contentAlignment = Alignment.Center,
                    ) { TaskCheck(color, checked, Modifier.pressable(press, 0.9f)) }
                }
                leading?.invoke(this)
                val ink by animateColorAsState(if (motion.checked) Sb.colors.muted else Sb.colors.text, tween(200, easing = Motion.InOut), label = "title")
                CompositionLocalProvider(LocalContentColor provides ink) {
                    Row(
                        Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, enabled = !motion.busy, role = Role.Button, onClick = onOpen)
                            .heightIn(min = 56.dp).padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, content = content,
                    )
                }
                trailing?.invoke(this)
            }
        }
    }
}

/** The title of a row and what is under it. */
@Composable
internal fun RowScope.RowText(
    title: String, detail: String? = null, muted: Boolean = false, struck: Color? = null, maxLines: Int = 1,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        Text(
            title, Modifier.drawStruck(layout, struck), style = RowTitle, color = if (muted) Sb.colors.muted else LocalContentColor.current, maxLines = maxLines,
            overflow = TextOverflow.Ellipsis, onTextLayout = { layout = it },
        )
        if (!detail.isNullOrBlank()) Text(detail, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The line through a text has a colour of its own, which a text decoration cannot have. */
private fun Modifier.drawStruck(layout: TextLayoutResult?, color: Color?) = if (layout == null || color == null) this else drawWithContent {
    drawContent()
    for (row in 0 until layout.lineCount) {
        val y = layout.getLineBaseline(row) - (layout.getLineBottom(row) - layout.getLineTop(row)) * 0.2f
        drawRect(color, Offset(layout.getLineLeft(row), y), Size(layout.getLineRight(row) - layout.getLineLeft(row), 1.dp.toPx()))
    }
}

/** A row that is being dragged. */
@Composable
internal fun Modifier.lifted(): Modifier {
    val shape = RoundedCornerShape(14.dp)
    return clip(shape).background(Sb.colors.raised).ring(shape, 0.1f)
}

/** A line that shows or hides what is under it. */
@Composable
internal fun FoldHeader(text: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, count: Int? = null, small: Boolean = false) {
    val turn by animateFloatAsState(if (open) 0f else -90f, if (Sb.reducedMotion) snap() else tween(200, easing = Motion.InOut), label = "fold")
    val state = t(if (open) "lists.app.collapse" else "lists.app.expand")
    Row(
        modifier.tap(label = state, scale = 1f, onTap = onToggle).heightIn(min = 44.dp).semantics { stateDescription = state },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Lucide.ChevronDown, null, Modifier.size(16.dp).graphicsLayer { rotationZ = turn }, tint = Sb.colors.muted)
        Text(if (small) text.uppercase(Dates.dutch) else text, style = if (small) CapsLabel else Sb.type.text, color = Sb.colors.muted)
        if (count != null) Text(count.toString(), style = Sb.type.text.copy(fontFeatureSettings = "tnum"), color = if (Sb.colors.isLight) Sb.colors.muted else Sb.colors.muted.copy(alpha = 0.65f))
    }
}

/** `text-xs font-medium tracking-wide uppercase` */
internal val CapsLabel: TextStyle @Composable get() = Sb.type.small.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.025.em)
