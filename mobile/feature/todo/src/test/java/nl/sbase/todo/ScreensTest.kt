package nl.sbase.todo

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.core.ui.Dates
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val server = FakeServer().apply { answer = { json("""{"error":"common.internal"}""", 500) } }
    private val core: Core by lazy { testCore(server) }
    private val day = Dates.today()

    private fun ago(days: Long, hours: Long = 0) = Instant.now().minus(days * 24 + hours, ChronoUnit.HOURS).toString()

    private val categories = listOf(
        TodoCategory(1, "Werk", "sky", "briefcase", 0), TodoCategory(2, "Huis", "orange", "home", 1),
        TodoCategory(3, "Studie", "violet", "graduation", 2), TodoCategory(4, "Automatisch", "slate", "zap", 3, isSystem = true),
    )
    private val data = TodoSnapshot(
        tasks = listOf(
            TodoTask(
                1, "Presentatie voorbereiden voor het kwartaaloverleg", 1, 1, day.toString(), true,
                "Kort houden:\n\n- **cijfers** van Q4\n- planning\n- vragen", 1.0, ago(3), ago(1),
                subtasks = listOf(
                    TodoSubtask(1, 1, "Cijfers ophalen", true, 0.0), TodoSubtask(2, 1, "Slides maken met de nieuwe huisstijl en genoeg ruimte voor vragen", false, 1.0),
                    TodoSubtask(3, 1, "Oefenen", false, 2.0),
                ),
            ),
            TodoTask(2, "Band plakken", 2, null, day.minusDays(3).toString(), position = 2.0, createdAt = ago(5), lastEditedAt = ago(5)),
            TodoTask(3, "Tandarts bellen", position = 3.0, createdAt = ago(2), lastEditedAt = ago(2)),
            TodoTask(4, "Hoofdstuk 4 lezen", 3, null, day.plusDays(1).toString(), notes = "Vanaf bladzijde 80", position = 4.0, createdAt = ago(2), lastEditedAt = ago(2)),
            TodoTask(5, "Factuur 2026-014 versturen", 4, 3, day.plusDays(4).toString(), position = 5.0, createdAt = ago(2), lastEditedAt = ago(2), link = TodoLink("cashflow", 14)),
            TodoTask(6, "Zolder opruimen", 2, 2, position = 6.0, createdAt = ago(70), lastEditedAt = ago(70)),
        ),
        categories = categories,
        projects = listOf(
            TodoProject(1, 1, "Klant Noord"), TodoProject(4, 1, "Intern", 1), TodoProject(2, 2, "Zolder"), TodoProject(3, 4, "Facturen", source = "cashflow"),
        ),
        completedCount = 148,
        recentCompleted = listOf(TodoTask(20, "Boodschappen doen", 2, completedAt = ago(0, 2)), TodoTask(21, "Mail beantwoorden", 1, completedAt = ago(1))),
    )
    private val history = TodoHistoryPage(
        listOf("Boodschappen doen" to 0L, "Mail beantwoorden" to 0L, "Offerte nakijken" to 1L, "Fiets ophalen bij de fietsenmaker" to 1L, "Verslag inleveren" to 9L)
            .mapIndexed { at, (title, days) ->
                val category = categories[at % 3]
                TodoTask(
                    100L + at, title, category.id, notes = if (at == 0) "Ook **brood** halen" else "", completedAt = ago(days),
                    subtasks = if (at == 0) listOf(TodoSubtask(50, 100, "Melk", true), TodoSubtask(51, 100, "Koffie")) else emptyList(),
                    categoryName = category.name, categoryColor = category.color,
                )
            },
    )
    private val pulse = (0..364).map { TodoPulsePoint(day.minusDays(364L - it).toString(), (it * 7919 % 11) * (if (it % 90 > 50) 1 else 0) / 2 + it % 2) }

    private fun screen(value: TodoSnapshot = data, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = true
        compose.show(core) {
            // The store is open now; the documents are there before the first frame that reads them.
            runBlocking {
                if (core.store.peek(TodoDocs.snapshot) == null) {
                    core.store.put(TodoDocs.snapshot, value)
                    core.store.put(TodoDocs.history(), history)
                    core.store.put(TodoDocs.pulse(), pulse)
                }
            }
            content()
        }
        // The documents come from another thread, so an idle screen can still be an empty one.
        val names = value.tasks.map { it.title } + history.items.map { it.title } + value.categories.map { it.name }
        if (value.tasks.isNotEmpty()) compose.waitUntil(5_000) {
            names.any { name ->
                compose.onAllNodes(hasText(name, substring = true) or hasContentDescription(name, substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
        }
        compose.waitForIdle()
    }

    private fun tasks() = runBlocking { core.store.peek(TodoDocs.snapshot)!!.tasks }

    @After fun stop() = server.close()

    @Test fun list() {
        screen { TodoScreen() }
        compose.shot("list")
        compose.onAllNodesWithText("Werk")[0].performClick()
        compose.shot("list-filter")
    }

    @Test fun empty() {
        screen(data.copy(tasks = emptyList())) { TodoScreen() }
        compose.shot("empty")
    }

    @Test fun card() {
        screen { TodoScreen(openTask = 1) }
        compose.shot("card")
        compose.onNodeWithText("+ Subtaak", substring = true).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasContentDescription("Nieuwe subtaak") and hasText("")).performTextInput("Zaal boeken\nKoffie regelen")
        compose.waitUntil(5_000) { tasks().first().subtasks.size == 5 }
        compose.shot("card-subtasks")
    }

    @Test fun linkedCard() {
        screen { TodoScreen(openTask = 5) }
        compose.shot("card-linked")
    }

    @Test fun opensFromItsRow() {
        screen { TodoScreen() }
        compose.onNodeWithText("Tandarts bellen").performClick()
        compose.waitForIdle()
        compose.shot("card-small")
        compose.onNodeWithContentDescription("Sluiten").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Tandarts bellen").assertIsDisplayed()
    }

    @Test fun completesWithUndo() {
        screen { TodoScreen() }
        compose.onNodeWithText("Tandarts bellen").performTouchInput { swipeRight() }
        compose.waitUntil(5_000) { tasks().size == 5 }
        compose.shot("completed")
        compose.onNodeWithContentDescription("Ongedaan maken", substring = true, ignoreCase = true).performClick()
        compose.waitUntil(5_000) { tasks().size == 6 }
        compose.mainClock.advanceTimeBy(1_500)
        compose.shot("taken-back")
    }

    @Test fun reordersWithALongPress() {
        screen { TodoScreen() }
        compose.onNodeWithText("Tandarts bellen").performTouchInput {
            down(center)
            advanceEventTime(700)
            moveBy(androidx.compose.ui.geometry.Offset(0f, -40f))
        }
        compose.shot("lifted")
        repeat(12) { compose.onNodeWithText("Tandarts bellen").performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, -12f)) } }
        compose.onNodeWithText("Tandarts bellen").performTouchInput { up() }
        compose.waitUntil(5_000) { tasks().map { it.id }.take(3) == listOf(1L, 3L, 2L) }
    }

    @Test fun deletesWithUndo() {
        screen { TodoScreen() }
        compose.onNodeWithText("Tandarts bellen").performTouchInput { swipeLeft() }
        compose.waitUntil(5_000) { tasks().size == 5 }
        compose.onNodeWithContentDescription("Ongedaan maken", substring = true).performClick()
        compose.waitUntil(5_000) { tasks().size == 6 }
    }

    @Test fun completesFromTheCard() {
        screen { TodoScreen(openTask = 1) }
        compose.onAllNodesWithContentDescription("Presentatie", substring = true).onLast()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitUntil(5_000) { tasks().size == 5 }
        compose.onNodeWithContentDescription("Ongedaan maken", substring = true).assertIsDisplayed()
    }

    @Test fun editsSaveThemselves() {
        screen { TodoScreen(openTask = 3) }
        compose.onNodeWithContentDescription("Titel").performTextInput(" morgen")
        compose.onNodeWithText("Huis").performClick()
        compose.onNodeWithText("Kies datum").performClick()
        compose.shot("card-date")
        compose.onNodeWithText("Morgen").performClick()
        compose.waitUntil(5_000) {
            tasks().first { it.id == 3L }.let { it.title == "Tandarts bellen morgen" && it.categoryId == 2L && it.dueDate == day.plusDays(1).toString() }
        }
    }

    @Test fun putsBackFromTheHistory() {
        screen { HistoryScreen() }
        compose.onNodeWithText("Offerte nakijken").performTouchInput { swipeRight() }
        compose.waitUntil(5_000) { tasks().firstOrNull()?.title == "Offerte nakijken" }
    }

    @Test fun quickAdd() {
        screen { TodoScreen(add = true, text = "Kaartjes kopen") }
        compose.shot("quick-add")
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Kaartjes kopen").performImeAction()
        compose.waitUntil(5_000) { tasks().size == 7 }
        assertEquals("Kaartjes kopen", tasks().first().title)
        frames("quick-add-flies", 260)
        compose.mainClock.advanceTimeBy(1_500)
        compose.shot("quick-add-next")
    }

    @Test fun history() {
        screen { HistoryScreen() }
        compose.onNodeWithText("Boodschappen doen").performClick()
        compose.shot("history")
    }

    @Test fun categories() {
        screen { TodoScreen(manage = Managing.List) }
        compose.shot("categories")
    }

    @Test fun category() {
        screen { TodoScreen(manage = Managing.Edit(1)) }
        compose.shot("category")
    }

    @Test fun newCategory() {
        screen { TodoScreen(manage = Managing.New) }
        compose.shot("category-new")
    }

    /** Pictures at [moments] milliseconds from now. */
    private fun frames(name: String, vararg moments: Long) {
        var now = 0L
        for (moment in moments) {
            compose.mainClock.advanceTimeBy(moment - now)
            now = moment
            compose.shot("$name-$moment")
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    @Test fun completionInSteps() {
        screen { TodoScreen() }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Voltooi Tandarts bellen").performClick()
        frames("completes", 60, 240, 480, 640, 800)
        compose.waitUntil(5_000) { tasks().size == 5 }
    }

    @Test fun cardInSteps() {
        screen { TodoScreen() }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Band plakken").performClick()
        frames("opens", 48, 96, 192, 480)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Sluiten").performClick()
        frames("closes", 120, 260)
        compose.onNodeWithText("Band plakken").assertIsDisplayed()
    }

    @Test fun selectsSubtasks() {
        screen { TodoScreen(openTask = 1) }
        compose.onNodeWithText("Selecteer").performClick()
        compose.onNodeWithText("Oefenen").performClick()
        compose.onNodeWithText("1 geselecteerd").assertIsDisplayed()
        compose.shot("card-select")
    }

    @Test fun editsACategory() {
        screen { TodoScreen() }
        compose.onNodeWithContentDescription("Categorieën beheren").performClick()
        compose.onAllNodesWithText("Huis", useUnmergedTree = true).onLast().assertIsDisplayed()
        compose.onNodeWithText("2 open · 1 project").performClick()
        compose.onNodeWithContentDescription("Roze").performClick()
        compose.waitUntil(5_000) { runBlocking { core.store.peek(TodoDocs.snapshot)!!.categories.first { it.id == 2L }.color } == "pink" }
        compose.onNodeWithContentDescription("Terug naar categorieën").performClick()
        compose.onNodeWithText("Nieuwe categorie").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "nl-rNL-w360dp-h640dp-xhdpi")
    fun small() {
        screen { TodoScreen() }
        compose.shot("small-list")
        compose.onNodeWithText("Presentatie", substring = true).performClick()
        compose.shot("small-card")
        assertTrue(tasks().isNotEmpty())
    }

    @Test
    @Config(qualifiers = "nl-rNL-w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallWithLargeText() {
        screen { TodoScreen() }
        compose.shot("large-list")
        compose.onNodeWithText("Presentatie", substring = true).performClick()
        compose.shot("large-card")
        assertTrue(tasks().isNotEmpty())
    }
}
