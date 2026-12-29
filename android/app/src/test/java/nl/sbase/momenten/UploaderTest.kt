package nl.sbase.momenten

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import nl.sbase.momenten.net.ApiException
import nl.sbase.momenten.net.Connection
import nl.sbase.momenten.net.PhotosApi
import nl.sbase.momenten.net.StartRequest
import nl.sbase.momenten.upload.FileChanged
import nl.sbase.momenten.upload.Outcome
import nl.sbase.momenten.upload.Uploader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class UploaderTest {
    private val fake = FakeServer()
    private val content = "0123456789abcdef!"
    private val uploader = Uploader(fake.api, backoff = {})

    @After
    fun close() = fake.close()

    private fun request(text: String = content, name: String = "a.jpg") =
        StartRequest(name, text.length.toLong(), hashOf(text))

    private fun open(text: String = content) = { offset: Long -> text.substring(offset.toInt()).byteInputStream() }

    @Test
    fun `uploads in chunks and keeps the bytes and the name`() = runTest {
        assertEquals(Outcome.Created, uploader.upload(request(name = "IMG_1.HEIC"), open()))
        assertEquals(content, fake.stored.single().bytes.toString())
        assertEquals("IMG_1.HEIC", fake.stored.single().name)
        assertEquals(5, fake.requests.count { it.startsWith("PUT") })
        assertFalse(fake.starts.single().has("manual"))
    }

    @Test
    fun `resumes where the server stopped`() = runTest {
        fake.uploads["old"] = FakeServer.Upload("a.jpg", content.length.toLong(), hashOf(content))
            .apply { bytes.write(content.take(10).toByteArray()) }
        assertEquals(Outcome.Created, uploader.upload(request(), open()))
        assertEquals(content, fake.stored.single().bytes.toString())
        assertEquals(2, fake.requests.count { it.startsWith("PUT") })
    }

    @Test
    fun `a 409 moves to the offset the server names`() = runTest {
        fake.overrides += "PUT" to MockResponse.Builder().code(409)
            .addHeader("Content-Type", "application/json").body("""{"error":"photos.wrongOffset","offset":0}""").build()
        assertEquals(Outcome.Created, uploader.upload(request(), open()))
        assertEquals(content, fake.stored.single().bytes.toString())
    }

    @Test
    fun `duplicate and deleted files are not sent`() = runTest {
        fake.assets += hashOf(content)
        assertEquals(Outcome.Duplicate, uploader.upload(request(), open()))
        fake.assets.clear()
        fake.deleted += hashOf(content)
        assertEquals(Outcome.Deleted, uploader.upload(request(), open()))
        assertEquals(0, fake.requests.count { it.startsWith("PUT") })
    }

    @Test
    fun `the manual flag brings a deleted file back`() = runTest {
        fake.deleted += hashOf(content)
        assertEquals(Outcome.Created, uploader.upload(request().copy(manual = true), open()))
        assertEquals(true, fake.starts.single().getBoolean("manual"))
    }

    @Test
    fun `temporary failures are retried and a forgotten upload restarts`() = runTest {
        fake.overrides += "PUT" to fake.error(502, "x")
        fake.overrides += "PUT" to fake.error(404, "photos.uploadNotFound")
        assertEquals(Outcome.Created, uploader.upload(request(), open()))
        assertEquals(content, fake.stored.single().bytes.toString())
        assertEquals(2, fake.starts.size)
    }

    @Test
    fun `a file that changed is reported`() {
        assertThrows(FileChanged::class.java) {
            runTest { uploader.upload(request(), open("0123456789abcdef?")) }
        }
        assertThrows(FileChanged::class.java) {
            runTest { uploader.upload(request("other content here"), open("short")) }
        }
    }

    @Test
    fun `cloudflare access is recognised by redirect and by login page`() {
        val redirect = MockResponse.Builder().code(302)
            .addHeader("Location", "https://team.cloudflareaccess.com/cdn-cgi/access/login/x").build()
        val page = MockResponse.Builder().code(200).addHeader("Content-Type", "text/html").body("<html></html>").build()
        for (answer in listOf(redirect, page)) {
            fake.overrides += "POST devices/claim" to answer
            assertThrows(ApiException.AccessLogin::class.java) { runTest { fake.api.claim("CODE", "phone") } }
        }
    }

    @Test
    fun `token and service token travel as headers`() = runTest {
        PhotosApi(Connection(fake.origin, "secret", "id.access", "shh")).check(emptyList())
        val headers = fake.server.takeRequest().headers
        assertEquals("Bearer secret", headers["Authorization"])
        assertEquals("id.access", headers["CF-Access-Client-Id"])
        assertEquals("shh", headers["CF-Access-Client-Secret"])
    }

    @Test
    fun `public http is refused before anything is sent`() {
        assertThrows(ApiException.Insecure::class.java) {
            runTest { PhotosApi(Connection("http://sbase.example.com", "t")).check(emptyList()) }
        }
    }
}
