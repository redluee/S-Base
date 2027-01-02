package nl.sbase.testkit

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.util.concurrent.CopyOnWriteArrayList
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import nl.sbase.core.app.Core
import nl.sbase.core.net.Account
import nl.sbase.core.net.Sealer
import nl.sbase.core.store.OutboxDb

object PlainSealer : Sealer {
    override fun seal(plain: String) = plain
    override fun open(sealed: String) = sealed
}

class FakeServer : AutoCloseable {
    val server = MockWebServer()
    val seen = CopyOnWriteArrayList<RecordedRequest>()
    @Volatile var answer: (RecordedRequest) -> MockResponse = { json("{}") }

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                seen += request
                val path = request.url.encodedPath
                // Next.js, which is in front of the real server, does the same.
                if (path.endsWith("/")) return MockResponse.Builder().code(308).addHeader("Location", path.trimEnd('/')).build()
                return answer(request)
            }
        }
        server.start()
    }

    val origin get() = "http://127.0.0.1:${server.port}"
    fun lines() = seen.map { "${it.method} ${it.url.encodedPath.removePrefix("/api")}" }
    override fun close() = server.close()
}

fun json(body: String, code: Int = 200) =
    MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

fun testCore(server: FakeServer, account: Account? = Account(1, "admin", modules = listOf("todo", "finance", "workout", "lists", "photos", "movies", "cashflow", "recipes", "minor", "minecraft", "resume", "pulse"))): Core {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val core = Core(context, PlainSealer, Room.inMemoryDatabaseBuilder(context, OutboxDb::class.java).build())
    core.session.update { it.copy(server = server.origin, sessionId = "s1", account = account) }
    return core
}

/**
 * A core that is logged in to a real backend with seed data (`SBASE_TEST_URL`, user admin/admin). Tests that call this
 * are skipped when that is not set.
 */
fun liveCore(): Core = kotlinx.coroutines.runBlocking {
    val url = System.getenv("SBASE_TEST_URL")
    org.junit.Assume.assumeTrue("SBASE_TEST_URL is not set", url != null)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val core = Core(context, PlainSealer, Room.inMemoryDatabaseBuilder(context, OutboxDb::class.java).build())
    nl.sbase.core.text.Lang.load(context)
    core.session.update { it.copy(server = url) }
    core.api.login("admin", "admin", remember = true)
    core.store.open(core.session.owner)
    core
}
