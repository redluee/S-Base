package nl.sbase.dashboard

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import java.time.LocalDate
import nl.sbase.core.app.Modules
import nl.sbase.core.text.Lang
import nl.sbase.core.ui.Dates
import nl.sbase.todo.TodoChanges
import nl.sbase.todo.TodoSnapshot
import nl.sbase.todo.TodoTask
import nl.sbase.workout.DayKind
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.WorkoutChanges
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RulesTest {
    private val today = Dates.today()

    @Before fun language() = Lang.load(ApplicationProvider.getApplicationContext())

    @Test fun `greets by the hour in the Netherlands`() {
        fun at(time: String) = greetingKey(Instant.parse("2030-01-10T$time:00Z")).substringAfterLast('.')
        assertEquals(listOf("night", "morning", "afternoon", "evening", "night"), listOf("04:59", "05:00", "11:00", "17:00", "23:00").map(::at))
    }

    @Test fun `urgent signals come first`() {
        val glances = Glances(
            todo = TodoGlance(open = 5, overdue = 1, today = 2), cashflow = CashflowGlance(openCount = 1, overdueCount = 1, korLevel = "near"),
            minor = MinorGlance(daysUntilShowAndGrow = 0), photos = PhotosGlance(10, 2),
            minecraft = MinecraftGlance(listOf(ServerGlance("a", "A", true, 2), ServerGlance("b", "B"))),
        )
        assertEquals(
            listOf(
                "1 taak te laat", "1 factuur te laat", "2 taken voor vandaag", "KOR-grens komt dichtbij", "Show & Grow is vandaag", "2 spelers online",
                "2 momenten wachten op jou",
            ),
            signalsFrom(glances).map { it.text },
        )
        assertEquals(listOf(true, true, false, false, false, false, false), signalsFrom(glances).map { it.urgent })
        assertEquals(emptyList<Signal>(), signalsFrom(Glances(minor = MinorGlance(daysUntilShowAndGrow = 8))))
    }

    @Test fun `marks days and moves on to a new week by itself`() {
        val monday = LocalDate.of(2030, 1, 7)
        val glance = WorkoutGlance(
            week = List(7) { WeekDay(monday.plusDays(it.toLong()).toString(), if (it < 2) 1 else 0) },
            sports = listOf(SportDay("2030-01-08", 1), SportDay("2030-01-09", 1)),
        )
        assertEquals(
            listOf(DayKind.Workout, DayKind.Both, DayKind.Sport, DayKind.Rest), glance.weekOf(monday.plusDays(3)).take(4).map { dayKind(it, glance) },
        )
        val next = glance.weekOf(monday.plusDays(7))
        assertEquals("2030-01-14" to 0, next[0].date to next.sumOf { it.count })
    }

    @Test fun `counts the days of a sprint on without the server`() {
        val glance = MinorGlance(SprintGlance(1, "Sprint", "2030-01-01", "2030-01-11"), 0.2f, 5)
        val later = glance.on(LocalDate.of(2030, 1, 6), LocalDate.of(2030, 1, 3))
        assertEquals(2 to 0.5f, later.daysUntilShowAndGrow to later.progress)
        assertEquals(glance, glance.on(LocalDate.of(2030, 1, 3), LocalDate.of(2030, 1, 3)))
    }

    @Test fun `finds pages by any of their words`() {
        val all = commandsFor(Modules.all)
        assertEquals(Modules.all.map { it.id }, filterCommands(all, " ").map { it.id })
        assertEquals("/cashflow/invoices/new", filterCommands(all, "nieuwe fact").first().href)
        assertEquals("/finance", filterCommands(all, "fin").first().href)
        assertEquals(emptyList<Command>(), filterCommands(all, "bestaat niet"))
        assertEquals(listOf("/settings"), filterCommands(all, "instell").map { it.href })
        assertEquals(setOf("lists"), commandsFor(listOf(Modules.byId("lists")!!)).mapNotNull { it.module?.id }.toSet())
    }

    @Test fun `tasks that are due come first, then flagged ones`() {
        fun task(id: Long, due: LocalDate? = null, flagged: Boolean = false) = TodoTask(id, "t$id", dueDate = due?.toString(), flagged = flagged)
        val data = TodoSnapshot(listOf(task(1), task(2, flagged = true), task(3, today), task(4, today.minusDays(1)), task(5, today.plusDays(1))))
        val lines = todoLines(data, today)
        assertEquals(listOf(4L, 3L, 2L, 1L, 5L), lines.map { it.task.id })
        val glance = todoGlance(data, lines, today)
        assertEquals(Triple(5, 1, 1), Triple(glance.open, glance.overdue, glance.today))
    }

    @Test fun `unsent task changes show in the counts`() {
        val late = TodoTask(7, "Laat", dueDate = today.minusDays(2).toString())
        val start = TodoGlance(2, 1, 0, listOf(TaskGlance(7, "Laat", late.dueDate), TaskGlance(8, "Later")))
        val added = reduceTodo(start, TodoChanges.create("Nieuw", null, null, today.toString()))
        assertEquals(Triple(3, 1, 1), Triple(added.open, added.overdue, added.today))
        assertEquals(listOf("Laat", "Nieuw", "Later"), added.tasks.map { it.title })
        val done = reduceTodo(start, TodoChanges.complete(late, null))
        assertEquals(Triple(1, 0, 1), Triple(done.open, done.overdue, done.tasks.size))
        assertEquals(start, reduceTodo(done, TodoChanges.uncomplete(late)))
        val moved = reduceTodo(start, TodoChanges.update(late, "dueDate" to today.toString()))
        assertEquals(Triple(2, 0, 1), Triple(moved.open, moved.overdue, moved.today))
    }

    @Test fun `a sport that was just logged is there at once`() {
        val start = WorkoutGlance(sports = listOf(SportDay(today.minusDays(1).toString(), 1)), sportList = listOf(Sport(1, "Tennis", "tennis"), Sport(2, "Fietsen", "bike")), lastSportId = 1)
        val logged = reduceWorkout(start, WorkoutChanges.logSport(2, "Fietsen"))
        assertEquals(SportDay(today.toString(), 2) to 2L, logged.sports.last() to logged.lastSportId)
        assertEquals(logged, reduceWorkout(logged, WorkoutChanges.logSport(2, "Fietsen")))
        assertEquals(start, reduceWorkout(logged, WorkoutChanges.unlogSport(2, "Fietsen")))
        val before = reduceWorkout(start, WorkoutChanges.logSport(2, "Fietsen", today.minusDays(3)))
        assertEquals(listOf(2L, 1L) to 1L, before.sports.map { it.sportId } to before.lastSportId)
        assertNull(reduceWorkout(start, WorkoutChanges.logSport(2, "Fietsen", today.minusDays(40))).sports.firstOrNull { it.sportId == 2L })
    }

    @Test fun `a completed task keeps its place until the next look`() {
        fun line(id: Long) = TodoLine(TodoTask(id, "Taak $id"), null)
        val before = listOf(line(1), line(2), line(3), line(4))
        val touched = mapOf(2L to TouchedLine(before[1], 1, true), 4L to TouchedLine(before[3], 3, true))
        assertEquals(before, withTouched(before, emptyMap()))
        assertEquals(listOf(1L, 2L, 3L, 4L), withTouched(listOf(line(1), line(3)), touched).map { it.task.id })
        assertEquals(listOf(5L, 2L, 4L), withTouched(listOf(line(5)), touched).map { it.task.id })
        assertEquals(listOf(1L, 2L, 3L, 4L), withTouched(before, touched).map { it.task.id })
    }
}
