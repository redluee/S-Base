package nl.sbase.todo

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** The types of `backend/src/types/todo.ts`. */
@Immutable
@Serializable
data class TodoCategory(
    val id: Long,
    val name: String,
    val color: String = DEFAULT_COLOR,
    val icon: String = DEFAULT_ICON,
    val sortOrder: Int = 0,
    val isSystem: Boolean = false,
)

@Immutable
@Serializable
data class TodoProject(val id: Long, val categoryId: Long, val name: String, val sortOrder: Int = 0, val source: String? = null)

@Immutable
@Serializable
data class TodoSubtask(val id: Long, val taskId: Long, val title: String, val done: Boolean = false, val position: Double = 0.0)

/** Where an automatic task comes from: `cashflow` (an invoice) or `minor` (a sprint). */
@Immutable
@Serializable
data class TodoLink(val module: String, val id: Long)

@Immutable
@Serializable
data class TodoTask(
    val id: Long,
    val title: String,
    val categoryId: Long? = null,
    val projectId: Long? = null,
    val dueDate: String? = null,
    val flagged: Boolean = false,
    val notes: String = "",
    val position: Double = 0.0,
    val createdAt: String = "",
    val lastEditedAt: String = "",
    val completedAt: String? = null,
    val link: TodoLink? = null,
    val subtasks: List<TodoSubtask> = emptyList(),
    /** Only filled for completed tasks: how the category was called, also when it is gone by now. */
    val categoryName: String? = null,
    val categoryColor: String? = null,
)

@Immutable
@Serializable
data class TodoSnapshot(
    val tasks: List<TodoTask> = emptyList(),
    val categories: List<TodoCategory> = emptyList(),
    val projects: List<TodoProject> = emptyList(),
    val completedCount: Int = 0,
    val recentCompleted: List<TodoTask> = emptyList(),
)

@Immutable
@Serializable
data class TodoHistoryPage(val items: List<TodoTask> = emptyList(), val nextCursor: String? = null)

@Immutable
@Serializable
data class TodoPulsePoint(val date: String, val count: Int)

/** Where a moved row lands: after one row, else before one, else at the top. */
data class TodoMove(val afterId: Long?, val beforeId: Long?)
