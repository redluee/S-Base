package nl.sbase.dashboard

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.Account
import nl.sbase.core.ui.Dates
import nl.sbase.dashboard.ui.DashboardScreen
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import nl.sbase.todo.TodoCategory
import nl.sbase.todo.TodoDocs
import nl.sbase.todo.TodoSnapshot
import nl.sbase.todo.TodoTask
import nl.sbase.workout.SessionItem
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.TemplateItem
import nl.sbase.workout.weekStart
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "nl-rNL-w412dp-h892dp-420dpi"

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PHONE)
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val server = FakeServer().apply { answer = { json("""{"error":"common.internal"}""", 500) } }
    private val everything = listOf(
        "todo", "finance", "workout", "lists", "photos", "movies", "cashflow", "recipes", "minor", "minecraft", "resume", "pulse", "lyric_quotes", "you",
    )
    private val today = Dates.today()
    private val monday = weekStart(today)
    private val visited = mutableListOf<String>()

    private val glances = Glances(
        todo = TodoGlance(9, 1, 2),
        workout = WorkoutGlance(
            week = List(7) { WeekDay(monday.plusDays(it.toLong()).toString(), if (it == 0 || it == 2) 1 else 0) },
            sports = listOf(SportDay(monday.plusDays(1).toString(), 1), SportDay(monday.plusDays(2).toString(), 1)).sortedBy { it.date },
            sportList = listOf(Sport(1, "Tennis", "tennis"), Sport(2, "Hardlopen", "run")), lastSportId = 1,
            templates = listOf(TemplateItem(1, "Borst en triceps", targetMuscleGroups = "Borst"), TemplateItem(2, "Rug en biceps", icon = "biceps")),
        ),
        finance = FinanceGlance(1_284_536, 42_310, List(30) { 1_240_000L + (it * 1_500) + if (it % 7 < 3) 9_000 else -6_000 }),
        cashflow = CashflowGlance(1875.5, 3, 1, 21_450.0, "near", List(12) { PaidMonth("2030-${it + 1}", listOf(900.0, 1800.0, 0.0, 2400.0, 1500.0, 2100.0)[it % 6]) }),
        lists = ListsGlance(
            6,
            listOf(
                ListGlance("a", "Verjaardagen", "wishlist", "coral", "gift", 12), ListGlance("b", "Inpakken vakantie", "checklist", "blue", "plane", 31),
                ListGlance("c", "Citaten", "collection", "violet", "book", 44), ListGlance("d", "Restaurants", "collection", "amber", "star", 9),
                ListGlance("e", "Klussen", "checklist", "green", "home", 5),
            ),
        ),
        movies = MoviesGlance(14, 23, listOf("De lange reis", "Nachttrein", "Zomer aan zee", "Het huis", "Sterren").mapIndexed { index, name -> Poster("tt$index", name) }),
        recipes = RecipesGlance(38, 12, 6, Suggestion(3, "Risotto met paddenstoelen", "Italiaans", 40)),
        minor = MinorGlance(SprintGlance(1, "Sprint 3: prototype", today.minusDays(9).toString(), today.plusDays(5).toString()), 0.64f, 5),
        minecraft = MinecraftGlance(listOf(ServerGlance("s", "Survival", true, 2), ServerGlance("c", "Creative"), ServerGlance("t", "Testwereld"))),
        resume = ResumeGlance(3, ResumeEntry(1, "Cv", today.minusDays(4).toString())),
        pulse = PulseGlance(5, 0, 61, 23, 1_150_000),
        photos = PhotosGlance(4821, 2, Moment("m", "Weekend aan zee", 64)),
    )
    private val categories = listOf(TodoCategory(1, "Huis", "coral", "home"), TodoCategory(2, "Werk", "blue", "briefcase"))
    private val tasks = listOf(
        TodoTask(1, "Verzekering opzeggen", 1, dueDate = today.minusDays(1).toString()), TodoTask(2, "Planten water geven", 1, dueDate = today.toString()),
        TodoTask(3, "Presentatie afmaken voor de bespreking van donderdag", 2, dueDate = today.toString(), flagged = true),
        TodoTask(4, "Cadeau uitzoeken", flagged = true), TodoTask(5, "Fiets naar de maker", 1, dueDate = today.plusDays(1).toString()),
        TodoTask(6, "Foto's ordenen"), TodoTask(7, "Kelder opruimen", 1),
    )

    @After fun stop() = server.close()

    private fun core(account: Account = Account(1, "tester", modules = everything), block: suspend (nl.sbase.core.store.Store) -> Unit) =
        testCore(server, account).also { core ->
            runBlocking {
                core.store.open(core.session.owner)
                block(core.store)
            }
        }

    private fun full(layout: DashboardLayout = DashboardLayout(), glances: Glances = this.glances) = core {
        it.put(DashboardDocs.glances, glances)
        it.put(DashboardDocs.layout, layout)
        it.put(TodoDocs.snapshot, TodoSnapshot(tasks, categories))
    }

    private fun open(core: nl.sbase.core.app.Core) {
        compose.show(core, { visited += it }) { DashboardScreen() }
        compose.waitUntil(10_000) { runBlocking { core.store.peek(DashboardDocs.glances) } != null }
        compose.waitForIdle()
    }

    private fun scrollOn() {
        compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.12f, durationMillis = 1_500) }
    }

    @Test fun phone() {
        open(full())
        compose.shot("phone-1")
        scrollOn()
        compose.shot("phone-2")
        scrollOn()
        compose.shot("phone-3")
        scrollOn()
        compose.shot("phone-4")
    }

    @Test fun `large tiles`() {
        open(full(DashboardLayout(sizes = everything.associateWith { "large" })))
        scrollOn()
        for (page in 1..8) {
            compose.shot("large-$page")
            scrollOn()
        }
    }

    @Test fun `wide and small`() {
        val half = everything.withIndex()
        open(full(DashboardLayout(sizes = half.associate { (index, id) -> id to if (index % 2 == 0) "wide" else "small" } + mapOf("todo" to "small", "workout" to "wide"))))
        for (page in 1..4) {
            compose.shot("mixed-$page")
            scrollOn()
        }
    }

    @Test fun `swapped sizes, hidden money and contracted tiles`() {
        val sizes = everything.withIndex().associate { (index, id) -> id to if (index % 2 == 0) "small" else "wide" }
        open(full(DashboardLayout(sizes = sizes + mapOf("todo" to "wide", "finance" to "small", "cashflow" to "wide"), collapsed = listOf("you", "lyric_quotes", "pulse"), chartOnly = listOf("finance", "cashflow"))))
        for (page in 1..4) {
            compose.shot("other-$page")
            scrollOn()
        }
    }

    @Test @Config(qualifiers = "nl-rNL-w1280dp-h800dp-land-mdpi") fun tablet() {
        open(full())
        compose.shot("tablet-1")
        scrollOn()
        compose.shot("tablet-2")
    }

    @Test @Config(qualifiers = "nl-rNL-w892dp-h412dp-land-420dpi") fun landscape() {
        open(full())
        compose.shot("landscape")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.3f) fun `large letters`() {
        open(full())
        compose.shot("letters-1")
        scrollOn()
        compose.shot("letters-2")
    }

    @Test fun `running workout and an account without data`() {
        val running = SessionItem(5, 1, "Borst en triceps", startedAt = java.time.Instant.now().minusSeconds(1_500).toString(), completedSetsCount = 6, totalSetsCount = 14)
        open(full(glances = Glances(workout = WorkoutGlance(active = running), finance = FinanceGlance(), lists = ListsGlance(), movies = MoviesGlance(), photos = PhotosGlance(), resume = ResumeGlance(), minor = MinorGlance(), minecraft = MinecraftGlance())))
        compose.shot("empty-1")
        scrollOn()
        compose.shot("empty-2")
    }

    @Test fun `nothing on the phone yet`() {
        open(core { }.also { core -> runBlocking { core.store.put(DashboardDocs.glances, Glances()) } })
        compose.waitUntil(10_000) { compose.onAllNodesWithTextCount("Get Shit Done") > 0 }
        compose.shot("first-time")
    }

    @Test fun search() {
        open(full())
        compose.onNodeWithContentDescription("Zoeken en openen").performClick()
        compose.waitForIdle()
        compose.sheetShot("search")
        compose.onNodeWithContentDescription("Waar wil je naartoe?").performTextInput("nieuw")
        compose.sheetShot("search-query")
        compose.onNodeWithText("Nieuwe factuur").performClick()
        compose.waitForIdle()
        assertEquals(listOf("/cashflow/invoices/new"), visited)
    }

    @Test fun cover() {
        open(full())
        compose.onNodeWithContentDescription("Omslag aanpassen").performClick()
        compose.waitForIdle()
        compose.sheetShot("cover")
        compose.onNodeWithContentDescription("Vervaging").performSemanticsAction(SemanticsActions.SetProgress) { it(12f) }
        compose.onNodeWithText("12px").assertExists()
        compose.onNodeWithText("Geen").performClick()
        compose.onNodeWithText("Vervaging").assertDoesNotExist()
        compose.sheetShot("cover-none")
        compose.onNodeWithText("Herstel standaard").performClick()
        compose.onNodeWithText("0px").assertExists()
    }

    @Test fun `without a photo`() {
        val core = full()
        val covers = CoverStore(core)
        covers.save(covers.cover.copy(photo = CoverPhoto.None))
        try {
            open(core)
            compose.shot("no-cover")
        } finally {
            covers.reset()
        }
    }

    @Test fun `a hold on a tile starts arranging, and sizes are saved`() {
        val core = full()
        open(core)
        compose.onNodeWithText("Finance", substring = true, ignoreCase = true).performScrollTo().performTouchInput { longClick() }
        compose.waitForIdle()
        compose.shot("arranging")
        compose.onNodeWithContentDescription("Finance kleiner maken", ignoreCase = true).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { core.store.pending.value.any { "small" in it.change.body.toString() } }
        compose.onNodeWithText("Standaardindeling").performClick()
        compose.onNodeWithText("Klaar").performClick()
        compose.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == DashboardDocs.LAYOUT_SAVE } }
        assertEquals(emptyList<String>(), visited)
    }

    @Test fun `a tile is dragged to another place`() {
        val core = full()
        open(core)
        compose.onNodeWithText("Finance", ignoreCase = true).performTouchInput {
            down(center)
            advanceEventTime(700)
            repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(0f, -60f), 20) }
        }
        compose.mainClock.advanceTimeBy(400)
        compose.shot("dragging")
        compose.onNodeWithText("Finance", ignoreCase = true).performTouchInput { up() }
        compose.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == DashboardDocs.LAYOUT_SAVE } }
        assertEquals(listOf("finance", "todo"), runBlocking { core.store.peek(DashboardDocs.layout) }!!.order.take(2))
        assertEquals(emptyList<String>(), visited)
    }

    @Test fun `a task is completed in place`() {
        val core = full()
        open(core)
        compose.onNodeWithContentDescription("Planten water geven afvinken").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == "task.complete" } }
        // It stays in sight, so it can be taken back.
        compose.onNodeWithContentDescription("Planten water geven weer openzetten").assertExists()
        compose.shot("completed")
        compose.onNodeWithContentDescription("Planten water geven weer openzetten").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Planten water geven afvinken").assertExists()
        assertEquals(tasks.size, runBlocking { core.store.peek(TodoDocs.snapshot) }!!.tasks.size)
    }

    @Test fun `the account menu opens settings`() {
        open(full())
        compose.onNodeWithContentDescription("Accountmenu van tester").performClick()
        compose.waitForIdle()
        compose.sheetShot("account")
        compose.onNodeWithText("Instellingen").performClick()
        assertEquals(listOf("/settings"), visited)
    }

    @Test fun `the account menu names the administrator behind it`() {
        open(core(Account(1, "tester", modules = everything, isImpersonated = true, impersonatedBy = "beheer")) { it.put(DashboardDocs.glances, glances) })
        compose.onNodeWithContentDescription("Accountmenu van tester").performClick()
        compose.onNodeWithText("door beheer").assertExists()
        compose.sheetShot("account-impersonated")
    }

    @Test fun `a tile opens its module`() {
        open(full())
        compose.onNodeWithText("Lijstjes").performScrollTo().performClick()
        assertEquals(listOf("/lists"), visited)
    }

    @Test fun `money can be hidden`() {
        val core = full()
        open(core)
        compose.onNodeWithContentDescription("Weergave van Finance").performClick()
        compose.waitForIdle()
        compose.sheetShot("visibility")
        compose.onNodeWithText("Alleen de grafiek").performClick()
        compose.waitUntil(5_000) { core.store.pending.value.any { "chartOnly\":[\"finance" in it.change.body.toString() } }
    }

    @Test fun `the tiles come in one after another`() {
        compose.mainClock.autoAdvance = false
        compose.show(full(), { visited += it }) { DashboardScreen() }
        for (step in 1..60) {
            compose.mainClock.advanceTimeByFrame()
            Thread.sleep(10)
            if (compose.onAllNodesWithTextCount("Finance") > 0) break
        }
        for (frame in 1..5) {
            compose.mainClock.advanceTimeBy(160)
            compose.onRoot().captureRoboImage(nl.sbase.testkit.shotPath("entrance-$frame"))
        }
    }

    @Test fun `one tap logs the last sport for today`() {
        val core = full()
        open(core)
        compose.onNodeWithContentDescription("Tennis vandaag bijhouden").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == "sport.log" } }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Tennis vandaag bijgehouden, aanpassen").assertExists()
    }
}
