package nl.sbase.resume

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Opslaan", true).fetchSemanticsNodes().size >= 0 }
    }

    @Test
    fun list() {
        open { ResumesScreen() }
        rule.shot("list")
    }

    @Test
    fun editor() {
        open { EditorScreen(1) }
        rule.shot("editor")
        rule.onNodeWithText("Lettertype titels").performClick()
        rule.shot("editor-font")
    }

    @Test
    fun color() {
        open { EditorScreen(1) }
        rule.onNodeWithText("Accentkleur").performClick()
        rule.shot("editor-color")
    }

    @Test
    fun library() {
        open { LibraryScreen(Kind.Experience) }
        rule.shot("library")
        rule.onNodeWithText("Medewerker klantenservice").performClick()
        rule.shot("library-edit")
    }

    @Test
    fun profile() {
        open { ProfileScreen() }
        rule.shot("profile")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w1100dp-h800dp-240dpi")
    fun tablet() {
        open { EditorScreen(1) }
        rule.shot("editor-tablet")
    }
}
