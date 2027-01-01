package nl.sbase.todo

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import nl.sbase.core.text.Lang
import nl.sbase.core.ui.Dates
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.testCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocsTest {
    private val work = TodoCategory(5, "Werk", "sky", sortOrder = 0)
    private val home = TodoCategory(6, "Thuis", "teal", sortOrder = 1)
    private val data = TodoSnapshot(
        tasks = listOf(task(1) { copy(categoryId = 5, projectId = 9) }, task(2) { copy(categoryId = 6) }, task(3)),
        categories = listOf(work, home), projects = listOf(TodoProject(9, 5, "Site")), completedCount = 7,
    )

    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    @Test fun `a new task goes to the top`() {
        val change = TodoChanges.create("  Koop \n melk ", 5, 9, "2026-12-01")
        val added = reduceSnapshot(data, change).tasks.first()
        assertEquals(change.newId, added.id)
        assertEquals("Koop melk", added.title)
        assertEquals(listOf(5L, 9L, "2026-12-01"), listOf(added.categoryId, added.projectId, added.dueDate))
    }

    @Test fun `another category takes the task out of its project`() {
        val moved = reduceSnapshot(data, TodoChanges.update(data.tasks[0], "categoryId" to 6L)).tasks.first()
        assertEquals(6L to null, moved.categoryId to moved.projectId)
        val cleared = reduceSnapshot(data, TodoChanges.update(data.tasks[0].copy(dueDate = "2026-12-01"), "dueDate" to null)).tasks.first()
        assertEquals(null, cleared.dueDate)
        assertEquals(5L, cleared.categoryId)
    }

    @Test fun `completing and taking it back leaves everything as it was`() {
        val done = reduceSnapshot(data, TodoChanges.complete(data.tasks[0], work))
        assertEquals(listOf(2L, 3L), done.tasks.map { it.id })
        assertEquals(8, done.completedCount)
        assertEquals("Werk" to "sky", done.recentCompleted.single().let { it.categoryName to it.categoryColor })
        assertEquals(data, reduceSnapshot(done, TodoChanges.uncomplete(1, "Taak 1")))
    }

    @Test fun `the history and the year follow a completion`() {
        val day = Dates.today().toString()
        val change = TodoChanges.complete(data.tasks[0], work)
        val page = reduceHistory(TodoHistoryPage(), change, Selection(5))
        assertEquals("Werk", page.items.single().categoryName)
        assertTrue(reduceHistory(TodoHistoryPage(), change, Selection(6)).items.isEmpty())
        val points = listOf(TodoPulsePoint("2020-01-01", 1), TodoPulsePoint(day, 2))
        assertEquals(listOf(1, 3), reducePulse(points, change, Selection()).map { it.count })
        assertEquals(listOf(1, 2), reducePulse(points, change, Selection(6)).map { it.count })
        val restored = TodoChanges.restore(page.items.single())
        assertTrue(reduceHistory(page, restored, Selection()).items.isEmpty())
        assertEquals(listOf(1, 1), reducePulse(points, restored, Selection()).map { it.count })
        assertEquals(1L, reduceSnapshot(data.copy(tasks = data.tasks.drop(1)), restored).tasks.first().id)
    }

    @Test fun `deleting a category keeps its tasks`() {
        val next = reduceSnapshot(data, TodoChanges.deleteCategory(work))
        assertEquals(null to null, next.tasks[0].let { it.categoryId to it.projectId })
        assertEquals(6L, next.tasks[1].categoryId)
        assertTrue(next.projects.isEmpty())
    }

    @Test fun `subtasks are added in order, ticked, moved and removed`() {
        val first = TodoChanges.createSubtask(1, "Een", null)
        val second = TodoChanges.createSubtask(1, "Twee", first.newId)
        val both = reduceSnapshot(reduceSnapshot(data, first), second)
        val steps = both.tasks[0].subtasks
        assertEquals(listOf("Een", "Twee"), steps.map { it.title })
        val moved = reduceSnapshot(both, TodoChanges.moveSubtask(steps[1], TodoMove(null, steps[0].id)))
        assertEquals(listOf("Twee", "Een"), moved.tasks[0].subtasks.map { it.title })
        val ticked = reduceSnapshot(moved, TodoChanges.updateSubtask(steps[0], "done" to true))
        assertEquals(listOf(false, true), ticked.tasks[0].subtasks.map { it.done })
        assertEquals(listOf("Een"), reduceSnapshot(ticked, TodoChanges.deleteSubtask(steps[1])).tasks[0].subtasks.map { it.title })
    }

    @Test fun `taking back an offline completion sends nothing`() = runBlocking {
        FakeServer().use { server ->
            val core = testCore(server)
            core.store.open(core.session.owner)
            core.store.put(TodoDocs.snapshot, data)
            val saved = core.store.submit(TodoChanges.complete(data.tasks[0], work))
            assertEquals(2, core.store.peek(TodoDocs.snapshot)?.tasks?.size)
            assertTrue(core.store.withdraw(saved.key))
            assertEquals(data, core.store.peek(TodoDocs.snapshot))
            assertTrue(core.store.pending.value.isEmpty())
        }
    }
}
