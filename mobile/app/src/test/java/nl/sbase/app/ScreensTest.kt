package nl.sbase.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.Account
import nl.sbase.core.net.Credentials
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.shot
import nl.sbase.testkit.show
import nl.sbase.testkit.testCore
import nl.sbase.todo.TodoChanges
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w411dp-h891dp-420dpi", application = android.app.Application::class)
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val server = FakeServer()
    private val visited = mutableListOf<String>()
    private val person = Account(1, "tester", modules = listOf("todo", "lists", "cashflow", "photos"))

    @After fun stop() = server.close()

    private fun goOnline() {
        val manager = ApplicationProvider.getApplicationContext<Context>().getSystemService(ConnectivityManager::class.java)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, capabilities)
    }

    private fun lock() = AppLock(Robolectric.buildActivity(MainActivity::class.java).get())

    @Test fun `the address comes first`() {
        val core = testCore(server, null).also { core -> core.session.update { Credentials() } }
        compose.show(core) { LoginFlow(core) {} }
        compose.shot("login-address")
        compose.onNodeWithText("Verder").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Adres van je server").performTextInput("http://voorbeeld.nl")
        compose.onNodeWithText("Verder").performClick()
        compose.onNodeWithText("Gebruik https. Alleen thuis of via Tailscale mag http.").assertExists()
        compose.onNodeWithText("Servicetoken (optioneel)").performClick()
        compose.onNodeWithContentDescription("Client Secret").assertExists()
        compose.shot("login-address-token")
    }

    private fun password() {
        server.answer = { if (it.url.encodedPath.endsWith("/login")) json("""{"error":"auth.wrongPassword"}""", 401) else json("""{"error":"common.unauthorized"}""", 401) }
        val core = testCore(server, null)
        compose.show(core) { LoginFlow(core) {} }
        compose.onNodeWithText("Verder").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Wachtwoord")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `then a name and a password`() {
        password()
        compose.shot("login-password")
        compose.onNodeWithContentDescription("Gebruikersnaam").performTextInput("tester")
        compose.onNodeWithContentDescription("Wachtwoord").performTextInput("onjuist")
        compose.onNodeWithText("Inloggen").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(10_000) { server.lines().any { it == "POST /auth/login" } }
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Inloggen")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Ongeldig wachtwoord").assertExists()
        compose.shot("login-error")
    }

    @Test @Config(qualifiers = "nl-rNL-w360dp-h640dp-420dpi", fontScale = 1.3f) fun `login with large letters`() {
        password()
        compose.shot("login-letters")
    }

    @Test fun `the locked app`() {
        compose.show(testCore(server, person)) { LockFace {} }
        compose.shot("locked")
    }

    @Test fun settings() {
        val lock = lock()
        compose.show(testCore(server, person), { visited += it }) { SettingsScreen(lock) }
        compose.shot("settings")
        compose.onNodeWithText("Synchronisatie").performClick()
        assertEquals(listOf("/sync"), visited)
    }

    @Test fun `a colour for a module`() {
        val core = testCore(server, person)
        compose.show(core) { ColorsScreen() }
        compose.shot("colors")
        compose.onNodeWithContentDescription("Kleur kiezen voor Lijstjes", substring = true).performClick()
        compose.waitForIdle()
        captureScreenRoboImage(nl.sbase.testkit.shotPath("colors-sheet"))
        compose.onNodeWithContentDescription("#5b9dff").performClick()
        compose.onNodeWithText("Kiezen").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(10_000) { core.store.pending.value.isNotEmpty() || server.lines().any { it == "PATCH /appearance" } }
    }

    @Test fun `the theme from the settings`() {
        val core = testCore(server, person)
        val lock = lock()
        compose.show(core) { SettingsScreen(lock) }
        compose.onNodeWithText("Systeem").performClick()
        compose.waitUntil(10_000) { core.store.pending.value.isNotEmpty() || server.lines().any { it == "PATCH /appearance" } }
    }

    @Test fun synchronisation() {
        server.answer = { json("""{"error":"common.internal"}""", 500) }
        val core = testCore(server, person)
        compose.show(core) { SyncScreen() }
        compose.shot("sync-empty")
        runBlocking { core.store.submit(TodoChanges.create("Planten water geven", null, null, null)) }
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Planten water geven", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.shot("sync")
    }

    @Test fun `something from another app`() {
        var closed = false
        compose.show(testCore(server, person), { visited += it }) { ShareSheet(Shared.Text("Melk")) { closed = true } }
        compose.waitForIdle()
        captureScreenRoboImage(nl.sbase.testkit.shotPath("share"))
        compose.onNodeWithText("Nieuwe taak").performClick()
        assertTrue(closed)
        assertEquals(listOf("/todo?add=1&text=Melk"), visited)
    }

    @Test fun `an administrator goes back to the own account`() {
        server.answer = { json("""{"user":{"id":9,"username":"beheer","modules":["pulse"]}}""") }
        goOnline()
        val account = person.copy(isImpersonated = true, impersonatedBy = "beheer")
        compose.show(testCore(server, account), { visited += it }) { ImpersonationBanner(account) }
        compose.shot("impersonation")
        compose.onNodeWithText("Impersonatie beëindigen").performClick()
        compose.waitUntil(10_000) { visited == listOf("/pulse") }
        assertEquals("POST /auth/stop-impersonate", server.lines().first { it.startsWith("POST") })
    }
}
