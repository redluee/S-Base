package nl.sbase.minecraft

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import nl.sbase.core.net.Account
import nl.sbase.minecraft.ui.FilesScreen
import nl.sbase.minecraft.ui.ImportScreen
import nl.sbase.minecraft.ui.NewServerScreen
import nl.sbase.minecraft.ui.PropertiesScreen
import nl.sbase.minecraft.ui.ServerScreen
import nl.sbase.minecraft.ui.ServersScreen
import nl.sbase.minecraft.ui.TemplatesScreen
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.Assert.assertTrue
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
    private val fake = FakeServer()

    private fun open(online: Boolean = true, modules: List<String> = listOf("minecraft"), content: @Composable () -> Unit) {
        if (online) goOnline()
        val core = testCore(fake, Account(1, "admin", modules = modules))
        val served = Served(fake)
        val slug = Samples.survival.slug
        core.given(served, MinecraftDocs.servers, Samples.servers)
        core.given(served, MinecraftDocs.server(slug), Samples.survival)
        core.given(served, MinecraftDocs.status(slug), ServerStatus(true, 2))
        core.given(served, MinecraftDocs.server("creative"), Samples.servers[1])
        core.given(served, MinecraftDocs.status("creative"), ServerStatus())
        core.given(served, MinecraftDocs.players("creative"), Players())
        core.given(served, MinecraftDocs.console("creative"), ConsoleLines())
        core.given(served, MinecraftDocs.failure("creative"), ConsoleLines(listOf("java.net.BindException: Address already in use", "Perhaps a server is already running?")))
        core.given(served, MinecraftDocs.players(slug), Samples.players)
        core.given(served, MinecraftDocs.console(slug), Samples.console)
        core.given(served, MinecraftDocs.properties(slug), Samples.properties)
        core.given(served, MinecraftDocs.files(slug, Folder.Mods), Samples.mods)
        core.given(served, MinecraftDocs.templates, Samples.templates)
        core.given(served, MinecraftDocs.versions, listOf("1.21.4", "1.21.1", "1.20.6", "1.16.1"))
        core.given(
            served, MinecraftDocs.found,
            listOf(
                Found("oude-wereld", "/srv/minecraft/oude-wereld", "oude-wereld", Inspection(true, "/srv/minecraft/oude-wereld", "oude-wereld", true, true, true, true, "vanilla", "1.19.2", "Oude wereld")),
            ),
        )
        rule.show(core) { content() }
        rule.waitForIdle()
    }

    private fun tap(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()

    @Test
    fun servers() {
        open { ServersScreen() }
        rule.shot("servers")
    }

    @Test
    fun server() {
        open { ServerScreen(Samples.survival.slug) }
        rule.shot("server")
        tap("Console")
        rule.shot("console")
        rule.onNodeWithText("Stoppen").performClick()
        rule.shot("stop-asked")
        assertTrue(fake.lines().none { it.endsWith("/stop") })
    }

    @Test
    fun failed() {
        open { ServerScreen("creative") }
        rule.shot("server-failed")
    }

    @Test
    fun offline() {
        open(online = false) { ServerScreen(Samples.survival.slug) }
        rule.onNodeWithText("Stoppen").assertIsNotEnabled()
        rule.shot("server-offline")
    }

    @Test
    fun watcher() {
        open(modules = listOf("minecraft:monitor")) { ServerScreen(Samples.survival.slug) }
        assertTrue(rule.onAllNodesWithText("Stoppen").fetchSemanticsNodes().isEmpty())
        rule.shot("server-monitor")
    }

    @Test
    fun properties() {
        open { PropertiesScreen(Samples.survival.slug) }
        rule.shot("properties")
    }

    @Test
    fun files() {
        open { FilesScreen(Samples.survival.slug) }
        rule.shot("files")
    }

    @Test
    fun wizard() {
        open { NewServerScreen() }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Zomerserver 2027")
        rule.shot("wizard-1")
        tap("Volgende")
        rule.shot("wizard-2")
    }

    @Test
    fun templates() {
        open { TemplatesScreen() }
        rule.shot("templates")
    }

    @Test
    fun importing() {
        open { ImportScreen() }
        rule.shot("import")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w1100dp-h800dp-240dpi")
    fun tablet() {
        open { ServerScreen(Samples.survival.slug) }
        rule.shot("server-tablet")
    }
}
