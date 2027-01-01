package nl.sbase.pulse

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.Account
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Doc
import nl.sbase.pulse.ui.PulseScreen
import nl.sbase.pulse.ui.UserScreen
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    @get:Rule
    val rule = createComposeRule()
    private val answers = mutableMapOf<String, String>()
    private val fake = FakeServer().apply { answer = { request -> answers[request.url.encodedPath]?.let { json(it) } ?: json("{}", 503) } }
    private val now = Instant.now()
    private val all = listOf("todo", "lists", "recipes", "workout", "finance", "minecraft", "pulse")
    private val users = listOf(
        PulseUser(1, "admin", "admin@example.com", lastLoginAt = now.minusSeconds(200).toString(), modules = all),
        PulseUser(2, "sanne", "sanne@example.com", lastLoginAt = now.minusSeconds(90_000).toString(), modules = listOf("todo", "minecraft:monitor"), mcServers = listOf("survival")),
        PulseUser(3, "gast", null, isPaused = 1),
    )

    private fun goOnline() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(ConnectivityManager::class.java)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, capabilities)
    }

    private fun open(online: Boolean = true, update: SystemUpdate = SystemUpdate(), impersonatedBy: String? = null, content: @Composable () -> Unit) {
        if (online) goOnline()
        val core = testCore(fake, Account(1, if (impersonatedBy == null) "admin" else "sanne", modules = all, isImpersonated = impersonatedBy != null, impersonatedBy = impersonatedBy))
        fun <T : Any> given(doc: Doc<T>, value: T) {
            answers["/api" + doc.path] = AppJson.encodeToString(doc.serializer, value)
            runBlocking { core.store.put(doc, value) }
        }
        runBlocking { core.store.open(core.session.owner) }
        given(PulseDocs.users, users)
        given(
            PulseDocs.modules,
            listOf(
                ModuleInfo(1, "todo", "Todo", "Taken, projecten en herhalingen"), ModuleInfo(2, "minecraft", "Minecraft", "Servers beheren"),
                ModuleInfo(3, "minecraft:monitor", "Minecraft Monitor", "Servers bekijken en starten"), ModuleInfo(4, "pulse", "Pulse", "Gebruikers en systeem beheren"),
                ModuleInfo(5, "lists", "Lijstjes", "Verlanglijstjes, checklists en verzamelingen"),
            ),
        )
        given(PulseDocs.glance, Glance(3, 1, 62, 81, 280_000))
        given(PulseDocs.stats, Stats(3, 2, 1, 9))
        given(PulseDocs.shutdown, Shutdown(true, "01:00", nextShutdownAt = now.plusSeconds(23_930).toString()))
        given(PulseDocs.update, update)
        given(PulseDocs.gameServers, listOf(GameServer("survival", "Survival 2026"), GameServer("creative", "Creatief bouwen")))
        rule.show(core) { content() }
        rule.waitForIdle()
    }

    @Test
    fun pulse() {
        open { PulseScreen() }
        rule.shot("pulse")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("gast"))
        rule.shot("pulse-users")
    }

    @Test
    fun updating() {
        open(update = SystemUpdate("running", "installing", Progress(41, 120), log = listOf("Installeren: kernel", "Installeren: openssl"))) { PulseScreen() }
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Systeemacties"))
        rule.onNodeWithText("Herstarten").assertIsNotEnabled()
        rule.shot("pulse-update")
    }

    @Test
    fun `shutting down is asked first`() {
        open { PulseScreen() }
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Nu afsluiten"))
        rule.onNodeWithText("Nu afsluiten").performClick()
        rule.shot("pulse-shutdown-asked")
        assertTrue(fake.lines().none { it.startsWith("POST") })
    }

    @Test
    fun offline() {
        open(online = false, impersonatedBy = "admin") { PulseScreen() }
        rule.shot("pulse-offline")
    }

    @Test
    fun user() {
        open { UserScreen(2) }
        rule.shot("user")
    }

    @Test
    fun newUser() {
        open { PulseScreen() }
        rule.onNodeWithContentDescription("Gebruiker toevoegen").performClick()
        rule.shot("user-new")
    }
}
