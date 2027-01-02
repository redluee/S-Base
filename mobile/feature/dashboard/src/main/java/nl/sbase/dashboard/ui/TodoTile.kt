package nl.sbase.dashboard.ui

import nl.sbase.core.ui.Accents
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import nl.sbase.core.app.AppModule
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOriginAnchor
import nl.sbase.dashboard.TileSize
import nl.sbase.dashboard.TodoGlance
import nl.sbase.dashboard.TodoLine
import nl.sbase.dashboard.TouchedLine
import nl.sbase.dashboard.plural
import nl.sbase.dashboard.withTouched
import nl.sbase.todo.TodoChanges
import nl.sbase.todo.daysToDue
import nl.sbase.todo.rememberTodoActions
import nl.sbase.todo.todoColor

/** [round] goes up whenever the page is looked at afresh; until then a completed task stays where it was. */
@Immutable
internal data class TodoTileState(val glance: TodoGlance, val lines: List<TodoLine>, val round: Int = 0)

@Composable
internal fun TodoTile(module: AppModule, look: TileLook, state: TodoTileState, actions: TileActions) {
    val small = look.size == TileSize.Small
    val anchor = rememberOriginAnchor()
    var touched by remember(state.round) { mutableStateOf(emptyMap<Long, TouchedLine>()) }
    val lines = remember(state.lines, touched) { withTouched(state.lines, touched) }
    val open = state.glance.open
    Column(Modifier.fillMaxSize().padding(PAD)) {
        Header(module, look.size, if (small || lines.isEmpty()) null else t("dashboard.todo.open", "count" to open)) {
            // The dot stands at the padding of the tile, with a little more air before it than other buttons.
            Box(Modifier.padding(start = if (small) 0.dp else 10.dp)) { AddButton(anchor, !look.editing) { actions.addTask(anchor) } }
        }
        when {
            lines.isEmpty() -> {
                Spacer(Modifier.weight(1f))
                Text(t("dashboard.todo.empty"), style = valueStyle(if (small) 18.sp else if (look.roomy) 28.sp else 24.sp))
                Text(
                    t("dashboard.todo.emptyHint"), Modifier.padding(top = 6.dp), style = Sb.type.label.copy(letterSpacing = 0.em, fontWeight = FontWeight.Normal),
                    color = Sb.colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            small -> {
                Spacer(Modifier.weight(1f))
                Text(if (open == 0) t("dashboard.todo.empty") else plural("dashboard.todo.count", open), style = valueStyle(if (look.roomy) 24.sp else 18.sp), maxLines = 2)
                state.lines.firstOrNull()?.let {
                    Text(it.task.title, Modifier.padding(top = 4.dp), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            else -> {
                val count = if (look.size == TileSize.Wide) (if (look.roomy) 2 else 1) else if (look.rows > 2) 8 else if (look.roomy) 5 else 4
                Column(Modifier.weight(1f).padding(top = 8.dp), Arrangement.SpaceEvenly) {
                    for (line in lines.take(count)) key(line.task.id) {
                        val done = touched[line.task.id]?.done == true
                        TaskLine(line, done, look.editing, actions) {
                            val at = touched[line.task.id]?.index ?: state.lines.indexOf(line)
                            touched = touched + (line.task.id to TouchedLine(line, at, !done))
                        }
                    }
                }
            }
        }
    }
}

/** A task that can be completed in place, and opened again as long as it is in sight. */
@Composable
private fun TaskLine(line: TodoLine, done: Boolean, editing: Boolean, actions: TileActions, onToggle: () -> Unit) {
    val task = line.task
    val todo = rememberTodoActions()
    val haptics = rememberHaptics()
    val label = t(if (done) "dashboard.todo.reopen" else "dashboard.todo.complete", "title" to task.title)
    val height = (44 * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)).dp
    Row(Modifier.fillMaxWidth().height(height), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(24.dp)) {
            Box(
                Modifier.align(Alignment.Center).requiredSize(44.dp, height).clickable(null, null, !editing, role = Role.Checkbox) {
                    onToggle()
                    if (done) todo.submit(TodoChanges.uncomplete(task))
                    else {
                        haptics.confirm()
                        todo.submit(TodoChanges.complete(task, line.category))
                    }
                }.semantics {
                    contentDescription = label
                    toggleableState = ToggleableState(done)
                },
                Alignment.Center,
            ) { Check(done, todoColor(line.color)) }
        }
        Row(
            Modifier.padding(start = 14.dp).weight(1f).fillMaxHeight().clickable(null, null, !editing && !done) { actions.openTask(task.id) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink by animateColorAsState(if (done) Sb.colors.muted else Sb.colors.text, tween(300, easing = Motion.InOut), label = "task")
            Text(
                task.title, Modifier.weight(1f), style = Sb.type.text.copy(fontSize = 15.sp, lineHeight = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = ink, textDecoration = if (done) TextDecoration.LineThrough else null,
            )
            if (done) return@Row
            if (task.flagged) Flag()
            task.dueDate?.let { DueLabel(it) }
        }
    }
}

@Composable
private fun Check(done: Boolean, color: Color) {
    val at by animateFloatAsState(if (done) 1f else 0f, tween(200, easing = Motion.InOut), label = "check")
    val ink = Accents.inkOn(color)
    Canvas(Modifier.size(22.dp)) {
        val edge = 2.dp.toPx()
        val radius = size.width / 2
        scale(1 + 0.05f * at) {
            drawCircle(color, radius * at, alpha = at)
            drawCircle(color, radius - edge / 2, style = Stroke(edge))
        }
        if (at > 0) {
            val unit = 12.dp.toPx() / 24
            val corner = center - Offset(12 * unit, 12 * unit)
            val mark = Path().apply {
                moveTo(corner.x + 20 * unit, corner.y + 6 * unit)
                lineTo(corner.x + 9 * unit, corner.y + 17 * unit)
                lineTo(corner.x + 4 * unit, corner.y + 12 * unit)
            }
            drawPath(mark, ink, at, Stroke(3.5f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** The filled flag of a task that matters. */
@Composable
private fun Flag() {
    val name = t("dashboard.todo.flagged")
    Canvas(Modifier.padding(start = 8.dp).size(14.dp).semantics { contentDescription = name }) {
        val unit = size.width / 24
        val cloth = Path().apply {
            moveTo(4 * unit, 15 * unit)
            cubicTo(5 * unit, 14 * unit, 6 * unit, 13.5f * unit, 8 * unit, 13.5f * unit)
            cubicTo(12 * unit, 13.5f * unit, 13 * unit, 16 * unit, 16 * unit, 16 * unit)
            cubicTo(18 * unit, 16 * unit, 19.5f * unit, 15.5f * unit, 20 * unit, 15 * unit)
            lineTo(20 * unit, 3.5f * unit)
            cubicTo(19 * unit, 4.2f * unit, 18 * unit, 4.6f * unit, 16 * unit, 4.6f * unit)
            cubicTo(13 * unit, 4.6f * unit, 12 * unit, 2 * unit, 8 * unit, 2 * unit)
            cubicTo(6 * unit, 2 * unit, 5 * unit, 2.6f * unit, 4 * unit, 3.4f * unit)
            close()
        }
        drawPath(cloth, Tw.amber400)
        drawPath(cloth, Tw.amber400, style = Stroke(2 * unit, join = StrokeJoin.Round))
        drawLine(Tw.amber400, Offset(4 * unit, 3.4f * unit), Offset(4 * unit, 22 * unit), 2 * unit, StrokeCap.Round)
    }
}

@Composable
private fun DueLabel(dueDate: String) {
    val days = daysToDue(dueDate) ?: return
    val text = if (days == 0) t("dashboard.todo.today") else if (days == 1) t("dashboard.todo.tomorrow") else Dates.day(dueDate)?.let(DAY_AND_MONTH::format).orEmpty()
    Text(
        text, Modifier.padding(start = 8.dp), style = if (days < 0) Sb.type.small.copy(fontWeight = FontWeight.Medium) else Sb.type.small,
        color = if (days < 0) Sb.colors.danger else Sb.colors.muted, maxLines = 1,
    )
}

internal val DAY_AND_MONTH = DateTimeFormatter.ofPattern("d MMM", Dates.dutch)
