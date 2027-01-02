package nl.sbase.resume

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.resume.ui.EditorScreen
import nl.sbase.resume.ui.LibraryScreen
import nl.sbase.resume.ui.ProfileScreen
import nl.sbase.resume.ui.ResumesScreen
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule
    val rule = createComposeRule()
    private val server = FakeServer().apply { answer = { json("{}", 503) } }
    private val core: Core = testCore(server)

    private fun open(content: @Composable () -> Unit) {
        runBlocking {
            core.store.open(core.session.owner)
            core.store.put(ResumeDocs.profile, Samples.profile)
            core.store.put(ResumeDocs.experiences, Samples.experiences)
            core.store.put(ResumeDocs.educations, Samples.educations)
            core.store.put(
                ResumeDocs.resumes,
                listOf(Samples.resume, Samples.resume.copy(2, "Gericht op techniek", swapColumns = true, accentColor = "#b91c1c", leftWidthPct = 60)),
            )
            core.store.put(ResumeDocs.resume(1), Samples.full.copy(selected = Samples.full.selected.filterNot { it.refId == 12L }))
        }
        rule.show(core) { content() }
    }

    private fun await(text: String) = rule.waitUntil(5_000) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun awaitIcon(name: String) = rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription(name).fetchSemanticsNodes().isNotEmpty() }

    private fun resumes() = runBlocking { core.store.peek(ResumeDocs.resumes).orEmpty() }
    private fun full() = runBlocking { core.store.peek(ResumeDocs.resume(1))!! }

    @Test
    fun list() {
        open { ResumesScreen() }
        await("Gericht op techniek")
        rule.shot("list")
        rule.onNodeWithText("Nieuw CV").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Naam van het nieuwe CV").performTextReplacement("CV voor stage")
        rule.onNodeWithText("Nieuw CV").performClick()
        rule.waitUntil(5_000) { resumes().any { it.name == "CV voor stage" } }
        rule.onAllNodesWithContentDescription("Verwijderen")[1].performClick()
        rule.shot("delete")
        rule.onNodeWithText("Verwijderen").performClick()
        rule.waitUntil(5_000) { resumes().size == 2 }
    }

    @Test
    fun empty() {
        open { ResumesScreen() }
        runBlocking {
            core.store.put(ResumeDocs.resumes, emptyList())
            core.store.put(ResumeDocs.experiences, emptyList())
            core.store.put(ResumeDocs.educations, emptyList())
        }
        await("Nog geen CV's.")
        await("Begin met je profiel")
        rule.onNodeWithText("Nog geen CV's. Maak er hierboven een aan.").assertExists()
        rule.onNodeWithText("Begin met je profiel, ervaring en opleidingen invullen.").assertExists()
        rule.shot("empty")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w412dp-h1900dp-320dpi")
    fun editor() {
        open { EditorScreen(1) }
        awaitIcon("Accentkleur")
        rule.shot("editor")
        rule.onNodeWithContentDescription("Lettertype titels").assertExists()
        rule.onAllNodesWithText("Carlito (Calibri)", substring = true, useUnmergedTree = true)[0].assertExists()
        rule.onNodeWithContentDescription("Opnemen in dit CV: Medewerker klantenservice").performClick()
        rule.waitUntil(5_000) { full().selected.any { it.refId == 12L } }
        rule.onAllNodesWithContentDescription("Omschrijving aanpassen voor dit CV")[0].performClick()
        rule.onNodeWithContentDescription("Omschrijving voor dit CV").performTextReplacement("Alleen hier")
        rule.waitUntil(5_000) { full().selected.first { it.refId == 11L }.descriptionOverride == "Alleen hier" }
        rule.onNodeWithText("Terug naar originele omschrijving").assertExists()
        rule.shot("editor-text")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w412dp-h1900dp-320dpi")
    fun move() {
        open { EditorScreen(1) }
        awaitIcon("Accentkleur")
        val before = full().selected.filter { it.kind == Kind.Experience }.map { it.refId }
        rule.onAllNodesWithContentDescription("Sleep om te verplaatsen")[0].performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, 60.dp.toPx()))
            moveBy(androidx.compose.ui.geometry.Offset(0f, 50.dp.toPx()))
        }
        rule.shot("editor-drag")
        rule.onAllNodesWithContentDescription("Sleep om te verplaatsen")[0].performTouchInput { up() }
        rule.waitUntil(5_000) { full().selected.filter { it.kind == Kind.Experience }.map { it.refId } == before.reversed() }
    }

    @Test
    @Config(qualifiers = "nl-rNL-w360dp-h740dp-420dpi", fontScale = 1.3f)
    fun small() {
        open { EditorScreen(1) }
        awaitIcon("Accentkleur")
        rule.shot("editor-small-large")
    }

    @Test
    fun color() {
        open { EditorScreen(1) }
        awaitIcon("Accentkleur")
        rule.onNodeWithContentDescription("Accentkleur").performClick()
        rule.shot("editor-color")
    }

    @Test
    fun library() {
        open { LibraryScreen(Kind.Experience) }
        awaitIcon("Bewerken")
        rule.shot("library")
        rule.onAllNodesWithContentDescription("Bewerken")[1].performClick()
        rule.onNodeWithContentDescription("Functie").assertTextContains("Medewerker klantenservice")
        rule.shot("library-edit")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w412dp-h1900dp-320dpi")
    fun profile() {
        open { ProfileScreen() }
        awaitIcon("Woonplaats")
        rule.shot("profile")
        rule.onNodeWithContentDescription("Woonplaats").performTextReplacement("Kampen")
        rule.onNodeWithText("Opslaan").performClick()
        rule.waitUntil(5_000) { runBlocking { core.store.peek(ResumeDocs.profile)?.residence } == "Kampen" }
        rule.onNodeWithText("Opgeslagen").assertExists()
    }

    @Test
    @Config(qualifiers = "nl-rNL-w1100dp-h800dp-240dpi")
    fun tablet() {
        open { EditorScreen(1) }
        awaitIcon("Accentkleur")
        rule.shot("editor-tablet")
    }
}
