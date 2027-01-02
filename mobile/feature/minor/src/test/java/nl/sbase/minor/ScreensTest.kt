package nl.sbase.minor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import nl.sbase.core.ui.ThemeChoice
import nl.sbase.core.ui.Look
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.minor.present.PresentationScreen
import nl.sbase.minor.present.SlideEditor
import nl.sbase.minor.ui.DashboardScreen
import nl.sbase.minor.ui.ExportScreen
import nl.sbase.minor.ui.PeerHelpScreen
import nl.sbase.minor.ui.SettingsScreen
import nl.sbase.minor.ui.SprintScreen
import nl.sbase.minor.ui.SprintsScreen
import nl.sbase.minor.ui.StoriesScreen
import nl.sbase.minor.ui.Themed
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertEquals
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
    private val went = mutableListOf<String>()

    @After fun stop() = server.close()

    private fun show(filled: Boolean = true, ready: String? = null, content: @Composable () -> Unit) {
        runBlocking {
            core.store.open(core.session.owner)
            core.store.put(MinorDocs.sprints, if (filled) Sample.sprints else emptyList())
            if (filled) for ((id, sprint) in Sample.details) core.store.put(MinorDocs.sprint(id), sprint)
            core.store.put(MinorDocs.stories, if (filled) Sample.stories else emptyList())
            core.store.put(MinorDocs.vacations, if (filled) Sample.vacations else emptyList())
            core.store.put(MinorDocs.types, if (filled) Sample.types else DEFAULT_STORY_TYPES)
            core.store.put(MinorDocs.peerHelp, if (filled) Sample.peerHelp else emptyList())
            core.store.put(MinorDocs.settings, if (filled) Sample.settings else Settings())
        }
        // As MinorFeature puts every page in it.
        compose.show(core, { went += it }) { Themed { content() } }
        if (ready != null) sees(ready)
        compose.waitForIdle()
    }

    private fun sees(text: String) = compose.waitUntil(20_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) = compose.onAllNodesWithText(text).onFirst().performClick().also { compose.waitForIdle() }
    private fun press(name: String) = compose.onNodeWithContentDescription(name).performClick().also { compose.waitForIdle() }
    private fun reach(what: SemanticsMatcher) = compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(what).also { compose.waitForIdle() }
    private fun full(id: Long) = runBlocking { core.store.peek(MinorDocs.sprint(id))!! }

    @Test fun dashboard() {
        show(ready = "Leeruitkomsten") { DashboardScreen() }
        compose.shot("dashboard")
        tap("Sprintplanning openen")
        assertEquals(listOf("/minor/sprints/${pickActiveSprint(Sample.sprints)!!.id}"), went)
    }

    @Test @Config(qualifiers = "nl-rNL-w412dp-h1900dp-420dpi") fun `dashboard whole`() {
        show(ready = "Leeruitkomsten") { DashboardScreen() }
        compose.shot("dashboard-whole")
    }

    @Test fun `dashboard without sprints`() {
        show(filled = false, ready = "Geen actieve") { DashboardScreen() }
        compose.shot("dashboard-empty")
        tap("Nieuwe Sprint")
        compose.shot("sprint-form")
        tap("Opslaan")
        compose.waitUntil { runBlocking { core.store.peek(MinorDocs.sprints)!! }.size == 1 }
    }

    @Test fun sprints() {
        show(ready = "Sprint 2") { SprintsScreen() }
        compose.shot("sprints")
        press("Sprint Importeren")
        compose.onNode(hasSetTextAction()).performTextInput(pretty(sprintJson(Sample.details.getValue(1))))
        compose.shot("sprint-import")
    }

    @Test fun planning() {
        show(ready = "Chatbot") { SprintScreen(2) }
        compose.shot("sprint-planning")
        tap(Sample.chat.title)
        compose.shot("story-view")
        compose.onNodeWithText("Ook bij een wijziging", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.waitUntil { !full(2).stories[0].criteria[2].isCompleted }
        compose.onNodeWithText("Story Bewerken").performScrollTo().performClick()
        compose.waitForIdle()
        compose.shot("story-edit")
    }

    @Test @Config(qualifiers = "nl-rNL-w412dp-h2400dp-420dpi") fun `story form whole`() {
        show(ready = "Chatbot") { SprintScreen(2) }
        tap("Nieuwe Story")
        compose.shot("story-new-whole")
        compose.onNode(hasSetTextAction() and hasContentDescription("Titel")).performTextInput("Nieuwe functie")
        compose.onNodeWithText("Story Aanmaken").performScrollTo().performClick()
        compose.waitForIdle()
        compose.waitUntil { full(2).stories.last().title == "Nieuwe functie" }
        assertEquals("US 4.0", full(2).stories.last().storyNumber)
    }

    @Test fun feedback() {
        show(ready = "Chatbot") { SprintScreen(2) }
        tap("2. Feedback")
        compose.shot("sprint-feedback")
        compose.onNodeWithContentDescription("Toevoegen").performScrollTo().performClick()
        compose.waitForIdle()
        compose.shot("feedback-form")
    }

    @Test fun evaluation() {
        show(ready = "Chatbot") { SprintScreen(2) }
        tap("3. Zelfevaluatie & Beoordeling")
        compose.shot("sprint-evaluation")
        press("Automatisch invullen")
        compose.waitUntil { full(2).selfEvaluations[2].argumentation!!.startsWith("In uitvoering") }
    }

    @Test fun reflection() {
        show(ready = "Chatbot") { SprintScreen(2) }
        tap("4. Reflectie")
        compose.shot("sprint-reflection")
    }

    @Test fun stories() {
        show(ready = "Volledig overzicht") { StoriesScreen() }
        compose.shot("stories")
        reach(hasText("Chatbot", substring = true))
        compose.onAllNodesWithText("Criteria").onFirst().performClick()
        compose.waitForIdle()
        compose.shot("stories-open")
    }

    @Test fun help() {
        show(ready = "Klasgenoot A") { PeerHelpScreen() }
        compose.shot("peer-help")
        compose.onAllNodesWithContentDescription("Bewerken").onFirst().performScrollTo().performClick()
        sees("2: Sprint 2")
        compose.shot("peer-help-form")
    }

    @Test @Config(qualifiers = "nl-rNL-w412dp-h1500dp-420dpi") fun settings() {
        show(ready = "Herfstvakantie") { SettingsScreen() }
        compose.shot("settings")
        compose.onAllNodesWithContentDescription("Story type en kwaliteitscriteria bewerken")[1].performScrollTo().performClick()
        compose.waitForIdle()
        compose.shot("type-form")
    }

    @Test fun vacation() {
        show(ready = "Herfstvakantie") { SettingsScreen() }
        compose.onAllNodesWithContentDescription("Bewerken").onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        compose.shot("vacation-form")
    }

    @Test fun export() {
        show(ready = "Genereer met") { ExportScreen() }
        compose.shot("export")
        reach(hasText("Download Excel"))
        tap("Download Excel")
        compose.shot("export-issues")
        compose.onNodeWithText("Negeren en downloaden").performClick()
        compose.waitUntil(20_000) { compose.onAllNodesWithText("Bestand klaar").fetchSemanticsNodes().isNotEmpty() }
        compose.shot("export-ready")
    }

    @Test fun presentation() {
        compose.mainClock.autoAdvance = false
        show { PresentationScreen(2) }
        repeat(40) { Thread.sleep(20); compose.mainClock.advanceTimeBy(100) }
        compose.shot("present-intro")
        compose.onNodeWithText("Start Presentatie").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.shot("present-demo")
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(6000)
        compose.shot("present-bullets")
    }

    @Test fun `presentation windows`() {
        show { PresentationScreen(2) }
        sees("Start Presentatie")
        press("Klik voor overzicht")
        compose.shot("present-overview")
        tap("02.")
        press("Acceptatie- & Kwaliteitscriteria bekijken (C)")
        compose.shot("present-criteria")
    }

    private fun light() = compose.runOnIdle { Look.show(Look.appearance.copy(theme = ThemeChoice.Light)) }

    @Test fun `the button in the subnav switches the theme of the whole app`() {
        show(ready = "Leeruitkomsten") { DashboardScreen() }
        val light = Look.isLight
        // The last one in a row that scrolls sideways; scrolling there would stay for the pictures of the other tests.
        compose.onNodeWithContentDescription(if (light) "Donker thema" else "Licht thema").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(20_000) { runBlocking { core.store.pending.first() }.isNotEmpty() }
        val change = runBlocking { core.store.pending.first().single().change }
        assertEquals("appearance.change", change.kind)
        assertEquals(if (light) "dark" else "light", change.body?.get("theme")?.jsonPrimitive?.content)
    }

    @Test fun `light theme`() {
        show(ready = "Leeruitkomsten") { DashboardScreen() }
        light()
        compose.shot("light-dashboard")
    }

    @Test fun `light planning`() {
        show(ready = "Chatbot") { SprintScreen(2) }
        light()
        compose.shot("light-planning")
        tap(Sample.chat.title)
        compose.shot("light-story")
    }

    @Test fun `concept stories to link`() {
        show(ready = "Chatbot") { SprintScreen(2) }
        press("Bestaande concept story koppelen")
        compose.shot("link-window")
    }

    @Test fun `nothing yet`() {
        show(filled = false, ready = "Nog geen sprints") { SprintsScreen() }
        compose.shot("sprints-empty")
    }

    @Test fun `no stories yet`() {
        show(filled = false) { StoriesScreen() }
        compose.shot("stories-empty")
    }

    @Test fun `no help yet`() {
        show(filled = false) { PeerHelpScreen() }
        compose.shot("peer-help-empty")
    }

    @Test @Config(qualifiers = "nl-rNL-w892dp-h412dp-land-420dpi") fun `presentation sideways`() {
        compose.mainClock.autoAdvance = false
        show { PresentationScreen(2) }
        repeat(40) { Thread.sleep(20); compose.mainClock.advanceTimeBy(100) }
        compose.shot("present-wide-intro")
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Start Presentatie").performScrollTo()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Start Presentatie").performClick()
        compose.mainClock.advanceTimeBy(6000)
        compose.shot("present-wide")
    }

    @Test @Config(qualifiers = "nl-rNL-w412dp-h1700dp-420dpi") fun `slide editor`() {
        show { SlideEditor(Sample.chat) {} }
        compose.shot("slide-editor")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.5f) fun `small screen with large text`() {
        show(ready = "Chatbot") { SprintScreen(2) }
        compose.shot("large-planning")
        tap("3. Zelfevaluatie & Beoordeling")
        compose.shot("large-evaluation")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.5f) fun `dashboard with large text`() {
        show(ready = "Centraal overzicht") { DashboardScreen() }
        compose.shot("large-dashboard")
    }

    @Test @Config(qualifiers = "nl-rNL-w1100dp-h800dp-320dpi") fun tablet() {
        show(ready = "Chatbot") { SprintScreen(2) }
        compose.shot("tablet-planning")
    }
}
