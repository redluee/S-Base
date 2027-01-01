package nl.sbase.todo

import java.util.UUID
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/**
 * Everything the user can do with tasks, as changes for `Store.submit`. Public, so the dashboard and the widget can use
 * them too. `args.at` is the moment it happened; `args.task` keeps the whole task for screens that no longer have it.
 */
object TodoChanges {
    const val MODULE = "todo"

    const val TASK_CREATE = "task.create"
    const val TASK_UPDATE = "task.update"
    const val TASK_MOVE = "task.move"
    const val TASK_COMPLETE = "task.complete"
    const val TASK_UNCOMPLETE = "task.uncomplete"
    const val TASK_DELETE = "task.delete"
    const val TASK_UNDELETE = "task.undelete"
    const val TASK_RESTORE = "task.restore"
    const val SUBTASK_CREATE = "subtask.create"
    const val SUBTASK_UPDATE = "subtask.update"
    const val SUBTASK_MOVE = "subtask.move"
    const val SUBTASK_DELETE = "subtask.delete"
    const val CATEGORY_CREATE = "category.create"
    const val CATEGORY_UPDATE = "category.update"
    const val CATEGORY_REORDER = "category.reorder"
    const val CATEGORY_DELETE = "category.delete"
    const val PROJECT_CREATE = "project.create"
    const val PROJECT_UPDATE = "project.update"
    const val PROJECT_REORDER = "project.reorder"
    const val PROJECT_DELETE = "project.delete"

    private const val TASK_GONE = "todo.taskNotFound"
    private const val SUBTASK_GONE = "todo.subtaskNotFound"

    private fun change(
        kind: String,
        method: String,
        path: String,
        label: String,
        body: JsonObject? = null,
        task: TodoTask? = null,
        newId: Long? = null,
        merge: String? = null,
        settledBy: List<String> = emptyList(),
        key: String = UUID.randomUUID().toString(),
    ) = Change(
        MODULE, kind, method, "/todo$path", body,
        args = body("at" to Dates.nowIso(), *task?.let { arrayOf("task" to json(it)) }.orEmpty()),
        newId = newId, merge = merge, settledBy = settledBy, label = label, key = key,
    )

    private fun json(task: TodoTask) = AppJson.encodeToJsonElement(TodoTask.serializer(), task)

    /** A new task at the top of the list. Its temporary id is `newId` of the change. */
    fun create(title: String, categoryId: Long? = null, projectId: Long? = null, dueDate: String? = null): Change {
        val key = UUID.randomUUID().toString()
        val name = normalizeTitle(title).take(TITLE_MAX)
        return change(
            TASK_CREATE, "POST", "/tasks", t("todo.change.create", "title" to name),
            body("title" to name, "categoryId" to categoryId, "projectId" to projectId, "dueDate" to dueDate, "clientKey" to key),
            newId = Ids.next(), key = key,
        )
    }

    /** [fields]: title, categoryId with projectId, dueDate, flagged, notes. */
    fun update(task: TodoTask, vararg fields: Pair<String, Any?>) = change(
        TASK_UPDATE, "PATCH", "/tasks/${task.id}", t("todo.change.update", "title" to task.title), body(*fields), merge = "task:${task.id}",
    )

    fun move(task: TodoTask, move: TodoMove) = change(
        TASK_MOVE, "POST", "/tasks/${task.id}/move", t("todo.change.move", "title" to task.title),
        body("afterId" to move.afterId, "beforeId" to move.beforeId), settledBy = listOf(TASK_GONE),
    )

    /** Give the full [task] with its [category] when they are known: then the history is right without a connection too. */
    fun complete(task: TodoTask, category: TodoCategory? = null) =
        completion(task.id, task.title, task.copy(categoryName = category?.name, categoryColor = category?.color))

    fun complete(taskId: Long, title: String) = completion(taskId, title, null)

    private fun completion(id: Long, title: String, task: TodoTask?) = change(
        TASK_COMPLETE, "POST", "/tasks/$id/complete", t("todo.change.complete", "title" to title),
        task = task, settledBy = listOf("todo.alreadyCompleted", TASK_GONE),
    )

    /** The task goes back to its old place. Without [task] the recent completions must still hold it to show it at once. */
    fun uncomplete(taskId: Long, title: String, task: TodoTask? = null) = change(
        TASK_UNCOMPLETE, "POST", "/tasks/$taskId/uncomplete", t("todo.change.restore", "title" to title),
        task = task, settledBy = listOf("todo.notCompleted"),
    )

    fun uncomplete(task: TodoTask) = uncomplete(task.id, task.title, task)

    fun delete(task: TodoTask) = change(
        TASK_DELETE, "DELETE", "/tasks/${task.id}", t("todo.change.delete", "title" to task.title), task = task,
    )

    fun undelete(task: TodoTask) = change(
        TASK_UNDELETE, "POST", "/tasks/${task.id}/undelete", t("todo.change.restore", "title" to task.title), task = task,
    )

    /** From the history back to the top of the list. */
    fun restore(task: TodoTask) = change(
        TASK_RESTORE, "POST", "/tasks/${task.id}/restore", t("todo.change.restore", "title" to task.title),
        task = task, settledBy = listOf("todo.notCompleted"),
    )

    fun createSubtask(taskId: Long, title: String, afterId: Long?): Change {
        val name = normalizeTitle(title).take(SUBTASK_MAX)
        return change(
            SUBTASK_CREATE, "POST", "/tasks/$taskId/subtasks", t("todo.change.create", "title" to name),
            body("title" to name, "afterId" to afterId), newId = Ids.next(),
        )
    }

    /** [fields]: title, done. */
    fun updateSubtask(subtask: TodoSubtask, vararg fields: Pair<String, Any?>) = change(
        SUBTASK_UPDATE, "PATCH", "/subtasks/${subtask.id}", t("todo.change.update", "title" to subtask.title), body(*fields),
        merge = "subtask:${subtask.id}", settledBy = listOf(SUBTASK_GONE),
    )

    fun moveSubtask(subtask: TodoSubtask, move: TodoMove) = change(
        SUBTASK_MOVE, "POST", "/subtasks/${subtask.id}/move", t("todo.change.move", "title" to subtask.title),
        body("afterId" to move.afterId, "beforeId" to move.beforeId), settledBy = listOf(SUBTASK_GONE),
    )

    fun deleteSubtask(subtask: TodoSubtask) =
        change(SUBTASK_DELETE, "DELETE", "/subtasks/${subtask.id}", t("todo.change.delete", "title" to subtask.title))

    fun createCategory(name: String, color: String, icon: String) = change(
        CATEGORY_CREATE, "POST", "/categories", t("todo.change.create", "title" to name),
        body("name" to name, "color" to color, "icon" to icon), newId = Ids.next(),
    )

    /** [fields]: name, color, icon. */
    fun updateCategory(category: TodoCategory, vararg fields: Pair<String, Any?>) = change(
        CATEGORY_UPDATE, "PATCH", "/categories/${category.id}", t("todo.change.update", "title" to category.name), body(*fields),
        merge = "category:${category.id}",
    )

    fun reorderCategories(ids: List<Long>) = change(
        CATEGORY_REORDER, "POST", "/categories/reorder", t("todo.change.order"), body("ids" to ids),
        merge = "categories", settledBy = listOf("todo.invalidOrder"),
    )

    fun deleteCategory(category: TodoCategory) =
        change(CATEGORY_DELETE, "DELETE", "/categories/${category.id}", t("todo.change.delete", "title" to category.name))

    fun createProject(categoryId: Long, name: String) = change(
        PROJECT_CREATE, "POST", "/projects", t("todo.change.create", "title" to name),
        body("categoryId" to categoryId, "name" to name), newId = Ids.next(),
    )

    fun renameProject(project: TodoProject, name: String) = change(
        PROJECT_UPDATE, "PATCH", "/projects/${project.id}", t("todo.change.update", "title" to name), body("name" to name),
        merge = "project:${project.id}",
    )

    fun reorderProjects(categoryId: Long, ids: List<Long>) = change(
        PROJECT_REORDER, "POST", "/categories/$categoryId/projects/reorder", t("todo.change.order"), body("ids" to ids),
        merge = "projects:$categoryId", settledBy = listOf("todo.invalidOrder"),
    )

    fun deleteProject(project: TodoProject) =
        change(PROJECT_DELETE, "DELETE", "/projects/${project.id}", t("todo.change.delete", "title" to project.name))
}
