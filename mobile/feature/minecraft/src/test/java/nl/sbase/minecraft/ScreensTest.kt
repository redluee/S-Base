package nl.sbase.minecraft

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import nl.sbase.core.net.Account
import nl.sbase.minecraft.ui.FilesScreen
import nl.sbase.minecraft.ui.ImportScreen
import nl.sbase.minecraft.ui.MapScreen
import nl.sbase.minecraft.ui.NewServerScreen
import nl.sbase.minecraft.ui.NewTemplateScreen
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

    private fun open(online: Boolean = true, modules: List<String> = listOf("minecraft"), servers: List<McServer> = Samples.servers, content: @Composable () -> Unit) {
        if (online) goOnline()
        val core = testCore(fake, Account(1, "admin", modules = modules))
        val served = Served(fake)
        val slug = Samples.survival.slug
        core.given(served, MinecraftDocs.servers, servers)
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
        core.given(served, MinecraftDocs.files(slug, Folder.Datapacks), emptyList())
        core.given(served, MinecraftDocs.properties("creative"), mapOf("motd" to "Bouwen"))
        core.given(served, MinecraftDocs.map("creative"), MapStatus())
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

    private fun scrollTo(vararg texts: String) = texts.forEach {
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasAnyDescendant(hasText(it)) or hasText(it))
        rule.onAllNodesWithText(it).onFirst().performScrollTo()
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
        scrollTo("gamemode")
        rule.shot("properties-gameplay")
        scrollTo("level-name")
        rule.shot("properties-world")
        scrollTo("RAM-geheugentoewijzing")
        rule.shot("properties-memory")
        scrollTo("Gevarenzone")
        rule.shot("properties-danger")
    }

    @Test
    fun `an own line is added in the page`() {
        open { PropertiesScreen("creative") }
        scrollTo("Eigenschap Toevoegen")
        rule.onNodeWithText("Toevoegen").performScrollTo().assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasContentDescription("Eigenschapsnaam (bijv. generate-settings)")).performTextInput("Log-IPs!")
        rule.onNodeWithText("Toevoegen").assertIsEnabled().performClick()
        rule.onNode(hasSetTextAction() and hasContentDescription("log-ips")).assertExists()
        rule.shot("properties-own")
    }

    @Test
    fun files() {
        open { FilesScreen(Samples.survival.slug) }
        rule.shot("files")
        tap("Datapacks")
        rule.onNodeWithText("Nog geen bestanden.").assertExists()
        rule.shot("files-empty")
    }

    @Test
    fun wizard() {
        open { NewServerScreen() }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Zomerserver 2027")
        rule.shot("wizard-1")
        tap("Volgende")
        rule.shot("wizard-2")
        rule.onNodeWithText("Volgende").performScrollTo().performClick()
        rule.shot("wizard-3")
        rule.onNodeWithText("Vorige").performScrollTo().performClick()
        rule.onNodeWithText("Engine").assertExists()
    }

    @Test
    fun templateWizard() {
        open { NewTemplateScreen() }
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Basis")
        repeat(3) { rule.onNodeWithText("Volgende").performScrollTo().performClick() }
        rule.onNodeWithText("Nog geen bestanden toegevoegd aan dit sjabloon.").assertExists()
        rule.shot("wizard-files")
    }

    @Test
    fun maps() {
        open { MapScreen("creative") }
        rule.onNodeWithText("Starten Server").assertIsEnabled()
        rule.shot("map")
    }

    @Test
    fun noServers() {
        open(servers = emptyList()) { ServersScreen() }
        rule.onNodeWithText("Maak je eerste server aan").assertExists()
        rule.shot("servers-empty")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w412dp-h1500dp-420dpi")
    fun players() {
        open { ServerScreen(Samples.survival.slug) }
        rule.shot("players")
        rule.onNode(hasContentDescription("Verban: DiepeMijn")).performClick()
        rule.onNodeWithText("Annuleren").assertExists()
        rule.shot("ban-asked")
        assertTrue(fake.lines().none { "ban" in it })
    }

    @Test
    @Config(qualifiers = "nl-rNL-w360dp-h800dp-420dpi", fontScale = 1.3f)
    fun narrow() {
        var page by mutableIntStateOf(0)
        val slug = Samples.survival.slug
        val pages = listOf<Pair<String, @Composable () -> Unit>>(
            "servers" to { ServersScreen() }, "server" to { ServerScreen(slug) }, "properties" to { PropertiesScreen(slug) }, "import" to { ImportScreen() }, "files" to { FilesScreen(slug) },
        )
        open { key(page) { pages[page].second() } }
        pages.forEachIndexed { index, (name, _) ->
            page = index
            rule.waitForIdle()
            rule.shot("narrow-$name")
        }
    }

    @Test
    fun templates() {
        open { TemplatesScreen() }
        rule.shot("templates")
        tap("1-Klik Speedrun")
        rule.shot("speedrun")
    }

    @Test
    fun importing() {
        open { ImportScreen() }
        rule.shot("import")
        rule.onAllNodesWithText("1.19.2").onFirst().assertExists()
        rule.onNodeWithText("Engine").performScrollTo()
        rule.shot("import-form")
    }

    @Test
    @Config(qualifiers = "nl-rNL-w1100dp-h800dp-240dpi")
    fun tablet() {
        open { ServerScreen(Samples.survival.slug) }
        rule.shot("server-tablet")
    }
}
