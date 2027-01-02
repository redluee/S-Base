package nl.sbase.todo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Link2
import nl.sbase.core.ui.icons.ListChecks
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.StickyNote
import com.composables.icons.lucide.Trash2
import java.time.LocalDate
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
import nl.sbase.core.ui.pressable
import nl.sbase.core.ui.rememberHaptics

/** Everything a row shows, worked out once per version of the data. */
@Immutable
internal data class TaskLine(
    val task: TodoTask,
    val color: Color,
    val category: TodoCategory?,
    val showCategory: Boolean,
    val project: String?,
    val due: DueBadge?,
    val opacity: Float,
    val done: Int,
)

internal fun taskLines(data: TodoSnapshot, filter: TodoFilter, today: LocalDate): List<TaskLine> {
    val categories = data.categories.associateBy { it.id }
    val projects = data.projects.associateBy { it.id }
    val inside = filter as? TodoFilter.In
    return data.tasks.filter(filter::matches).map { task ->
        val category = categories[task.categoryId]
        val filtered = category != null && inside?.categoryId == category.id
        TaskLine(
            task, todoColor(category?.color), category, category != null && !filtered,
            projects[task.projectId]?.takeIf { !(filtered && inside?.projectId == it.id) }?.name,
            dueBadge(task.dueDate, today), agingOpacity(task, today), task.subtasks.count { it.done },
        )
    }
}

/**
 * A task in the list. Completing plays fill, wave, squash and dust before the task leaves; that it is completed is
 * saved even when the row disappears halfway.
 */
@Composable
internal fun TaskRow(
    line: TaskLine,
    isNew: Boolean,
    completing: Boolean,
    onOpen: () -> Unit,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
    onBurst: (Rect, Color) -> Unit,
    onPlace: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
) {
    val task = line.task
    val calm = Sb.reducedMotion
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val origin = remember { Flights.take(task.id).takeIf { isNew && !calm } }
    val motion = remember {
        val returned = Entrances.takeReturned(task.id)
        Entrances.takeNew(task.id)
        RowMotion(if (calm) Arrival.None else if (returned) Arrival.Returns else if (origin != null) Arrival.Flies else if (isNew) Arrival.Grows else Arrival.None)
    }
    val place = remember { arrayOf(Rect.Zero) }
    LaunchedEffect(motion) {
        if (origin != null) {
            withFrameNanos { }
            val at = place[0]
            if (at.width > 0f) Flights.flight = Flight(line, origin, Rect(at.topLeft, Size(at.width, motion.full.toFloat())))
        }
        motion.arrive()
    }

    fun complete(lead: Int = 0) {
        if (motion.busy) return
        motion.busy = true
        haptics.confirm()
        scope.launch {
            try {
                motion.complete(calm, lead) { onBurst(place[0], line.color) }
            } finally {
                onComplete()
            }
        }
    }
    LaunchedEffect(completing) { if (completing) complete() }

    Box(
        modifier.onGloballyPositioned {
            place[0] = it.boundsInWindow(clipBounds = false)
            onPlace(place[0])
        }.then(remember(motion, line.color) { motion.frame { line.color } }),
    ) {
        SwipeRow(
            toRight = SwipeAction(BoldCheck, line.color, t("todo.row.completeShort"), leaves = false) { complete(Motion.FILL) },
            toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("todo.row.deleteShort")) {
                if (!motion.busy) scope.launch {
                    try {
                        motion.collapse()
                    } finally {
                        onDelete()
                    }
                }
            },
            radius = 0.dp,
        ) { TaskLineContent(line, motion.checked, motion.busy, { complete() }, onOpen, onUp, onDown) }
    }
}

@Composable
internal fun TaskLineContent(
    line: TaskLine,
    checked: Boolean,
    busy: Boolean,
    onCheck: () -> Unit,
    onOpen: () -> Unit,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
) {
    val task = line.task
    val press = remember { MutableInteractionSource() }
    val ink by animateColorAsState(if (checked) Sb.colors.muted else Sb.colors.text, tween(200, easing = Motion.InOut), label = "title")
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clickable(press, null, enabled = !busy, role = Role.Checkbox, onClick = onCheck)
                .semantics { contentDescription = t("todo.row.complete", "title" to task.title) },
            contentAlignment = Alignment.Center,
        ) { TaskCheck(line.color, checked, Modifier.pressable(press, 0.9f)) }
        Row(
            Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, enabled = !busy, onClickLabel = t("todo.row.open"), role = Role.Button, onClick = onOpen)
                .semantics {
                    customActions = listOfNotNull(
                        onUp?.let { CustomAccessibilityAction(t("todo.row.up")) { it(); true } },
                        onDown?.let { CustomAccessibilityAction(t("todo.row.down")) { it(); true } },
                    )
                }
                .heightIn(min = 56.dp).padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).graphicsLayer { alpha = line.opacity }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(task.title, style = Sb.type.text.copy(fontSize = 15.sp, lineHeight = 1.375.em), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TaskMeta(line)
            }
            if (task.flagged) Icon(FilledFlag, t("todo.row.flagged"), Modifier.size(16.dp), tint = Sb.colors.accent)
        }
    }
}

/** Date, category, subtasks and what else there is, in one quiet line. */
@Composable
private fun TaskMeta(line: TaskLine) {
    val task = line.task
    val hasNotes = task.notes.isNotBlank()
    if (line.due == null && !line.showCategory && line.project == null && task.subtasks.isEmpty() && !hasNotes && task.link == null) return
    val muted = Sb.colors.muted
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (line.due != null) Text(line.due.label, style = Sb.type.small.copy(fontWeight = FontWeight.Medium), color = line.due.tone.color, maxLines = 1)
        if (line.category != null && (line.showCategory || line.project != null)) Row(
            Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(todoIcon(line.category.icon), null, Modifier.size(12.dp), tint = line.color)
            if (line.showCategory) Text(line.category.displayName, Modifier.weight(1f, fill = false), style = Sb.type.small, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line.showCategory && line.project != null) Icon(Lucide.ChevronRight, null, Modifier.outset(start = 2.dp, end = 2.dp).size(12.dp), tint = muted.copy(alpha = 0.5f))
            if (line.project != null) Text(line.project, Modifier.weight(1f, fill = false), style = Sb.type.small, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (task.subtasks.isNotEmpty()) Row(
            Modifier.semantics(mergeDescendants = true) { contentDescription = t("todo.row.subtasks", "done" to line.done, "total" to task.subtasks.size) },
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.ListChecks, null, Modifier.size(14.dp), tint = muted)
            Text("${line.done}/${task.subtasks.size}", style = Sb.type.small.copy(fontFeatureSettings = "tnum"), color = muted, maxLines = 1)
        }
        if (hasNotes) Icon(Lucide.StickyNote, t("todo.row.notes"), Modifier.size(14.dp), tint = muted)
        if (task.link != null) Icon(Lucide.Link2, t("todo.source.${task.link.module}"), Modifier.size(14.dp), tint = muted)
    }
}
