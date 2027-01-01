package nl.sbase.todo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.store.bool
import nl.sbase.core.store.doc
import nl.sbase.core.store.int
import nl.sbase.core.store.long
import nl.sbase.core.store.string
import nl.sbase.core.ui.Dates

object TodoDocs {
    /** All open tasks with their categories. Invoices and sprints make tasks too, so those modules can change it. */
    val snapshot: Doc<TodoSnapshot> = doc("/todo", TodoChanges.MODULE, "cashflow", "minor") { value, change ->
        if (change.module == TodoChanges.MODULE) value?.let { reduceSnapshot(it, change) } else value
    }

    /** The newest completed tasks; older ones are loaded while scrolling. */
    fun history(scope: Selection = Selection()): Doc<TodoHistoryPage> =
        doc(historyPath(scope, limit = HISTORY_PAGE), TodoChanges.MODULE) { value, change ->
            // A category that the server does not know yet has no history there either.
            val page = value ?: if (listOfNotNull(scope.categoryId, scope.projectId).any(Ids::isTemporary)) TodoHistoryPage() else null
            page?.let { reduceHistory(it, change, scope) }
        }

    /** Completed tasks per day, for a year. */
    fun pulse(scope: Selection = Selection()): Doc<List<TodoPulsePoint>> =
        doc("/todo/history/pulse" + query(scopeFields(scope)), TodoChanges.MODULE) { value, change ->
            value?.let { reducePulse(it, change, scope) }
        }
}

internal const val HISTORY_PAGE = 50

internal fun historyPath(scope: Selection, search: String = "", cursor: String? = null, limit: Int = HISTORY_PAGE) =
    "/todo/history" + query(scopeFields(scope) + listOf("q" to search.trim().ifEmpty { null }, "cursor" to cursor, "limit" to limit))

private fun scopeFields(scope: Selection) = listOf("categoryId" to scope.categoryId, "projectId" to scope.projectId)

private fun query(fields: List<Pair<String, Any?>>): String {
    val parts = fields.mapNotNull { (name, value) -> value?.let { name + "=" + java.net.URLEncoder.encode(it.toString(), "UTF-8") } }
    return if (parts.isEmpty()) "" else parts.joinToString("&", "?")
}

private fun taskOf(element: Any?): TodoTask? =
    (element as? JsonObject)?.let { runCatching { AppJson.decodeFromJsonElement(TodoTask.serializer(), it) }.getOrNull() }

private val Change.at get() = args?.string("at") ?: ""
private val Change.keptTask get() = taskOf(args?.get("task"))

/** The task in the answer of the server: the answer itself, or its `task`. */
private val Change.answeredTask get() = (answer as? JsonObject)?.let { taskOf(it["task"] ?: it) }
private val Change.answeredCount get() = (answer as? JsonObject)?.int("completedCount")

private fun Change.move() = TodoMove(body?.long("afterId"), body?.long("beforeId"))
private fun Change.order() = (body?.get("ids") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull }

private val byPosition = compareBy<TodoTask>({ it.position }, { it.id })

private fun List<TodoTask>.with(task: TodoTask) =
    (filter { it.id != task.id } + listOfNotNull(task.takeIf { it.completedAt == null })).sortedWith(byPosition)

internal fun reduceSnapshot(data: TodoSnapshot, change: Change): TodoSnapshot {
    val taskId = change.id("tasks")
    return when (change.kind) {
        TodoChanges.TASK_CREATE -> data.copy(tasks = data.tasks.with(change.answeredTask ?: newTask(data, change) ?: return data))
        TodoChanges.TASK_UPDATE -> data.copy(
            tasks = change.answeredTask?.let { data.tasks.with(it) }
                ?: data.tasks.map { if (it.id == taskId) patched(it, change) else it },
        )
        TodoChanges.TASK_MOVE -> data.copy(
            tasks = moved(data.tasks, taskId ?: return data, change.move(), { it.id }, { it.position }, { task, at -> task.copy(position = at) })
                ?: data.tasks,
        )
        TodoChanges.TASK_COMPLETE -> completed(data, change, taskId)
        TodoChanges.TASK_UNCOMPLETE, TodoChanges.TASK_RESTORE -> reopened(data, change, taskId)
        TodoChanges.TASK_DELETE -> data.copy(tasks = data.tasks.filter { it.id != taskId })
        TodoChanges.TASK_UNDELETE -> data.copy(tasks = data.tasks.with(change.answeredTask ?: change.keptTask ?: return data))
        else -> if (change.kind.startsWith("subtask.")) reduceSubtasks(data, change) else reduceCategories(data, change)
    }
}

private fun newTask(data: TodoSnapshot, change: Change): TodoTask? {
    val body = change.body ?: return null
    return TodoTask(
        id = change.newId ?: return null,
        title = body.string("title").orEmpty(),
        categoryId = body.long("categoryId"), projectId = body.long("projectId"), dueDate = body.string("dueDate"),
        position = topPosition(data.tasks), createdAt = change.at, lastEditedAt = change.at,
    )
}

private fun patched(task: TodoTask, change: Change): TodoTask {
    val body = change.body ?: return task
    val categoryId = if (change.has("categoryId")) body.long("categoryId") else task.categoryId
    return task.copy(
        title = body.string("title") ?: task.title,
        categoryId = categoryId,
        projectId = if (change.has("projectId")) body.long("projectId") else task.projectId.takeIf { categoryId == task.categoryId },
        dueDate = if (change.has("dueDate")) body.string("dueDate") else task.dueDate,
        flagged = body.bool("flagged") ?: task.flagged,
        notes = body.string("notes") ?: task.notes,
        lastEditedAt = change.at,
    )
}

private fun completed(data: TodoSnapshot, change: Change, id: Long?): TodoSnapshot {
    val task = data.tasks.firstOrNull { it.id == id } ?: return data
    val category = data.categories.firstOrNull { it.id == task.categoryId }
    val done = task.copy(
        completedAt = change.answeredTask?.completedAt ?: change.at, categoryName = category?.name, categoryColor = category?.color,
    )
    return data.copy(
        tasks = data.tasks - task,
        completedCount = change.answeredCount ?: (data.completedCount + 1),
        recentCompleted = (listOf(done) + data.recentCompleted.filter { it.id != id }).take(RECENT_COMPLETED),
    )
}

private fun reopened(data: TodoSnapshot, change: Change, id: Long?): TodoSnapshot {
    if (data.tasks.any { it.id == id }) return data
    val known = change.answeredTask ?: change.keptTask ?: data.recentCompleted.firstOrNull { it.id == id } ?: return data
    val position = if (change.kind == TodoChanges.TASK_RESTORE && change.answeredTask == null) topPosition(data.tasks) else known.position
    return data.copy(
        tasks = data.tasks.with(known.copy(completedAt = null, categoryName = null, categoryColor = null, position = position)),
        completedCount = change.answeredCount ?: (data.completedCount - 1).coerceAtLeast(0),
        recentCompleted = data.recentCompleted.filter { it.id != id },
    )
}

private fun reduceSubtasks(data: TodoSnapshot, change: Change): TodoSnapshot {
    val id = change.id("subtasks")?.takeIf { change.kind != TodoChanges.SUBTASK_CREATE }
    val taskId = if (id == null) change.id("tasks") else data.tasks.firstOrNull { task -> task.subtasks.any { it.id == id } }?.id
    return data.copy(tasks = data.tasks.map { if (it.id == taskId) withSubtasks(it, id, change) else it })
}

private fun withSubtasks(task: TodoTask, id: Long?, change: Change): TodoTask {
    val rows = task.subtasks
    val edited = task.copy(lastEditedAt = change.at)
    return when (change.kind) {
        TodoChanges.SUBTASK_CREATE -> {
            val newId = change.newId ?: return task
            val end = TodoSubtask(newId, task.id, change.body?.string("title").orEmpty(), position = (rows.maxOfOrNull { it.position } ?: -1.0) + 1)
            val after = change.body?.long("afterId")
            edited.copy(subtasks = after?.let { movedSubtask(rows + end, newId, TodoMove(it, null)) } ?: (rows.filter { it.id != newId } + end))
        }
        TodoChanges.SUBTASK_UPDATE -> edited.copy(
            subtasks = rows.map { row ->
                if (row.id != id) row
                else row.copy(title = change.body?.string("title") ?: row.title, done = change.body?.bool("done") ?: row.done)
            },
        )
        TodoChanges.SUBTASK_MOVE -> task.copy(subtasks = movedSubtask(rows, id ?: return task, change.move()) ?: rows)
        TodoChanges.SUBTASK_DELETE -> edited.copy(subtasks = rows.filter { it.id != id })
        else -> task
    }
}

private fun movedSubtask(rows: List<TodoSubtask>, id: Long, move: TodoMove) =
    moved(rows, id, move, { it.id }, { it.position }, { row, at -> row.copy(position = at) })

private fun reduceCategories(data: TodoSnapshot, change: Change): TodoSnapshot {
    val body = change.body
    val categoryId = change.id("categories")
    val projectId = change.id("projects")
    return when (change.kind) {
        TodoChanges.CATEGORY_CREATE -> {
            val category = TodoCategory(
                change.newId ?: return data, body?.string("name").orEmpty(), body?.string("color") ?: DEFAULT_COLOR,
                body?.string("icon") ?: DEFAULT_ICON, (data.categories.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            )
            data.copy(categories = data.categories.filter { it.id != category.id } + category)
        }
        TodoChanges.CATEGORY_UPDATE -> data.copy(
            categories = data.categories.map {
                if (it.id != categoryId) it
                else it.copy(name = body?.string("name") ?: it.name, color = body?.string("color") ?: it.color, icon = body?.string("icon") ?: it.icon)
            },
        )
        TodoChanges.CATEGORY_REORDER -> {
            val order = change.order()
            data.copy(
                categories = data.categories.map { it.copy(sortOrder = order.indexOf(it.id).takeIf { at -> at >= 0 } ?: it.sortOrder) }
                    .sortedWith(compareBy({ it.sortOrder }, { it.id })),
            )
        }
        TodoChanges.CATEGORY_DELETE -> data.copy(
            categories = data.categories.filter { it.id != categoryId },
            projects = data.projects.filter { it.categoryId != categoryId },
            tasks = data.tasks.map { if (it.categoryId == categoryId) it.copy(categoryId = null, projectId = null) else it },
        )
        TodoChanges.PROJECT_CREATE -> {
            val parent = body?.long("categoryId") ?: return data
            val project = TodoProject(
                change.newId ?: return data, parent, body.string("name").orEmpty(),
                (data.projects.filter { it.categoryId == parent }.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            )
            data.copy(projects = data.projects.filter { it.id != project.id } + project)
        }
        TodoChanges.PROJECT_UPDATE -> data.copy(
            projects = data.projects.map { if (it.id == projectId) it.copy(name = body?.string("name") ?: it.name) else it },
        )
        TodoChanges.PROJECT_REORDER -> {
            val order = change.order()
            data.copy(projects = data.projects.map { it.copy(sortOrder = order.indexOf(it.id).takeIf { at -> at >= 0 } ?: it.sortOrder) })
        }
        TodoChanges.PROJECT_DELETE -> data.copy(
            projects = data.projects.filter { it.id != projectId },
            tasks = data.tasks.map { if (it.projectId == projectId) it.copy(projectId = null) else it },
        )
        else -> data
    }
}

private fun Selection.holds(task: TodoTask) =
    (categoryId == null || task.categoryId == categoryId) && (projectId == null || task.projectId == projectId)

internal fun reduceHistory(page: TodoHistoryPage, change: Change, scope: Selection): TodoHistoryPage {
    val id = change.id("tasks")
    return when (change.kind) {
        TodoChanges.TASK_COMPLETE -> {
            val task = change.keptTask?.takeIf(scope::holds) ?: return page
            val done = task.copy(completedAt = change.answeredTask?.completedAt ?: change.at)
            page.copy(items = (page.items.filter { it.id != task.id } + done).sortedByDescending { Dates.moment(it.completedAt) })
        }
        TodoChanges.TASK_UNCOMPLETE, TodoChanges.TASK_RESTORE, TodoChanges.TASK_DELETE -> page.copy(items = page.items.filter { it.id != id })
        TodoChanges.CATEGORY_UPDATE -> page.copy(
            items = page.items.map {
                if (it.categoryId != change.id("categories")) it
                else it.copy(categoryName = change.body?.string("name") ?: it.categoryName, categoryColor = change.body?.string("color") ?: it.categoryColor)
            },
        )
        else -> page
    }
}

internal fun reducePulse(points: List<TodoPulsePoint>, change: Change, scope: Selection): List<TodoPulsePoint> {
    val step = when (change.kind) {
        TodoChanges.TASK_COMPLETE -> 1
        TodoChanges.TASK_UNCOMPLETE, TodoChanges.TASK_RESTORE -> -1
        else -> return points
    }
    val task = change.keptTask?.takeIf(scope::holds) ?: return points
    val day = Dates.day(if (step > 0) change.at else task.completedAt ?: change.at)?.toString() ?: return points
    return points.map { if (it.date == day) it.copy(count = (it.count + step).coerceAtLeast(0)) else it }
}
