package nl.sbase.minecraft

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.LocalFile
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.testCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What is sent to the server for actions that must never run against a real one in a test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ControlTest {
    private val server = FakeServer()
    private val core = testCore(server)
    private val api = MinecraftApi(core)
    private fun bodies() = server.seen.map { it.body?.utf8() }


    @Test
    fun `every action has its own address`() = runBlocking {
        for (power in Power.entries) api.power("test", power)
        api.command("test", "say hoi")
        api.op("test", "u/1", true)
        api.op("test", "u1", false)
        api.kick("test", "u1", "")
        api.ban("test", "u1", "Slopen")
        api.unban("test", "u1")
        api.deleteFile("test", Folder.Mods, "een mod.jar")
        api.delete("test", withFiles = true)
        api.delete("test", withFiles = false)
        val root = "/minecraft/servers/test"
        assertEquals(
            listOf(
                "POST $root/start", "POST $root/stop", "POST $root/restart", "POST $root/console", "POST $root/players/u%2F1/op", "POST $root/players/u1/deop",
                "POST $root/players/u1/kick", "POST $root/players/u1/ban", "POST $root/players/u1/unban", "DELETE $root/files/mods/een%20mod.jar", "DELETE $root", "DELETE $root",
            ),
            server.lines(),
        )
        assertEquals("deleteDisk=true", server.seen[10].url.query)
        assertNull(server.seen[11].url.query)
        assertEquals("""{"command":"say hoi"}""", bodies()[3])
        assertEquals("{}", bodies()[6])
        assertEquals("""{"reason":"Slopen"}""", bodies()[7])
    }

    @Test
    fun `settings send only what changed`() = runBlocking {
        api.setProperties("test", mapOf("pvp" to "false", "old" to null))
        api.setJavaArgs("test", " ")
        api.create(Identity("Nieuw ", "nieuw"), "fabric", "1.21.4", "", 3)
        assertEquals("""{"pvp":"false","old":null}""", bodies()[0])
        assertEquals("""{"javaArgs":null}""", bodies()[1])
        assertEquals("""{"slug":"nieuw","displayName":"Nieuw","engine":"fabric","mcVersion":"1.21.4","templateId":3}""", bodies()[2])
    }

    @Test
    fun `a file is removed from the phone after sending`() = runBlocking {
        core.store.open(core.session.owner)
        val file = LocalFile("t1", "mod.jar", "application/java-archive")
        val stored = File(core.store.uploads, "t1").apply { parentFile?.mkdirs(); writeText("inhoud") }
        server.answer = { json("""{"error":"minecraft.badFile"}""", 400) }
        val refused = runCatching { api.upload("servers/test", Folder.Mods, file) }.exceptionOrNull()
        assertEquals(400, (refused as ApiException).status)
        assertTrue(stored.exists())
        server.answer = { json("[]") }
        api.upload("servers/test", Folder.Mods, file)
        assertFalse(stored.exists())
        assertTrue("name=\"files\"; filename=\"mod.jar\"" in bodies().last().orEmpty())
    }

    private fun request(address: String, verb: String = "GET", mainFrame: Boolean = false) = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(address)
        override fun isForMainFrame() = mainFrame
        override fun isRedirect() = false
        override fun hasGesture() = false
        override fun getMethod() = verb
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    @Test
    fun `the map page reaches only its own map`() {
        server.answer = { json("""{"ok":true}""") }
        val gate = MapGate(core.api, "test")
        val view = WebView(ApplicationProvider.getApplicationContext())
        fun code(address: String, verb: String = "GET", mainFrame: Boolean = false) =
            gate.shouldInterceptRequest(view, request(address, verb, mainFrame))?.also { it.data?.close() }?.statusCode
        val own = MapGate.address("test")

        val answer = gate.shouldInterceptRequest(view, request(own + "maps/world/1.json?x=2"))!!
        assertEquals("""{"ok":true}""", answer.data.bufferedReader().readText())
        assertTrue("connect-src 'self'" in answer.responseHeaders.getValue("Content-Security-Policy"))
        assertEquals("/api/minecraft/servers/test/map/maps/world/1.json", server.seen.single().url.encodedPath)
        assertEquals("x=2", server.seen.single().url.query)
        assertTrue("s1" in server.seen.single().headers["Cookie"].orEmpty())

        for (bad in listOf(
            own + "../../other/map/", own + "%2e%2e/console", own + "..%2f..%2fconsole", "https://${MapGate.HOST}/api/auth/me",
            "https://${MapGate.HOST}/api/minecraft/servers/other/map/", server.origin + "/api/auth/me", "https://example.com/a.js", "file:///data/data/x",
        )) assertEquals(bad, 403, code(bad))
        assertEquals(403, code(own, "POST"))
        assertEquals(403, code("https://mc-heads.net/", mainFrame = true))
        assertNull(code("https://mc-heads.net/avatar/a"))
        assertEquals(1, server.seen.size)
        assertTrue(gate.shouldOverrideUrlLoading(view, request("https://example.com/", mainFrame = true)))
    }
}
