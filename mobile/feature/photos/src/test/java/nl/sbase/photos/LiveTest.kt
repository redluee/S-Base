package nl.sbase.photos

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.sbase.core.app.Core
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Outbox
import nl.sbase.photos.event.shareOf
import nl.sbase.photos.upload.UploadItem
import nl.sbase.photos.upload.UploadQueue
import nl.sbase.photos.upload.UploadState
import nl.sbase.photos.upload.Uploader
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Uploads photos to a real server and sends every kind of change, comparing what the app showed with the outcome. */
@RunWith(RobolectricTestRunner::class)
class LiveTest {
    private lateinit var core: Core
    private val mine = mutableSetOf<String>()

    private fun picture(): ByteArray {
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Random.nextInt()) }
        // Anything after the end of a JPEG is ignored by readers, and makes every file unique.
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() + UUID.randomUUID().toString().toByteArray()
    }

    private suspend fun upload(times: List<String>, eventId: String? = null) {
        val files = times.associate { UUID.randomUUID().toString() to (it to picture()) }
        val queue = UploadQueue(File(core.context.cacheDir, "live-queue-${UUID.randomUUID()}"), core.scope)
        queue.add(files.map { (id, file) -> UploadItem(id, "o", id, "test-$id.jpg", file.second.size.toLong(), Instant.parse(file.first).toEpochMilli(), eventId) })
        val uploader = Uploader(core.api, queue, { item, offset -> files.getValue(item.id).second.inputStream().also { it.skip(offset) } })
        for (id in files.keys) {
            uploader.send(id)
            assertEquals(queue.find(id)?.error, UploadState.Done, queue.find(id)?.state)
        }
    }

    private fun AssetPage.own() = assets.filter { it.id in mine }.map { it.copy(deletedAt = it.deletedAt?.let { "x" }, status = "") }
    private suspend fun <T : Any> fetch(doc: nl.sbase.core.store.Doc<T>): T {
        core.store.refresh(doc)?.let { throw it }
        return core.store.peek(doc)!!
    }

    private suspend fun real(key: String) = core.store.realKey(key).first()

    /** Sends [changes] and checks that each of [docs] already showed what the server says afterwards. */
    private suspend fun send(changes: List<Change>, vararg docs: Pair<nl.sbase.core.store.Doc<*>, (Any) -> Any?>) {
        for ((doc, _) in docs) fetch(doc)
        changes.forEach { core.store.submit(it) }
        val shown = docs.map { (doc, view) -> view(core.store.peek(doc)!!) }
        flush(changes.first().kind)
        docs.forEachIndexed { index, (doc, view) -> assertEquals("${changes.first().kind} ${doc.path}", shown[index], view(fetch(doc))) }
    }

    private suspend fun flush(step: String) {
        withTimeout(60_000) { Outbox(core.api, core.store).flush() }
        val left = core.store.pending.first()
        assertTrue("$step: ${left.map { it.change.kind + " " + it.row.error }}", left.isEmpty())
    }

    private fun page(query: AssetQuery): Pair<nl.sbase.core.store.Doc<*>, (Any) -> Any?> = PhotoDocs.assets(query) to { (it as AssetPage).let { page -> page.own() to page.total } }

    @Test fun `every document and every change`() = runBlocking {
        core = liveCore()
        // Far from what anybody else puts there.
        val days = listOf("2031-03-01T10:00:00Z", "2031-03-01T11:00:00Z", "2031-03-02T10:00:00Z", "2031-03-02T12:00:00Z")
        val month = AssetQuery(month = "2031-03")
        val trash = AssetQuery(trash = true)
        upload(days)
        val uploaded = fetch(PhotoDocs.assets(month)).assets
        mine += uploaded.map { it.id }
        try {
            assertEquals(4, uploaded.size)
            suspend fun all() = fetch(PhotoDocs.assets(month)).assets.filter { it.id in mine }.sortedBy { it.takenAt }
            for (doc in PhotosFeature().prefetch() + listOf(PhotoDocs.reviews, PhotoDocs.status, PhotoDocs.devices, PhotoDocs.search("strand"), PhotoDocs.assets(AssetQuery(noPlace = true)), PhotoDocs.detail(uploaded[0].id))) fetch(doc)

            send(PhotoChanges.favorite(all().take(2), true), page(AssetQuery(favorite = true)), page(month))
            send(PhotoChanges.favorite(all().take(2), false), page(AssetQuery(favorite = true)))
            send(listOf(PhotoChanges.date(all()[0], "2031-03-01T09:30:00")), page(month), PhotoDocs.detail(all()[0].id) to { (it as Detail).takenAt })

            val placeKey = PhotoChanges.newKey()
            val own = Place(name = "Testplek ${Random.nextInt(100_000)}", lat = 52.0, lon = 5.0, custom = true)
            core.store.submit(PhotoChanges.createPlace(own, placeKey))
            PhotoChanges.place(all(), PlaceRef(placeKey, own.name)).forEach { core.store.submit(it) }
            flush("place")
            val placeId = real(placeKey)
            assertEquals(4, fetch(PhotoDocs.assets(AssetQuery(placeId = placeId))).total)
            send(listOf(PhotoChanges.updatePlace(placeId, own.name + "b", 53.0, 5.5)), PhotoDocs.places to { places -> (places as List<*>).first { (it as Place).id == placeId }.let { (it as Place).copy(cover = null) } }, page(AssetQuery(placeId = placeId)))
            send(PhotoChanges.place(all().take(1), null), page(AssetQuery(placeId = placeId)), page(month))
            send(listOf(PhotoChanges.deletePlace(placeId)), PhotoDocs.places to { places -> (places as List<*>).none { (it as Place).id == placeId } }, page(month))

            val key = PhotoChanges.newKey()
            PhotoChanges.createEvent("Test moment", all(), key).forEach { core.store.submit(it) }
            // Renamed and filled before the server ever heard of it.
            core.store.submit(PhotoChanges.rename(key, "Test anders"))
            flush("create event")
            val eventId = real(key)
            val event = PhotoDocs.event(eventId)
            val look: (Any) -> Any? = { value -> (value as Event).copy(cover = null, people = emptyList()) to value.cover?.id }
            assertEquals("Test anders" to 4, fetch(event).let { it.title to it.count })
            send(listOf(PhotoChanges.cover(eventId, all()[2])), event to look)
            upload(listOf("2031-03-02T13:00:00Z"), eventId)
            mine += fetch(PhotoDocs.assets(AssetQuery(eventId = eventId))).assets.map { it.id }
            assertEquals(5, mine.size)
            send(PhotoChanges.move(all().takeLast(1), null), event to { value -> (value as Event).count }, page(AssetQuery(eventId = eventId)))
            val splitKey = PhotoChanges.newKey()
            send(listOf(PhotoChanges.split(fetch(event), all().filter { it.eventId == eventId }, "2031-03-02T00:00:00", splitKey)!!), event to look, page(AssetQuery(eventId = eventId)))
            val other = fetch(PhotoDocs.event(real(splitKey)))
            assertEquals(2, other.count)
            fetch(PhotoDocs.timeline())
            send(
                listOf(PhotoChanges.merge(fetch(event), other, all().filter { it.eventId == other.id })), event to look, page(AssetQuery(eventId = eventId)),
                PhotoDocs.timeline() to { value -> (value as Timeline).chapters.filter { it.event?.id == eventId || it.event?.id == other.id }.map { it.event?.count } },
            )

            val path = "/photos/events/$eventId/share"
            assertNotNull(shareOf(core.api.request("PUT", path, body("allowUpload" to true, "allowDownload" to false, "expires" to true)))?.expiresAt)
            core.store.invalidate(PHOTOS)
            val share = shareOf(fetch(PhotoDocs.share(eventId)))!!
            assertTrue(shareOf(core.api.request("POST", "$path/renew"))!!.token != share.token)
            core.api.request("DELETE", path)
            assertEquals(null, shareOf(fetch(PhotoDocs.share(eventId))))

            send(listOf(PhotoChanges.deleteEvent(fetch(event))), page(month), PhotoDocs.timeline() to { value -> (value as Timeline).chapters.none { it.event?.id == eventId } })
            val doubtful = PhotoChanges.newKey()
            PhotoChanges.createEvent("Test weg", all().take(2), doubtful).forEach { core.store.submit(it) }
            flush("second event")
            send(listOf(PhotoChanges.dismiss(fetch(PhotoDocs.event(real(doubtful))))), page(month))

            send(PhotoChanges.trash(all().take(3)), page(month), page(trash), PhotoDocs.months to { months -> (months as List<*>).filter { (it as MonthCount).month == "2031-03" } })
            val bin = fetch(PhotoDocs.assets(trash)).assets.filter { it.id in mine }
            assertEquals(3, bin.size)
            send(PhotoChanges.restore(bin.take(1)), page(month), page(trash))
            send(PhotoChanges.purge(bin.drop(1)), page(trash))
            if (fetch(PhotoDocs.assets(trash)).assets.isEmpty()) send(listOf(PhotoChanges.emptyTrash()), page(trash))

            val code = core.api.call<PairingCode>("POST", "/photos/devices/pairing")
            assertTrue(code.code.isNotEmpty())
            core.api.request("POST", "/photos/jobs/retry")
            unknown()
        } finally {
            for (chapter in fetch(PhotoDocs.timeline()).chapters) chapter.event?.takeIf { it.title.startsWith("Test ") }?.let { core.api.request("DELETE", "/photos/events/${it.id}") }
            val rest = fetch(PhotoDocs.assets(month)).assets.filter { it.id in mine }
            if (rest.isNotEmpty()) core.api.request("POST", "/photos/assets/bulk", body("ids" to rest.map { it.id }, "action" to "trash"))
            val bin = fetch(PhotoDocs.assets(trash)).assets.filter { it.id in mine }
            if (bin.isNotEmpty()) core.api.request("POST", "/photos/assets/bulk", body("ids" to bin.map { it.id }, "action" to "purge"))
        }
    }

    /** Faces only come from the worker. The server understands these, as it says that the person or face is unknown. */
    private suspend fun unknown() {
        val (one, two) = Person(UUID.randomUUID().toString(), "A") to Person(UUID.randomUUID().toString(), "B")
        val face = UUID.randomUUID().toString()
        val changes = listOf(
            PhotoChanges.namePerson(one.id, "C"), PhotoChanges.hidePerson(one.id, true), PhotoChanges.personCover(one.id, face), PhotoChanges.mergePeople(one, two),
            PhotoChanges.answerFace(Review(ReviewFace(face, "a", ""), one), true), PhotoChanges.assignFace(face, one), PhotoChanges.assignFace(face, null, "D"),
            PhotoChanges.assignFace(face, null), PhotoChanges.removeDevice(UUID.randomUUID().toString()),
        )
        for (change in changes) try {
            core.api.request(change.method, change.path, change.body)
            fail("${change.kind} was accepted")
        } catch (error: ApiException) {
            assertEquals("${change.kind} ${error.key}", 404, error.status)
        }
    }
}
