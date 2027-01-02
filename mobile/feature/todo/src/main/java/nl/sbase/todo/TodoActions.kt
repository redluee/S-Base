package nl.sbase.todo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import java.util.Collections
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Change
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Notices

/** Rows that make an entrance when they appear: just added, or taken back. */
internal object Entrances {
    private val added = Collections.synchronizedSet(mutableSetOf<Long>())
    private val returned = Collections.synchronizedSet(mutableSetOf<Long>())

    fun add(id: Long) = added.add(id)
    fun giveBack(id: Long) = returned.add(id)
    fun isNew(id: Long) = id in added
    fun takeNew(id: Long) = added.remove(id)
    fun takeReturned(id: Long) = returned.remove(id)
}

/** What the user can do with tasks, with undo. Work goes on when the screen is left. */
@Stable
class TodoActions internal constructor(private val core: Core, private val notices: Notices) {
    /** Saved in the order of the calls, because every call takes its place in the line at once. */
    fun submit(vararg changes: Change) {
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) { changes.forEach { core.store.submit(it) } }
    }

    /** Takes [change] back with the undo button: out of the queue when it was not sent yet, otherwise with [inverse]. */
    private fun submitWithUndo(change: Change, text: String, onUndo: () -> Unit = {}, inverse: () -> List<Change>) {
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val saved = core.store.submit(change)
            notices.undo(text) {
                onUndo()
                if (!core.store.withdraw(saved.key)) inverse().forEach { core.store.submit(it) }
            }
        }
    }

    /** Adds a task at the top and gives its id. A text that is too long for a title is kept in full in the notes. */
    fun create(text: String, selection: Selection = Selection(), dueDate: String? = null): Long? {
        val title = normalizeTitle(text)
        if (title.isEmpty()) return null
        val change = TodoChanges.create(title, selection.categoryId, selection.projectId, dueDate)
        val id = checkNotNull(change.newId)
        Entrances.add(id)
        if (title.length <= TITLE_MAX) submit(change)
        else submit(change, TodoChanges.update(TodoTask(id, title.take(TITLE_MAX)), "notes" to text.trim().take(NOTES_MAX)))
        return id
    }

    fun complete(task: TodoTask, category: TodoCategory?) =
        submitWithUndo(TodoChanges.complete(task, category), task.title, { Entrances.giveBack(core.store.currentId(task.id)) }) {
            listOf(TodoChanges.uncomplete(task))
        }

    fun delete(task: TodoTask) = submitWithUndo(TodoChanges.delete(task), task.title) { listOf(TodoChanges.undelete(task)) }

    fun deleteSubtask(task: TodoTask, subtask: TodoSubtask) {
        val before = task.subtasks.takeWhile { it.id != subtask.id }.lastOrNull()
        submitWithUndo(TodoChanges.deleteSubtask(subtask), subtask.title) {
            val again = TodoChanges.createSubtask(task.id, subtask.title, before?.id)
            listOfNotNull(
                again,
                if (subtask.done) TodoChanges.updateSubtask(subtask.copy(id = checkNotNull(again.newId)), "done" to true) else null,
            )
        }
    }
}

@Composable
fun rememberTodoActions(): TodoActions {
    val core = LocalCore.current
    val notices = LocalNotices.current
    return remember(core, notices) { TodoActions(core, notices) }
}
