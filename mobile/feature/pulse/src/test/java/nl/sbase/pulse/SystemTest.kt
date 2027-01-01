package nl.sbase.pulse

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import nl.sbase.core.net.ApiException
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.testCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Actions on the machine and changes of account, which must never run against a real server in a test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemTest {
    private val server = FakeServer()
    private val core = testCore(server)
    private val api = PulseApi(core)
    private val running = """{"status":"running","phase":"downloading","progress":{"current":3,"total":10},"log":["regel"]}"""

    private fun user(name: String, id: Int, by: String?) =
        """{"user":{"id":$id,"username":"$name","modules":["todo"],"isImpersonated":${by != null},"impersonatedBy":${by?.let { "\"$it\"" }}}}"""

    @Test
    fun `the machine gets exactly what was asked`() = runBlocking {
        core.store.open(core.session.owner)
        server.answer = { if (it.url.encodedPath.endsWith("system-update")) json(running) else json("""{"enabled":true,"time":"02:30","isBlocked":true}""") }
        api.schedule("02:30")
        assertTrue(core.store.peek(PulseDocs.shutdown)!!.isBlocked)
        api.schedule(false)
        api.block(true)
        api.block(false)
        api.reboot()
        api.shutDownNow()
        api.startUpdate()
        assertEquals(3, core.store.peek(PulseDocs.update)!!.progress!!.current)
        assertEquals(
            listOf(
                "POST /pulse/shutdown-schedule", "POST /pulse/shutdown-schedule", "POST /pulse/shutdown-schedule/block", "POST /pulse/shutdown-schedule/unblock",
                "POST /pulse/reboot", "POST /pulse/shutdown-now", "POST /pulse/system-update", "GET /pulse/system-update",
            ),
            server.lines(),
        )
        assertEquals("""{"time":"02:30"}""", server.seen[0].body?.utf8())
        assertEquals("""{"enabled":false}""", server.seen[1].body?.utf8())
    }

    @Test
    fun `an update that runs already is shown`() = runBlocking {
        core.store.open(core.session.owner)
        server.answer = { if (it.method == "POST") json("""{"error":"pulse.updateAlreadyRunning"}""", 409) else json(running) }
        val refused = runCatching { api.startUpdate() }.exceptionOrNull() as ApiException
        assertEquals("pulse.updateAlreadyRunning", refused.key)
        assertTrue(core.store.peek(PulseDocs.update)!!.isRunning)
    }

    @Test
    fun `impersonating moves the app to the other account and back`() = runBlocking {
        fun session(id: String): MockResponse = json("""{"ok":true}""").newBuilder().addHeader("Set-Cookie", "session_id=$id; Path=/; HttpOnly").build()
        val admin = core.session.owner
        server.answer = { request ->
            val path = request.url.encodedPath
            val isOther = "other" in request.headers["Cookie"].orEmpty()
            when {
                path.endsWith("/impersonate") -> session("other")
                path.endsWith("/stop-impersonate") -> session("back")
                else -> json(if (isOther) user("gast", 7, "admin") else user("admin", 1, null))
            }
        }
        val guest = api.impersonate(7)
        assertEquals("gast", guest.username)
        assertTrue(core.session.current.account!!.isImpersonated)
        assertTrue(core.session.owner != admin)
        api.stopImpersonating()
        assertFalse(core.session.current.account!!.isImpersonated)
        assertEquals(admin, core.session.owner)
        assertEquals("POST /auth/stop-impersonate", server.lines()[2])
    }
}
