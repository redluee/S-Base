package nl.sbase.photos

import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import nl.sbase.core.app.Core
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.string
import nl.sbase.photos.upload.UnreadableFile
import nl.sbase.photos.upload.UploadItem
import nl.sbase.photos.upload.UploadQueue
import nl.sbase.photos.upload.UploadState
import nl.sbase.photos.upload.Uploader
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.testCore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UploaderTest {
    private val server = FakeServer()
    private lateinit var core: Core
    private lateinit var queue: UploadQueue
    private lateinit var folder: File
    private val photo = ByteArray(200_000) { (it * 31).toByte() }
    private var received = ByteArray(0)
    private var onPart: (RecordedRequest, Int) -> MockResponse? = { _, _ -> null }
    private var begin: () -> String = { """{"status":"new","uploadId":"u1","offset":${received.size},"chunkBytes":65536}""" }

    @Before fun start() {
        core = testCore(server)
        folder = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "queue-${System.nanoTime()}")
        queue = UploadQueue(folder, core.scope)
        var parts = 0
        server.answer = { request ->
            val path = request.url.encodedPath
            when {
                request.method == "PUT" -> onPart(request, parts++) ?: run {
                    val offset = request.url.queryParameter("offset")!!.toInt()
                    if (offset != received.size) json("""{"error":"photos.wrongOffset","offset":${received.size}}""", 409)
                    else {
                        received += request.body!!.toByteArray()
                        json("""{"offset":${received.size}}""")
                    }
                }
                path.endsWith("/finish") -> json("""{"assetId":"a1"}""")
                else -> json(begin())
            }
        }
    }

    @After fun stop() = server.close()

    private fun uploader(source: (Long) -> ByteArray = { photo.copyOfRange(it.toInt(), photo.size) }) =
        Uploader(core.api, queue, { _, offset -> source(offset).inputStream() }, pause = {})

    private fun add(edit: (UploadItem) -> UploadItem = { it }) = runBlocking { queue.add(listOf(edit(UploadItem("i", "o", "content://x", "IMG.HEIC", 5, eventId = "e1")))) }
    private fun send(uploader: Uploader = uploader()) = runBlocking { uploader.send("i") }
    private fun state() = queue.find("i")!!.state

    @Test fun `sends the original in parts`() {
        add()
        assertEquals(Uploader.Outcome.Finished, send())
        assertEquals(UploadState.Done, state())
        assertArrayEquals(photo, received)
        assertEquals(listOf("POST /photos/uploads", "PUT /photos/uploads/u1", "PUT /photos/uploads/u1", "PUT /photos/uploads/u1", "PUT /photos/uploads/u1", "POST /photos/uploads/u1/finish"), server.lines())
        val body = AppJson.parseToJsonElement(server.seen.first().body!!.utf8())
        assertEquals("e1", (body as kotlinx.serialization.json.JsonObject).string("eventId"))
        assertEquals(64, body.string("sha256")?.length)
    }

    @Test fun `continues where the server is`() {
        add()
        received = photo.copyOf(70_000)
        send()
        assertArrayEquals(photo, received)
    }

    @Test fun `follows the server when a part arrived whose answer was lost`() {
        add()
        onPart = { request, index ->
            if (index != 1) null else {
                received += request.body!!.toByteArray()
                json("", 502)
            }
        }
        send()
        assertEquals(UploadState.Done, state())
        assertArrayEquals(photo, received)
    }

    @Test fun `waits for a server that is away and stops at a login`() {
        add()
        server.answer = { json("", 503) }
        assertEquals(Uploader.Outcome.Later, send())
        assertEquals(UploadState.Waiting, state())
        server.answer = { json("""{"error":"auth.notAuthenticated"}""", 401) }
        assertEquals(Uploader.Outcome.Blocked, send())
    }

    @Test fun `what the server already has is a duplicate, unless this very upload finished it`() {
        begin = { """{"status":"duplicate","assetId":"a1"}""" }
        add()
        send()
        assertEquals(UploadState.Duplicate, state())
        runBlocking { queue.change("i") { it.copy(state = UploadState.Queued, finishing = true) } }
        send()
        assertEquals(UploadState.Done, state())
    }

    @Test fun `a file that is gone says so`() {
        add()
        send(uploader { throw UnreadableFile() })
        assertEquals(UploadState.Error, state())
        assertEquals("app.photos.fileGone", queue.find("i")?.error)
    }

    @Test fun `a moment that is gone does not stop the photo`() {
        add()
        val usual = server.answer
        server.answer = { if (it.method == "POST" && "e1" in (it.body?.utf8() ?: "")) json("""{"error":"photos.eventNotFound"}""", 404) else usual(it) }
        send()
        assertEquals(UploadState.Done, state())
        assertNull(queue.find("i")?.eventId)
    }

    @Test fun `the list survives a restart`() {
        add { it.copy(state = UploadState.Uploading, uploadId = "u1", sha256 = "x") }
        val again = UploadQueue(folder, CoroutineScope(Dispatchers.IO))
        runBlocking { again.ready() }
        val item = again.items.value.single()
        assertEquals(UploadState.Queued, item.state)
        assertEquals("u1", item.uploadId)
    }
}
