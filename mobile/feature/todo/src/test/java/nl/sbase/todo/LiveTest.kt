package nl.sbase.todo

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import nl.sbase.core.store.Outbox
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Every document and every kind of change against a real backend; cleans up after itself. */
@RunWith(AndroidJUnit4::class)
class LiveTest {
    private val core by lazy { liveCore() }
    private val outbox by lazy { Outbox(core.api, core.store) }
    private val made = mutableListOf<Long>()

    /** What both sides must agree on; only the moments differ. */
    private fun TodoSnapshot.comparable() = copy(
        projects = projects.sortedBy { it.id },
        tasks = tasks.map { it.copy(createdAt = "", lastEditedAt = "", subtasks = it.subtasks.map { step -> step.copy(position = 0.0) }) },
        recentCompleted = recentCompleted.map { it.copy(createdAt = "", lastEditedAt = "", completedAt = "", subtasks = emptyList()) },
    )

    private suspend fun now() = checkNotNull(core.store.peek(TodoDocs.snapshot))

    private suspend fun fetch(): TodoSnapshot {
        assertNull(core.store.refresh(TodoDocs.snapshot))
        return now()
    }

    /** Sends what waits and checks that the phone already showed what the server made of it. */
    private suspend fun agree(what: String) {
        outbox.flush()
        assertTrue("$what: " + core.store.pending.value, core.store.pending.value.isEmpty())
        val shown = now().comparable()
        assertEquals(what, fetch().comparable(), shown)
    }

    @Test fun `everything works against the real backend`() = runBlocking {
        fetch()
        val store = core.store
        try {
            val categoryA = store.submit(TodoChanges.createCategory("Test A", "coral", "paw"))
            val categoryB = store.submit(TodoChanges.createCategory("Test B", "blue", "gift"))
            val a = checkNotNull(categoryA.newId)
            val project = store.submit(TodoChanges.createProject(a, "Project 1"))
            store.submit(TodoChanges.createProject(a, "Project 2"))
            val first = store.submit(TodoChanges.create("Live eerste", a, project.newId, "2030-01-02"))
            val second = store.submit(TodoChanges.create("Live tweede"))
            val one = checkNotNull(first.newId)
            made += listOf(one, checkNotNull(second.newId))
            val step = store.submit(TodoChanges.createSubtask(one, "Stap 1", null))
            store.submit(TodoChanges.createSubtask(one, "Stap 2", step.newId))
            store.submit(TodoChanges.createSubtask(one, "Ertussen", step.newId))
            agree("created offline")

            fun TodoSnapshot.one() = tasks.first { it.id == store.currentId(one) }
            fun TodoSnapshot.two() = tasks.first { it.id == store.currentId(second.newId!!) }
            assertEquals(listOf("Stap 1", "Ertussen", "Stap 2"), now().one().subtasks.map { it.title })

            store.submit(TodoChanges.update(now().one(), "title" to "Live aangepast", "flagged" to true))
            store.submit(TodoChanges.update(now().one(), "notes" to "- een\n- twee", "dueDate" to null))
            store.submit(TodoChanges.update(now().one(), "categoryId" to store.currentId(categoryB.newId!!), "projectId" to null))
            agree("updated")
            store.submit(TodoChanges.move(now().one(), TodoMove(now().tasks.last().id, null)))
            agree("moved down")
            store.submit(TodoChanges.move(now().one(), TodoMove(null, now().tasks.first().id)))
            agree("moved up")

            val parts = now().one().subtasks
            store.submit(TodoChanges.updateSubtask(parts[0], "done" to true, "title" to "Stap een"))
            store.submit(TodoChanges.moveSubtask(parts[2], TodoMove(null, parts[0].id)))
            store.submit(TodoChanges.deleteSubtask(parts[1]))
            agree("subtasks")

            for (scope in listOf(Selection(), Selection(store.currentId(categoryB.newId!!)))) {
                assertNull(store.refresh(TodoDocs.history(scope)))
                assertNull(store.refresh(TodoDocs.pulse(scope)))
            }
            val pulse = checkNotNull(store.peek(TodoDocs.pulse()))
            assertEquals(365, pulse.size)
            store.submit(TodoChanges.complete(now().one(), now().categories.first { it.id == now().one().categoryId }))
            agree("completed")
            val inB = TodoDocs.history(Selection(store.currentId(categoryB.newId!!)))
            val shown = checkNotNull(store.peek(inB)).items.single()
            assertNull(store.refresh(inB))
            assertEquals(shown.copy(lastEditedAt = ""), checkNotNull(store.peek(inB)).items.single().copy(lastEditedAt = ""))
            val after = checkNotNull(store.peek(TodoDocs.pulse()))
            assertEquals(pulse.sumOf { it.count } + 1, after.sumOf { it.count })
            assertNull(store.refresh(TodoDocs.pulse()))
            assertEquals(after, store.peek(TodoDocs.pulse()))
            val found = core.api.get<TodoHistoryPage>(historyPath(Selection(), "live aangepast", limit = 5))
            assertTrue(found.items.any { it.id == shown.id })

            store.submit(TodoChanges.uncomplete(shown))
            agree("taken back")
            store.submit(TodoChanges.complete(now().one().id, "x"))
            agree("completed by id only")
            store.submit(TodoChanges.restore(shown))
            agree("restored")
            val gone = now().two()
            store.submit(TodoChanges.delete(gone))
            agree("deleted")
            store.submit(TodoChanges.undelete(gone))
            agree("undeleted")

            val projects = projectsOf(now().projects, store.currentId(a))
            store.submit(TodoChanges.renameProject(projects[0], "Hernoemd"))
            store.submit(TodoChanges.reorderProjects(store.currentId(a), projects.map { it.id }.reversed()))
            agree("projects")
            store.submit(TodoChanges.deleteProject(projects[1]))
            val categories = now().categories
            val order = categories.map { it.id }
            store.submit(TodoChanges.updateCategory(categories.first { it.id == store.currentId(a) }, "name" to "Test C", "color" to "pink", "icon" to "car"))
            store.submit(TodoChanges.reorderCategories(order.reversed()))
            agree("categories")
            store.submit(TodoChanges.reorderCategories(order))
            agree("categories back")
        } finally {
            val last = fetch()
            for (id in made.map(store::currentId)) last.tasks.firstOrNull { it.id == id }?.let { store.submit(TodoChanges.delete(it)) }
            last.categories.filter { it.name.startsWith("Test ") }.forEach { store.submit(TodoChanges.deleteCategory(it)) }
            agree("cleaned up")
        }
    }
}
