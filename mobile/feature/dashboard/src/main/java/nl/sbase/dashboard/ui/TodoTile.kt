package nl.sbase.dashboard.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.TodoGlance
import nl.sbase.dashboard.TodoLine
import nl.sbase.dashboard.plural
import nl.sbase.todo.TaskCheck
import nl.sbase.todo.daysToDue
import nl.sbase.todo.rememberTodoActions
import nl.sbase.todo.todoColor

@Immutable
internal data class TodoTileState(val glance: TodoGlance, val lines: List<TodoLine>)

@Composable
internal fun TodoTile(module: AppModule, look: TileLook, state: TodoTileState, actions: TileActions) {
    val small = look.size == TileSize.Small
    val (glance, lines) = state
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Header(module, if (small || lines.isEmpty()) null else t("dashboard.todo.open", "count" to glance.open)) {
            if (!look.editing) TileButton(Lucide.Plus, t("todo.add"), Sb.colors.onAccent, Sb.colors.accent, actions::addTask)
        }
        when {
            small || lines.isEmpty() -> {
                Spacer(Modifier.weight(1f))
                Text(
                    if (lines.isEmpty()) t("dashboard.todo.empty") else plural("dashboard.todo.count", glance.open),
                    style = if (look.size == TileSize.Large) Sb.type.heading else Sb.type.title,
                )
                Text(
                    if (lines.isEmpty()) t("dashboard.todo.emptyHint") else lines[0].task.title,
                    Modifier.padding(top = 2.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = if (small && lines.isNotEmpty()) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            else -> {
                Spacer(Modifier.height(4.dp))
                val shown = lines.take(if (look.size == TileSize.Wide) 2 else if (look.rows > 2) 8 else 5)
                Column(Modifier.weight(1f).clipToBounds()) {
                    for (line in shown) key(line.task.id) { TaskLine(line, look.editing, actions) }
                }
            }
        }
    }
}

private val Amber = Color(0xFFFBBF24)

/** A task that can be completed in place; it stays a moment with its check before the others move up. */
@Composable
private fun TaskLine(line: TodoLine, editing: Boolean, actions: TileActions) {
    val task = line.task
    val todo = rememberTodoActions()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    var done by remember { mutableStateOf(false) }
    val room = remember { Animatable(1f) }

    fun complete() {
        if (done) return
        done = true
        haptics.confirm()
        scope.launch {
            try {
                delay(if (calm) 250 else 380)
                room.animateTo(0f, if (calm) tween(0) else spring(1f, Spring.StiffnessMedium))
            } finally {
                todo.complete(task, line.category)
            }
        }
    }

    Row(
        Modifier.fillMaxWidth()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height * room.value).roundToInt()) { placeable.placeWithLayer(0, 0) { alpha = room.value } }
            }
            .height(rowHeight()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(12.dp)
        val label = t("dashboard.todo.complete", "title" to task.title)
        Box(
            Modifier.size(40.dp, rowHeight()).clip(shape).clickable(enabled = !editing && !done, role = Role.Checkbox, onClick = ::complete)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.CenterStart,
        ) { TaskCheck(todoColor(line.color), done, Modifier.padding(start = 5.dp), 22.dp) }
        Row(
            Modifier.weight(1f).fillMaxHeight().clip(shape).clickable(enabled = !editing && !done) { actions.openTask(task.id) }.padding(end = 2.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            Text(
                task.title, Modifier.weight(1f), style = Sb.type.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (done) Sb.colors.muted else Sb.colors.text, textDecoration = if (done) TextDecoration.LineThrough else null,
            )
            if (task.flagged) Icon(Lucide.Flag, t("dashboard.todo.flagged"), Modifier.size(14.dp), tint = Amber)
            task.dueDate?.let { DueLabel(it) }
        }
    }
}

@Composable
private fun rowHeight(): Dp = (48 * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)).dp

@Composable
private fun DueLabel(dueDate: String) {
    val days = daysToDue(dueDate) ?: return
    val text = if (days == 0) t("dashboard.todo.today") else if (days == 1) t("dashboard.todo.tomorrow") else Dates.day(dueDate)?.let(DAY_AND_MONTH::format).orEmpty()
    Text(text, style = Sb.type.small, color = if (days < 0) Sb.colors.danger else if (days == 0) Sb.colors.text else Sb.colors.muted, maxLines = 1)
}

private val DAY_AND_MONTH = DateTimeFormatter.ofPattern("d MMM", Dates.dutch)
