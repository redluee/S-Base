package nl.sbase.dashboard

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import nl.sbase.core.store.Change
import nl.sbase.core.store.Outbox
import nl.sbase.core.ui.Dates
import nl.sbase.testkit.liveCore
import nl.sbase.todo.TodoChanges
import nl.sbase.todo.TodoDocs
import nl.sbase.workout.WorkoutChanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The page against a real backend; puts everything back. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LiveTest {
    private val core by lazy { liveCore() }

    private suspend fun glances() = checkNotNull(core.store.peek(DashboardDocs.glances))
    private suspend fun layout() = checkNotNull(core.store.peek(DashboardDocs.layout))

    /** Sends what waits and checks that the page already showed what the server made of it. */
    private suspend fun agree(what: String) {
        Outbox(core.api, core.store).flush()
        assertTrue("$what: " + core.store.pending.value, core.store.pending.value.isEmpty())
        val shown = glances() to layout()
        assertNull(core.store.refresh(DashboardDocs.glances))
        assertNull(core.store.refresh(DashboardDocs.layout))
        val server = checkNotNull(glances().todo)
        // The server orders tasks of the same urgency by their place in the list, which the glance does not tell.
        assertEquals(what, server.copy(tasks = server.tasks.sortedBy { it.id }), shown.first.todo!!.let { it.copy(tasks = it.tasks.sortedBy { task -> task.id }) })
        // The page takes that from the task list itself, and is then exactly the same.
        val list = checkNotNull(core.store.peek(TodoDocs.snapshot))
        assertEquals(what, server, todoGlance(list, todoLines(list, Dates.today()), Dates.today()).let { it.copy(tasks = it.tasks.take(6)) })
        val (now, then) = glances().workout!! to shown.first.workout!!
        assertEquals(what, listOf(now.sports, now.sportList.toSet(), now.lastSportId), listOf(then.sports, then.sportList.toSet(), then.lastSportId))
        assertEquals(what, layout(), shown.second)
    }

    @Test fun `the page agrees with the backend`() = runBlocking {
        val store = core.store
        for (doc in listOf(DashboardDocs.glances, DashboardDocs.layout, TodoDocs.snapshot)) assertNull(store.refresh(doc))
        assertNotNull(core.api.get<PulseGlance>("/pulse/glance"))
        val before = layout()
        val undo = mutableListOf<suspend () -> Change>()
        try {
            store.submit(DashboardDocs.saveLayout(before.copy(order = listOf("workout", "todo"), sizes = mapOf("workout" to "large"))))
            val last = layout().copy(collapsed = listOf("resume"), chartOnly = listOf("finance"))
            store.submit(DashboardDocs.saveLayout(last))
            assertEquals(1, store.pending.value.size)
            agree("layout")
            assertEquals(last, layout())

            val today = Dates.today()
            val late = checkNotNull(store.submit(TodoChanges.create("Dashboard laat", null, null, today.minusDays(3).toString())).newId)
            val now = checkNotNull(store.submit(TodoChanges.create("Dashboard vandaag", null, null, today.toString())).newId)
            val some = checkNotNull(store.submit(TodoChanges.create("Dashboard ooit", null, null, null)).newId)
            suspend fun task(id: Long) = checkNotNull(store.peek(TodoDocs.snapshot)).let { data -> (data.tasks + data.recentCompleted).first { it.id == store.currentId(id) } }
            for (id in listOf(late, now, some)) undo += { TodoChanges.delete(task(id)) }
            agree("tasks")
            store.submit(TodoChanges.update(task(some), "flagged" to true, "title" to "Dashboard gemarkeerd"))
            store.submit(TodoChanges.update(task(late), "dueDate" to today.toString()))
            agree("task changes")
            val done = task(now)
            store.submit(TodoChanges.complete(done, null))
            agree("completed")
            store.submit(TodoChanges.uncomplete(done))
            agree("taken back")

            val sport = WorkoutChanges.createSport("Dashboardsport", "bike")
            val sportId = checkNotNull(sport.newId)
            store.submit(sport)
            undo += { WorkoutChanges.removeSport(nl.sbase.workout.Sport(store.currentId(sportId), "Dashboardsport")) }
            store.submit(WorkoutChanges.logSport(sportId, "Dashboardsport"))
            store.submit(WorkoutChanges.logSport(sportId, "Dashboardsport", today.minusDays(1)))
            agree("sport")
            store.submit(WorkoutChanges.unlogSport(store.currentId(sportId), "Dashboardsport"))
            agree("sport taken back")
            store.submit(WorkoutChanges.unlogSport(store.currentId(sportId), "Dashboardsport", today.minusDays(1)))
        } finally {
            store.submit(DashboardDocs.saveLayout(before))
            for (step in undo) store.submit(step())
            Outbox(core.api, store).flush()
        }
        assertEquals(before, layout())
    }
}
