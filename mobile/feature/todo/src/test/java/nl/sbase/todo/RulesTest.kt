package nl.sbase.todo

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import nl.sbase.core.text.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

internal fun task(id: Long, position: Double = id.toDouble(), change: TodoTask.() -> TodoTask = { this }) =
    TodoTask(id, "Taak $id", position = position, createdAt = "2026-11-18T10:00:00.000Z", lastEditedAt = "2026-11-18T10:00:00.000Z").change()

@RunWith(AndroidJUnit4::class)
class RulesTest {
    private val today = LocalDate.parse("2026-11-18")

    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    @Test fun `due dates are named by how close they are`() {
        fun badge(day: String) = dueBadge(day, today)?.let { it.label to it.tone }
        assertNull(dueBadge(null, today))
        assertEquals("Vandaag" to DueTone.Today, badge("2026-11-18"))
        assertEquals("Morgen" to DueTone.Soon, badge("2026-11-19"))
        assertEquals("Zaterdag" to DueTone.Soon, badge("2026-11-21"))
        assertEquals("Ma 30 nov" to DueTone.Later, badge("2026-11-30"))
        assertEquals("Gisteren" to DueTone.Overdue, badge("2026-11-17"))
        assertEquals("3 dagen te laat" to DueTone.Overdue, badge("2026-11-15"))
    }

    @Test fun `the summary counts open, late and today`() {
        val tasks = listOf(null, "2026-11-18", "2026-11-10", "2026-12-01").mapIndexed { at, due -> task(at.toLong()) { copy(dueDate = due) } }
        assertEquals(ListSummary(4, 1, 1), listSummary(tasks, today))
    }

    @Test fun `untouched tasks fade, unless they are planned or automatic`() {
        fun opacity(edited: String, due: String? = null, link: TodoLink? = null) =
            agingOpacity(task(1) { copy(lastEditedAt = edited, dueDate = due, link = link) }, today)
        assertEquals(1f, opacity("2026-10-20T10:00:00Z"))
        assertEquals(0.7f, opacity("2026-10-19T10:00:00Z"))
        assertEquals(0.5f, opacity("2026-09-19T10:00:00Z"))
        assertEquals(1f, opacity("2026-01-01T10:00:00Z", due = "2026-11-19"))
        assertEquals(1f, opacity("2026-01-01T10:00:00Z", link = TodoLink("cashflow", 1)))
        assertEquals(0.5f, opacity("2026-01-01T10:00:00Z", due = "2026-11-18"))
    }

    private fun move(tasks: List<TodoTask>, id: Long, after: Long?, before: Long?) =
        moved(tasks, id, TodoMove(after, before), { it.id }, { it.position }, { task, at -> task.copy(position = at) })

    @Test fun `moving puts a task between its neighbours and keeps the others`() {
        val tasks = (1L..4L).map { task(it, it - 1.0) }
        assertEquals(listOf(2L, 3L, 1L, 4L), move(tasks, 1, 3, null)?.map { it.id })
        assertEquals(2.5, move(tasks, 1, 3, null)?.first { it.id == 1L }?.position)
        assertEquals(listOf(1L, 4L, 2L, 3L), move(tasks, 4, null, 2)?.map { it.id })
        assertEquals(listOf(3L, 1L, 2L, 4L), move(tasks, 3, null, null)?.map { it.id })
        assertNull(move(tasks, 1, 99, null))
    }

    @Test fun `a full gap is spread out again`() {
        val moved = move(listOf(task(1, 0.0), task(2, 1e-12), task(3, 5.0)), 3, 1, null)
        assertEquals(listOf(1L, 3L, 2L), moved?.map { it.id })
        assertEquals(listOf(0.0, 1.0, 2.0), moved?.map { it.position })
    }

    @Test fun `chips toggle`() {
        val work = TodoCategory(3, "Werk")
        val site = TodoProject(9, 3, "Site")
        assertEquals(Selection(3), Selection().toggle(work))
        assertEquals(Selection(), Selection(3, 9).toggle(work))
        assertEquals(Selection(3, 9), Selection(3).toggle(site))
        assertEquals(Selection(3), Selection(3, 9).toggle(site))
    }

    @Test fun `a new task starts with the category of the filter`() {
        val data = TodoSnapshot(
            categories = listOf(TodoCategory(1, "Werk"), TodoCategory(2, "Automatisch", isSystem = true)),
            projects = listOf(TodoProject(5, 1, "Site"), TodoProject(6, 2, "Facturen")),
        )
        assertEquals(Selection(1, 5), preselection(TodoFilter.In(1, 5), data))
        assertEquals(Selection(1), preselection(TodoFilter.In(1, 6), data))
        assertEquals(Selection(), preselection(TodoFilter.In(2, 6), data))
        assertEquals(Selection(), preselection(TodoFilter.Flagged, data))
        assertEquals(TodoFilter.All, TodoFilter.In(7).valid(data))
        for (filter in listOf(TodoFilter.All, TodoFilter.Flagged, TodoFilter.In(1), TodoFilter.In(1, 5))) {
            assertEquals(filter, TodoFilter.decoded(filter.encoded()))
        }
    }

    @Test fun `the history is grouped per day in Amsterdam`() {
        val items = listOf("2026-11-18T09:00:00Z", "2026-11-17T23:30:00Z", "2026-11-17T08:00:00Z", "2026-11-10T08:00:00Z", "2025-12-31T08:00:00Z")
            .mapIndexed { at, moment -> task(at.toLong()) { copy(completedAt = moment) } }
        assertEquals(
            listOf("Vandaag" to 2, "Gisteren" to 1, "di 10 nov" to 1, "wo 31 dec 2025" to 1),
            historyDays(items, today).map { it.label to it.items.size },
        )
    }

    @Test fun `the pulse is smoothed`() = assertEquals(listOf(1.5f, 1f, 1.5f), movingAverage(listOf(0, 3, 0), 1))

    @Test fun `enter goes on with a list`() {
        fun typed(before: String) = continueList(before + "\n", before.length + 1)?.first
        assertEquals("- melk\n- ", typed("- melk"))
        assertEquals("x\n  9. a\n  10. ", typed("x\n  9. a"))
        assertEquals("- melk\n", typed("- melk\n- "))
        assertNull(typed("gewoon"))
    }

    @Test fun `long subtasks show a counter`() {
        assertNull(subtaskCounter(449))
        assertEquals("450/500", subtaskCounter(450))
    }

    @Test fun `automatic tasks link to their screen`() {
        assertEquals("/cashflow/invoices/12", sourceHref(TodoLink("cashflow", 12)))
        assertEquals("/minor/sprints/3", sourceHref(TodoLink("minor", 3)))
        assertNull(sourceHref(TodoLink("cashflow", 0)))
    }
}
