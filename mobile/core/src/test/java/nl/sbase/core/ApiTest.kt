package nl.sbase.core

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Gate
import nl.sbase.core.text.Lang
import nl.sbase.testkit.*
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ApiTest {
    private val server = FakeServer()
    private val core = testCore(server)
    private val me = """{"user":{"id":1,"username":"admin","modules":["todo"]}}"""

    @Before fun texts() = Lang.load(core.context)
    @After fun close() = server.close()

    private fun failure(block: suspend () -> Unit): ApiException = runBlocking {
        try {
            block()
        } catch (error: ApiException) {
            return@runBlocking error
        }
        fail("expected a failure")
        error("")
    }

    private fun redirect(to: String, vararg cookies: String) =
        MockResponse.Builder().code(302).addHeader("Location", to).apply { cookies.forEach { addHeader("Set-Cookie", it) } }.build()

    @Test
    fun `a redirect to Cloudflare asks for a login there`() {
        server.answer = { redirect("https://team.cloudflareaccess.com/cdn-cgi/access/login/x") }
        val error = failure { core.api.request("GET", "/todo") }
        assertTrue(error.isGate && error.mayPassLater)
        assertEquals(Gate.Access, core.session.gate.value)
    }

    @Test
    fun `an expired session is renewed with the Cloudflare login`() = runBlocking {
        core.session.update { it.copy(accessCookie = "cf") }
        server.answer = { request ->
            val fresh = "session_id=s2" in request.headers["Cookie"].orEmpty()
            when {
                request.url.encodedPath == "/api/auth/cf-exchange" -> redirect("/dashboard", "session_id=s2; Path=/; HttpOnly")
                request.url.encodedPath == "/api/auth/me" -> json(me)
                fresh -> json("""{"ok":true}""")
                else -> json("""{"error":"auth.unauthorized"}""", 401)
            }
        }
        core.api.request("GET", "/todo")
        assertEquals("s2", core.session.current.sessionId)
        assertEquals(Gate.Open, core.session.gate.value)
    }

    @Test
    fun `without a way to renew the user has to log in`() {
        server.answer = { json("""{"error":"auth.unauthorized"}""", 401) }
        assertEquals(ApiException.LOGIN, failure { core.api.request("GET", "/todo") }.key)
        assertEquals(Gate.Login, core.session.gate.value)
    }

    @Test
    fun `the service token travels along and nothing goes to other hosts`() = runBlocking {
        core.session.update { it.copy(serviceId = "id.access", serviceSecret = "shh") }
        core.api.request("GET", "/todo")
        assertEquals("id.access", server.seen.single().headers["CF-Access-Client-Id"])
        FakeServer().use { other ->
            core.api.http.newCall(okhttp3.Request.Builder().url(other.origin + "/x").build()).execute().close()
            assertNull(other.seen.single().headers["CF-Access-Client-Id"])
            assertNull(other.seen.single().headers["Cookie"])
        }
    }

    @Test
    fun `errors of the backend become text and pages from in between do not`() {
        server.answer = { json("""{"error":"upload.tooLarge"}""", 400) }
        assertEquals(nl.sbase.core.text.t("upload.tooLarge"), failure { core.api.request("GET", "/x") }.message)
        server.answer = { MockResponse.Builder().code(530).body("<html>cloudflared</html>").build() }
        val down = failure { core.api.request("GET", "/x") }
        assertEquals(ApiException.UNREACHABLE, down.key)
        assertTrue(down.mayPassLater)
    }
}
