package nl.sbase.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.sbase.app.widget.Face
import nl.sbase.app.widget.completeTask
import nl.sbase.app.widget.faces
import nl.sbase.app.widget.midnightAfter
import nl.sbase.app.widget.setSportToday
import nl.sbase.app.widget.sportBoard
import nl.sbase.app.widget.todoBoard
import nl.sbase.core.app.Core
import nl.sbase.core.net.Account
import nl.sbase.core.net.Gate
import nl.sbase.core.text.Lang
import nl.sbase.core.ui.Dates
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.testCore
import nl.sbase.todo.TodoChanges
import nl.sbase.todo.TodoDocs
import nl.sbase.todo.TodoSnapshot
import nl.sbase.todo.TodoTask
import nl.sbase.workout.ActivityHistory
import nl.sbase.workout.DayKind
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.WorkoutDay
import nl.sbase.workout.WorkoutDocs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetTest {
    private val today = Dates.today()
    private val tasks = TodoSnapshot(listOf(TodoTask(1, "Eerste"), TodoTask(2, "Later", dueDate = today.plusDays(3).toString()),
        TodoTask(3, "Vandaag", dueDate = today.toString()), TodoTask(4, "Te laat", dueDate = today.minusDays(2).toString(), flagged = true)))
    private val activity = ActivityHistory(
        sports = listOf(Sport(7, "Hardlopen", "run"), Sport(8, "Zwemmen", "swimming"), Sport(9, "Weg", hidden = true)),
        sportDays = listOf(SportDay(today.minusDays(1).toString(), 8), SportDay(today.minusDays(5).toString(), 7)),
        workouts = listOf(WorkoutDay(1, "Kracht", today.minusDays(1).toString()), WorkoutDay(2, "Kracht", today.minusDays(7).toString())),
    )

    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun withServer(block: suspend (Core, FakeServer) -> Unit) = runBlocking {
        FakeServer().use { server ->
            val core = testCore(server)
            core.store.open(core.session.owner)
            block(core, server)
        }
    }

    private fun offline(block: suspend (Core) -> Unit) = withServer { core, server ->
        block(core)
        assertTrue(server.seen.none { it.method != "GET" })
    }

    @Test fun `late and today come first, the rest keeps its order`() {
        val board = todoBoard(tasks, today)
        assertEquals(listOf(4L, 3L, 1L, 2L), board.rows.map { it.id })
        assertEquals(2, board.urgent)
        assertEquals(0, board.more)
        assertTrue(board.rows.first().flagged)
        val many = todoBoard(TodoSnapshot(List(50) { TodoTask(it + 1L, "Taak $it") }), today)
        assertEquals(40 to 10, many.rows.size to many.more)
    }

    @Test fun `tomorrow the same tasks are ordered anew`() = assertEquals(3, todoBoard(tasks, today.plusDays(3)).urgent)

    @Test fun `ticking a task puts it in the outbox once`() = offline { core ->
        core.store.put(TodoDocs.snapshot, tasks)
        assertTrue(completeTask(core, locked = false, taskId = 3))
        assertFalse(completeTask(core, locked = false, taskId = 3))
        val change = core.store.pending.value.single().change
        assertEquals(TodoChanges.TASK_COMPLETE to "/todo/tasks/3/complete", change.kind to change.path)
        assertFalse(core.store.peek(TodoDocs.snapshot)!!.tasks.any { it.id == 3L })
    }

    @Test fun `nothing can be done while locked, logged out or without the module`() = offline { core ->
        core.store.put(TodoDocs.snapshot, tasks)
        core.store.put(WorkoutDocs.activity, activity)
        assertFalse(completeTask(core, locked = true, taskId = 3))
        assertFalse(setSportToday(core, locked = true, sportId = 7, done = true))
        core.session.update { it.copy(account = Account(1, "admin", modules = listOf("finance"))) }
        assertFalse(completeTask(core, locked = false, taskId = 3))
        core.session.update { it.copy(account = null) }
        assertFalse(completeTask(core, locked = false, taskId = 3))
        assertFalse(setSportToday(core, locked = false, sportId = 7, done = true))
        assertTrue(core.store.pending.value.isEmpty())
    }

    @Test fun `the face follows the data, the lock and the login`() = withServer { core, _ ->
        core.start()
        core.ready()
        core.store.put(TodoDocs.snapshot, tasks)
        val used = MutableStateFlow(false)
        val locked = MutableStateFlow(false)
        val face = faces(core, "todo", TodoDocs.snapshot, used, locked, MutableStateFlow(today), ::todoBoard)
            .stateIn(core.scope, SharingStarted.Eagerly, null)
        suspend fun reaches(text: String, check: (Face<*>?) -> Boolean) =
            runCatching { withTimeout(5_000) { face.first(check) } }.onFailure { throw AssertionError("$text, was ${face.value}") }
        fun rows(value: Face<*>?) = ((value as? Face.Open<*>)?.board as? nl.sbase.app.widget.TodoBoard)?.rows?.size
        assertNull(face.value)
        used.value = true
        reaches("open") { rows(it) == 4 }
        completeTask(core, locked = false, taskId = 1)
        reaches("one less") { rows(it) == 3 }
        locked.value = true
        reaches("locked") { it == Face.Closed }
        locked.value = false
        reaches("unlocked") { rows(it) == 3 }
        core.session.update { it.copy(account = null) }
        reaches("logged out") { it == Face.Closed }
        core.session.update { it.copy(account = Account(2, "tester", modules = listOf("todo"))) }
        reaches("nothing of the other user") { it == Face.Waiting }
        core.session.update { it.copy(account = null) }
    }

    @Test fun `seven days and the sport of last time`() {
        val board = sportBoard(activity, today)
        assertEquals(listOf(DayKind.Rest, DayKind.Sport, DayKind.Rest, DayKind.Rest, DayKind.Rest, DayKind.Both, DayKind.Rest), board.days.map { it.kind })
        assertEquals(listOf("Zwemmen" to false, 2, true), listOf(board.sport?.name to board.done, board.active, board.days.last().isToday))
        assertNull(sportBoard(ActivityHistory(), today).sport)
        assertEquals("M D W D V Z Z", sportBoard(activity, LocalDate.of(2026, 3, 1)).days.joinToString(" ") { it.letter })
    }

    @Test fun `logging a sport for today and taking it back`() = offline { core ->
        core.store.put(WorkoutDocs.activity, activity)
        assertTrue(setSportToday(core, locked = false, sportId = 8, done = true))
        assertFalse(setSportToday(core, locked = false, sportId = 8, done = true))
        assertTrue(sportBoard(core.store.peek(WorkoutDocs.activity)!!, today).done)
        assertTrue(setSportToday(core, locked = false, sportId = 8, done = false))
        assertFalse(setSportToday(core, locked = false, sportId = 9, done = true))
        assertEquals(listOf("sport.log", "sport.unlog"), core.store.pending.value.map { it.change.kind })
        assertEquals("/workouts/sport-days/$today/8", core.store.pending.value.first().change.path)
    }

    @Test fun `the day turns at Dutch midnight`() =
        assertEquals("2026-03-28T23:00:00Z", java.time.Instant.ofEpochMilli(midnightAfter(LocalDate.of(2026, 3, 28))).toString())

    @Test fun `asks to notify only when there is something to tell`() {
        assertFalse(hasNews(refused = false, waiting = true, gate = Gate.Open))
        assertFalse(hasNews(refused = false, waiting = false, gate = Gate.Login))
        assertTrue(hasNews(refused = false, waiting = true, gate = Gate.Access))
        assertTrue(hasNews(refused = true, waiting = false, gate = Gate.Open))
    }
}
