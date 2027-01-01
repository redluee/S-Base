package nl.sbase.todo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.*
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SwipeAction
import nl.sbase.core.ui.SwipeRow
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

/** The moving parts of one row. */
private class RowMotion(returning: Boolean, fresh: Boolean) {
    val fill = Animatable(if (returning) 1f else 0f)
    val wave = Animatable(0f)
    val tint = Animatable(if (returning || fresh) 1f else 0f)
    val squash = Animatable(if (returning) 0f else 1f)
    val gap = Animatable(if (returning) 0f else 1f)
    var busy by mutableStateOf(returning)
}

/**
 * A task in the list. Completing plays fill, wave, squash and dust before the task leaves; that it is completed is
 * saved even when the row disappears halfway.
 */
@Composable
internal fun TaskRow(
    line: TaskLine,
    hidden: Boolean,
    completing: Boolean,
    onOpen: () -> Unit,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
    onBurst: (androidx.compose.ui.geometry.Rect, Color) -> Unit,
    onPlace: (androidx.compose.ui.geometry.Rect) -> Unit,
    modifier: Modifier = Modifier,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
) {
    val task = line.task
    val calm = Sb.reducedMotion
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val motion = remember { RowMotion(Entrances.takeReturned(task.id) && !calm, Entrances.takeNew(task.id) && !calm) }
    val bounds = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }

    LaunchedEffect(motion) {
        if (motion.busy) {
            coroutineScope {
                launch { motion.gap.animateTo(1f, spring(0.85f, 500f)) }
                launch { motion.squash.animateTo(1f, spring(0.7f, 420f)) }
            }
            launch { motion.tint.animateTo(0f, tween(300)) }
            motion.fill.animateTo(0f, tween(300))
            motion.busy = false
        } else if (motion.tint.value > 0f) {
            motion.tint.animateTo(0f, tween(650))
        }
    }

    fun complete() {
        if (motion.busy) return
        motion.busy = true
        haptics.confirm()
        scope.launch {
            try {
                if (calm) {
                    motion.fill.snapTo(1f)
                    motion.squash.animateTo(0f, tween(140))
                } else {
                    motion.fill.animateTo(1f, tween(150))
                    motion.wave.animateTo(1f, tween(280))
                    motion.squash.animateTo(0f, tween(170))
                    onBurst(bounds[0], line.color)
                    motion.gap.animateTo(0f, spring(1f, Spring.StiffnessMedium))
                }
            } finally {
                onComplete()
            }
        }
    }
    LaunchedEffect(completing) { if (completing) complete() }

    Box(
        modifier
            .onGloballyPositioned {
                bounds[0] = it.boundsInRoot()
                onPlace(bounds[0])
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height * motion.gap.value).roundToInt()) { placeable.place(0, 0) }
            }
            .then(if (motion.busy) Modifier.clipToBounds() else Modifier)
            .graphicsLayer {
                if (calm) alpha = motion.squash.value else scaleY = motion.squash.value
                if (hidden) alpha = 0f
            },
    ) {
        SwipeRow(
            toRight = SwipeAction(Lucide.Check, line.color, t("todo.row.completeShort"), leaves = false, ::complete),
            toLeft = SwipeAction(Lucide.Trash2, Sb.colors.danger, t("todo.row.deleteShort")) {
                if (!motion.busy) {
                    motion.busy = true
                    onDelete()
                }
            },
            radius = 0.dp,
        ) {
            val surface = Sb.colors.surface
            Box(
                Modifier.background(surface).drawWithContent {
                    drawContent()
                    if (motion.tint.value > 0f) drawRect(line.color, alpha = 0.32f * motion.tint.value)
                    val sweep = motion.wave.value
                    if (sweep > 0f) drawRect(line.color, size = Size(size.width * sweep, size.height), alpha = 0.38f)
                },
            ) { TaskLineContent(line, { motion.fill.value }, motion.busy, ::complete, onOpen, onUp, onDown) }
        }
    }
}

@Composable
private fun TaskLineContent(
    line: TaskLine,
    fill: () -> Float,
    busy: Boolean,
    onCheck: () -> Unit,
    onOpen: () -> Unit,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
) {
    val task = line.task
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !busy, role = Role.Checkbox, onClick = onCheck)
                .semantics { contentDescription = t("todo.row.complete", "title" to task.title) },
            contentAlignment = Alignment.Center,
        ) { TaskCheck(line.color, fill) }
        Row(
            Modifier.weight(1f).clickable(enabled = !busy, onClickLabel = t("todo.row.open"), role = Role.Button, onClick = onOpen)
                .semantics {
                    customActions = listOfNotNull(
                        onUp?.let { CustomAccessibilityAction(t("todo.row.up")) { it(); true } },
                        onDown?.let { CustomAccessibilityAction(t("todo.row.down")) { it(); true } },
                    )
                }
                .heightIn(min = 58.dp).padding(start = 4.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).graphicsLayer { alpha = line.opacity }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(task.title, style = Sb.type.text, color = if (busy) Sb.colors.muted else Sb.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TaskMeta(line)
            }
            if (task.flagged) Icon(Lucide.Flag, t("todo.row.flagged"), Modifier.size(16.dp), tint = Sb.colors.accent)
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
    Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (line.due != null) Text(line.due.label, style = Sb.type.small.copy(fontWeight = Sb.type.label.fontWeight), color = line.due.tone.color, maxLines = 1)
        if (line.category != null && (line.showCategory || line.project != null)) Row(
            Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(todoIcon(line.category.icon), null, Modifier.size(12.dp), tint = line.color)
            Text(
                listOfNotNull(line.category.displayName.takeIf { line.showCategory }, line.project).joinToString(" › "),
                style = Sb.type.small, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (task.subtasks.isNotEmpty()) Row(
            Modifier.semantics(mergeDescendants = true) { contentDescription = t("todo.row.subtasks", "done" to line.done, "total" to task.subtasks.size) },
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.ListChecks, null, Modifier.size(14.dp), tint = muted)
            Text("${line.done}/${task.subtasks.size}", style = Sb.type.small, color = muted, maxLines = 1)
        }
        if (hasNotes) Icon(Lucide.StickyNote, t("todo.row.notes"), Modifier.size(13.dp), tint = muted)
        if (task.link != null) Icon(Lucide.Link2, t("todo.source.${task.link.module}"), Modifier.size(14.dp), tint = muted)
    }
}
