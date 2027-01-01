package nl.sbase.app.widget

import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import nl.sbase.core.app.Core
import nl.sbase.todo.DueBadge
import nl.sbase.todo.TodoChanges
import nl.sbase.todo.TodoDocs
import nl.sbase.todo.TodoSnapshot
import nl.sbase.todo.daysToDue
import nl.sbase.todo.dueBadge
import nl.sbase.todo.taskColor

data class TodoRow(val id: Long, val title: String, val color: Color, val flagged: Boolean, val due: DueBadge?)

/** [urgent] counts the tasks that are late or for today, [more] those that did not fit in [rows]. */
data class TodoBoard(val rows: List<TodoRow>, val urgent: Int, val more: Int)

private const val MAX_ROWS = 40

/** Late and today first, by date; then the rest, in the order of the list in the app. */
internal fun todoBoard(data: TodoSnapshot, today: LocalDate): TodoBoard {
    val (urgent, rest) = data.tasks.filter { it.completedAt == null }.partition { task ->
        task.dueDate?.let { daysToDue(it, today) }?.let { it <= 0 } == true
    }
    val ordered = urgent.sortedBy { daysToDue(it.dueDate!!, today) } + rest
    val rows = ordered.take(MAX_ROWS).map {
        TodoRow(it.id, it.title, taskColor(it, data.categories), it.flagged, dueBadge(it.dueDate, today))
    }
    return TodoBoard(rows, urgent.size, ordered.size - rows.size)
}

/** Completes a task from outside the app. False when that is not allowed or the task is no longer open. */
internal suspend fun completeTask(core: Core, locked: Boolean, taskId: Long): Boolean {
    if (isClosed(core.session.account, locked, "todo")) return false
    core.store.open(core.session.owner)
    val id = core.store.currentId(taskId)
    val data = core.store.peek(TodoDocs.snapshot) ?: return false
    val task = data.tasks.firstOrNull { it.id == id } ?: return false
    core.store.submit(TodoChanges.complete(task, data.categories.firstOrNull { it.id == task.categoryId }))
    return true
}
