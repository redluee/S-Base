package nl.sbase.momenten

import kotlinx.coroutines.test.runTest
import nl.sbase.momenten.data.ManualEntity
import nl.sbase.momenten.data.ManualState
import nl.sbase.momenten.data.UploadEntity
import nl.sbase.momenten.data.UploadState
import nl.sbase.momenten.upload.BackupEngine
import nl.sbase.momenten.upload.FileSource
import nl.sbase.momenten.upload.ManualFiles
import nl.sbase.momenten.upload.ManualQueue
import nl.sbase.momenten.upload.ManualStore
import nl.sbase.momenten.upload.StopReason
import nl.sbase.momenten.upload.UploadStore
import nl.sbase.momenten.upload.Uploader
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException

class EngineTest {
    private val fake = FakeServer()
    private val contents = HashMap<String, String>()
    private val uploader = Uploader(fake.api, backoff = {})

    private val store = object : UploadStore {
        val items = LinkedHashMap<Long, UploadEntity>()
        override suspend fun queue(includeVideos: Boolean, limit: Int) = items.values
            .filter { it.state == UploadState.PENDING && (includeVideos || !it.video) }
            .sortedByDescending { it.takenAt }.take(limit)

        override suspend fun save(item: UploadEntity) {
            items[item.mediaId] = item
        }

        override suspend fun remove(mediaId: Long) {
            items.remove(mediaId)
        }
    }

    private val files = FileSource { item, offset ->
        val text = contents["${item.mediaId}"] ?: throw FileNotFoundException()
        text.substring(offset.toInt()).byteInputStream()
    }

    private val manualStore = object : ManualStore {
        val items = LinkedHashMap<String, ManualEntity>()
        val safe = ArrayList<Long>()
        override suspend fun pending() = items.values.filter { it.state == ManualState.PENDING }
        override suspend fun save(item: ManualEntity) {
            items[item.key] = item
        }

        override suspend fun markSafe(mediaId: Long, sha256: String, size: Long, at: Long) {
            safe += mediaId
        }
    }

    private val discarded = ArrayList<String>()
    private val manualFiles = object : ManualFiles {
        override fun open(item: ManualEntity, offset: Long) =
            (contents[item.key] ?: throw FileNotFoundException()).substring(offset.toInt()).byteInputStream()

        override fun discard(item: ManualEntity) {
            discarded += item.key
        }
    }

    @After
    fun close() = fake.close()

    private fun add(id: Long, content: String?, video: Boolean = false, name: String = "IMG_$id.jpg") {
        store.items[id] = item(id, content ?: "gone", name, video)
        if (content != null) contents["$id"] = content
    }

    private fun pick(key: String, content: String?, mediaId: Long? = null, name: String = "$key.jpg", mobile: Boolean = false) {
        manualStore.items[key] = ManualEntity(key, mediaId, null, name, null, video = false, mobileOk = mobile)
        if (content != null) contents[key] = content
    }

    private fun engine(videos: Boolean = true, between: suspend () -> Unit = {}) = BackupEngine(
        fake.api, store, files, mapOf(1L to "Camera"), uploader, includeVideos = { videos }, between = between,
    )

    private fun queue(allowed: (ManualEntity) -> Boolean = { true }) =
        ManualQueue(manualStore, manualFiles, uploader, allowed)

    private fun state(id: Long) = store.items[id]?.state

    @Test
    fun `newest first, duplicates and deletions on the server are respected, vanished files skipped`() = runTest {
        add(1, "old photo")
        add(2, "already there")
        add(3, "deleted on server")
        add(4, null)
        add(5, "newest photo")
        fake.assets += hashOf("already there")
        fake.deleted += hashOf("deleted on server")

        val result = engine().run(5)

        assertEquals(null, result.stopped)
        assertEquals(2, result.uploaded)
        assertEquals(listOf("IMG_5.jpg", "IMG_1.jpg"), fake.stored.map { it.name })
        assertEquals(UploadState.DUPLICATE, state(2))
        // check() reports tombstones as known, so the file is simply not sent again.
        assertEquals(UploadState.DUPLICATE, state(3))
        assertEquals(null, state(4))
        assertEquals("Camera", fake.starts.first().getString("folder"))
    }

    @Test
    fun `heic and mov go up unchanged and videos can be held back`() = runTest {
        add(1, "heic-bytes", name = "IMG_1.HEIC")
        add(2, "mov-bytes", video = true, name = "IMG_1.MOV")
        engine(videos = false).run(1)
        assertEquals(listOf("IMG_1.HEIC"), fake.stored.map { it.name })
        assertEquals(UploadState.PENDING, state(2))
        engine().run(1)
        assertEquals(listOf("heic-bytes", "mov-bytes"), fake.stored.map { it.bytes.toString() })
    }

    @Test
    fun `a revoked token and a full disk end the run, a refused file does not`() = runTest {
        add(1, "one")
        add(2, "two")
        fake.overrides += "POST uploads/check" to fake.error(401, "common.unauthorized")
        assertEquals(StopReason.AUTH, engine().run(2).stopped)

        fake.overrides += "POST uploads" to fake.error(415, "photos.unsupportedType")
        fake.overrides += "PUT" to fake.error(507, "photos.storageFull")
        // The exact path "uploads/check" also starts with "POST uploads", so let it pass first.
        store.items.values.toList().forEach { store.items[it.mediaId] = it.copy(sha256 = hashOf(contents["${it.mediaId}"]!!), hashedSize = it.size) }
        fake.overrides.add(0, "POST uploads/check" to okCheck())
        val result = engine().run(2)
        assertEquals(StopReason.STORAGE_FULL, result.stopped)
        assertEquals(UploadState.FAILED, state(2))
        assertEquals("photos.unsupportedType", store.items[2]!!.error)
        assertEquals(UploadState.PENDING, state(1))

        fake.overrides += "POST uploads" to fake.error(503, "photos.storageUnavailable")
        fake.overrides.add(0, "POST uploads/check" to okCheck())
        assertEquals(StopReason.STORAGE_UNAVAILABLE, engine().run(1).stopped)
    }

    private fun okCheck() = mockwebserver3.MockResponse.Builder()
        .addHeader("Content-Type", "application/json").body("""{"known":[]}""").build()

    @Test
    fun `the same content picked twice is sent once`() = runTest {
        pick("a", "same bytes", mediaId = 1)
        pick("b", "same bytes", mediaId = 2)
        queue().drain()
        assertEquals(1, fake.stored.size)
        assertEquals(1, fake.starts.size)
        assertEquals(ManualState.SENT, manualStore.items["a"]!!.state)
        assertEquals(ManualState.EXISTED, manualStore.items["b"]!!.state)
        assertEquals(listOf(1L, 2L), manualStore.safe)
        assertEquals(listOf("a", "b"), discarded)
    }

    @Test
    fun `picked files ask the server directly with the manual flag`() = runTest {
        pick("kept", "on server")
        pick("removed", "was deleted")
        fake.assets += hashOf("on server")
        fake.deleted += hashOf("was deleted")
        queue().drain()
        assertEquals(ManualState.EXISTED, manualStore.items["kept"]!!.state)
        assertEquals(ManualState.SENT, manualStore.items["removed"]!!.state)
        assertTrue(fake.starts.all { it.getBoolean("manual") })
        assertEquals(0, fake.requests.count { it == "POST uploads/check" })
    }

    @Test
    fun `picked files wait for wifi unless mobile data was allowed, and failures are kept`() = runTest {
        pick("wifi", "a")
        pick("mobile", "b", mobile = true)
        pick("missing", null, mobile = true)
        queue { it.mobileOk }.drain()
        assertEquals(ManualState.PENDING, manualStore.items["wifi"]!!.state)
        assertEquals(ManualState.SENT, manualStore.items["mobile"]!!.state)
        assertEquals(ManualState.FAILED, manualStore.items["missing"]!!.state)
    }

    @Test
    fun `backup and picked files never send the same content twice`() = runTest {
        add(1, "shared content")
        add(2, "only backup")
        pick("media:1", "shared content", mediaId = 1)
        val manual = queue()
        val result = engine(between = { manual.drain() }).run(2)
        assertEquals(null, result.stopped)
        assertEquals(2, fake.stored.size)
        assertEquals(ManualState.SENT, manualStore.items["media:1"]!!.state)
        assertEquals(UploadState.DUPLICATE, state(1))
    }
}
