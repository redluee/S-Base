package nl.sbase.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.Sb
import nl.sbase.lists.ui.AddRequest
import nl.sbase.lists.ui.GroupsEditor
import nl.sbase.lists.ui.Here
import nl.sbase.lists.ui.ItemCard
import nl.sbase.lists.ui.KindCards
import nl.sbase.lists.ui.ListLook
import nl.sbase.lists.ui.ListsScreen
import nl.sbase.lists.ui.ListsUi
import nl.sbase.lists.ui.LocalHere
import nl.sbase.lists.ui.QuickAdd
import nl.sbase.lists.ui.RunForm
import nl.sbase.lists.ui.RunHistory
import nl.sbase.lists.ui.ShareChoice
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val server = FakeServer()
    private lateinit var core: Core
    private val data = Sample.data

    @Before fun start() {
        server.answer = { json("{}", 503) }
        core = testCore(server)
        runBlocking {
            core.store.open(core.session.owner)
            core.store.put(ListsDocs.snapshot, data)
        }
    }

    @After fun stop() = server.close()

    private fun page(list: String?, name: String, act: () -> Unit = {}) {
        rule.show(core) { ListsScreen(list) }
        rule.waitUntil(5_000) { rule.onAllNodesWithText(data.lists.firstOrNull { it.id == list }?.name ?: "Lijstjes").fetchSemanticsNodes().isNotEmpty() }
        act()
        rule.shot("lists-$name")
    }

    /** The content of a sheet on its own; a window on top cannot be photographed together with the page. */
    private fun sheet(name: String, act: () -> Unit = {}, side: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
        rule.show(core) {
            val here = remember { Here(ListsIndex(data), ListsActions(core, Notices()), ListsUi(), Dates.today()) }
            CompositionLocalProvider(LocalHere provides here) {
                Column(
                    Modifier.fillMaxWidth().background(Sb.colors.surface).verticalScroll(rememberScrollState()).padding(horizontal = side, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { content() }
            }
        }
        act()
        rule.shot("lists-$name")
    }

    private fun list(id: String) = data.lists.first { it.id == id }

    @Test fun wall() = page(null, "wall")
    @Test fun empty() {
        runBlocking { core.store.put(ListsDocs.snapshot, ListsSnapshot()) }
        page(null, "empty")
    }
    @Test fun wishlist() = page("wish", "wishlist")
    @Test fun checklist() = page("check", "checklist")
    @Test fun checklistEdit() = page("check", "checklist-edit") { rule.onNodeWithContentDescription("Lijst bewerken").performClick() }
    @Test fun plain() = page("plain", "plain")
    @Test fun stages() = page("stages", "stages")
    @Test fun links() = page("links", "links")
    @Test fun quotes() = page("quotes", "quotes")
    @Test fun reader() = page("quotes", "reader") {
        rule.onNodeWithText("Wie een tuin heeft", substring = true).performClick()
        rule.waitForIdle()
    }
    @Test fun search() = page(null, "search") {
        rule.onNodeWithContentDescription("Zoeken in alle lijstjes").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("lamp")
    }
    @Test @Config(qualifiers = "nl-rNL-w1100dp-h800dp-240dpi") fun tablet() = page(null, "wall-tablet")
    @Test @Config(qualifiers = "nl-rNL-w360dp-h640dp-420dpi", fontScale = 1.5f) fun small() = page("check", "checklist-small")
    @Test @Config(qualifiers = "nl-rNL-w360dp-h640dp-420dpi", fontScale = 1.5f) fun smallWish() = page("wish", "wishlist-small")

    @Test @Config(qualifiers = "nl-rNL-w412dp-h1500dp-420dpi") fun itemTall() = sheet("item-options", side = 0.dp) { ItemCard(data.items.first { it.id == "w1" }, list("wish")) }
    @Test fun newList() {
        rule.show(core) { ListsScreen() }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Klusjes").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Nieuw lijstje").performClick()
        rule.onNodeWithText("Verzameling").performClick()
        rule.onNode(hasSetTextAction()).performTextInput("Films")
        rule.waitForIdle()
        rule.onAllNodes(isRoot()).onLast().captureRoboImage(nl.sbase.testkit.shotPath("lists-new"))
        rule.onNodeWithText("Maak lijstje").performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("0 open, 0 klaar").fetchSemanticsNodes().isNotEmpty() }
    }
    @Test fun itemSheet() = sheet("item", side = 0.dp) { ItemCard(data.items.first { it.id == "w1" }, list("wish")) }
    @Test fun bookSheet() = sheet("item-book", side = 0.dp) { ItemCard(data.items.first { it.id == "s1" }, list("stages")) }
    @Test fun linkSheet() = sheet("item-link", side = 0.dp) { ItemCard(data.items.first { it.id == "l1" }, list("links")) }
    @Test fun quickAdd() = sheet("quickadd") { QuickAdd(list("wish"), AddRequest("wish", "g1"), "Broodrooster https://winkel.nl/x €45") }
    @Test fun paste() = sheet("quickadd-paste", { rule.onNode(hasSetTextAction()).performTextInput((1..8).joinToString("\n") { "Regel $it" }) }) {
        QuickAdd(list("stages"), AddRequest("stages"))
    }
    @Test fun groups() = sheet("groups") { GroupsEditor(list("check")) }
    @Test fun history() = sheet("history", { rule.onNodeWithText("Week 8").performClick() }) { RunHistory(ListsIndex(data).finishedRuns("check"), Sb.colors.accent) }
    @Test fun share() = sheet("share") { ShareChoice("Mooie lamp https://winkel.nl/p/lamp", {}, {}) }
    @Test fun kinds() = sheet("kinds") { KindCards(ListLook.color("teal")) {} }

    @Test fun run() = sheet("run") { RunForm(list("check"), ListsIndex(data).openRun("check")) {} }
    @Test fun `a page with what is done`() = page("plain", "plain-open") { rule.onNodeWithText("KLAAR (", substring = true).performClick() }
    @Test fun `a wish list with what was received`() = page("wish", "wishlist-open") {
        rule.onNodeWithText("Gekregen").performScrollTo().performClick()
        rule.waitForIdle()
    }
    @Test @Config(qualifiers = "nl-rNL-w360dp-h640dp-420dpi", fontScale = 1.3f) fun smallWall() = page(null, "wall-small")
    @Test @Config(qualifiers = "nl-rNL-w360dp-h640dp-420dpi", fontScale = 1.3f) fun smallPlain() = page("plain", "plain-small")

    /** Photos of an animation, each so many milliseconds after the one before. */
    private fun frames(name: String, vararg steps: Long) = steps.fold(0L) { before, at ->
        rule.mainClock.advanceTimeBy(at - before)
        rule.shot("lists-$name-$at")
        at
    }

    private fun held(list: String?, ready: String) {
        rule.show(core) { ListsScreen(list) }
        rule.waitUntil(5_000) { rule.onAllNodesWithText(ready).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_000)
        rule.mainClock.autoAdvance = false
    }

    @Test fun `a page grows out of its tile`() {
        held(null, "Klusjes")
        rule.onNodeWithText("Klusjes").performClick()
        frames("opens", 60, 160, 300, 520)
    }

    @Test fun `a finished row leaves in steps`() {
        held("plain", "Lamp ophangen")
        rule.onNodeWithContentDescription("Rond Lamp ophangen af").performClick()
        frames("leaves", 160, 360, 560, 760, 1_300)
    }

    @Test fun `an item grows out of its row`() {
        held("plain", "Lamp ophangen")
        rule.onNodeWithText("Lamp ophangen").performClick()
        frames("item-opens", 80, 200, 600)
    }

    @Test fun `the last check of a round is celebrated`() {
        held("check", "Ochtend")
        rule.onNodeWithContentDescription("Rond Vaatwasser uitruimen en de keuken opruimen af").performClick()
        rule.waitUntil(5_000) {
            rule.mainClock.advanceTimeByFrame()
            rule.onAllNodesWithText("Alles afgevinkt").fetchSemanticsNodes().isNotEmpty()
        }
        frames("celebrates", 100, 300, 700)
    }

    @Test fun checkSheet() = sheet("item-check", side = 0.dp) { ItemCard(data.items.first { it.id == "h3" }, list("check")) }

    @Test fun `deleting from the card takes the item away`() {
        page("plain", "plain-before")
        rule.onNodeWithText("Lamp ophangen").performClick()
        rule.onNodeWithText("Verwijderen").performScrollTo().performClick()
        rule.waitUntil(5_000) { lists().item("p1") == null }
    }

    @Test fun `a tile opens its list and ticking a row finishes it`() {
        rule.show(core) { ListsScreen() }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Klusjes").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Klusjes").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Rond Lamp ophangen af").performClick()
        rule.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == "items.put" } }
        val item = runBlocking { core.store.peek(ListsDocs.snapshot)!!.items.first { it.id == "p1" } }
        assertEquals(Status.DONE, item.status)
        rule.shot("lists-plain-done")
    }

    private fun drag(from: String, to: String) {
        val target = rule.onNodeWithText(to).fetchSemanticsNode().boundsInRoot
        val start = rule.onNodeWithText(from).fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText(from).performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(Offset(0f, 1f))
            val way = Offset(target.center.x - start.center.x, target.center.y + 12f - start.center.y)
            repeat(20) { moveBy(way / 20f, 30) }
            advanceEventTime(300)
            up()
        }
        rule.waitForIdle()
    }

    private fun lists() = runBlocking { ListsIndex(core.store.peek(ListsDocs.snapshot)!!) }

    @Test fun `holding a wish moves it`() {
        page("wish", "drag")
        drag("Leeslamp voor naast de bank", "Tent voor twee personen")
        rule.waitUntil(5_000) { core.store.pending.value.isNotEmpty() }
        assertEquals(listOf("w2", "w1", "w3"), lists().itemsOf("wish").filter { !it.isDone }.map { it.id })
    }

    @Test fun `holding a row moves it to another group`() {
        page("plain", "drag")
        drag("Lamp ophangen", "Dozen uitzoeken")
        rule.waitUntil(5_000) { core.store.pending.value.isNotEmpty() }
        assertEquals("p", lists().item("p1")!!.groupId)
    }

    @Test fun `holding a tile moves the list`() {
        page(null, "drag")
        drag("Verjaardagen", "Mooie zinnen")
        rule.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == "lists.put" } }
        assertEquals(true, lists().lists.first().id != "wish")
    }

    @Test fun `shared text asks for a list`() {
        rule.show(core) { ListsScreen(share = "https://winkel.nl/p/lamp") }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Toevoegen aan een lijstje").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("Om te lezen op internet").onLast().performClick()
        rule.waitUntil(5_000) { core.store.pending.value.any { it.change.kind == "items.preview" } }
        val added = runBlocking { core.store.peek(ListsDocs.snapshot)!!.items.last { it.listId == "links" } }
        assertEquals("https://winkel.nl/p/lamp", added.url)
        rule.onAllNodesWithText("Om te lezen op internet").onFirst().assertIsDisplayed()
    }
}
