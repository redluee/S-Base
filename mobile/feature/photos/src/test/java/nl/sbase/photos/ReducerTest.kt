package nl.sbase.photos

import androidx.test.core.app.ApplicationProvider
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.text.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReducerTest {
    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun <T : Any> T?.after(doc: Doc<T>, vararg changes: Change): T? = changes.fold(this) { value, change -> doc.reduce(value, change) }
    private fun page(assets: List<Asset>, next: String? = null, total: Int = assets.size) = AssetPage(assets.sortedWith(newestFirst), next, total)
    private val trip = FakeLibrary.trip
    private val inTrip = PhotoDocs.assets(AssetQuery(eventId = "e1"))

    @Test fun `a deleted photo leaves every list and comes back from the trash`() {
        val gone = PhotoChanges.trash(listOf(trip[0])).single()
        assertEquals(25, page(trip).after(inTrip, gone)?.total)
        val trash = PhotoDocs.assets(AssetQuery(trash = true))
        val bin = page(emptyList()).after(trash, gone)!!
        assertEquals(listOf(trip[0].id), bin.assets.map { it.id })
        assertEquals(0, bin.after(trash, PhotoChanges.restore(bin.assets).single())?.total)
        assertEquals(25, FakeLibrary.timeline.after(PhotoDocs.timeline(), gone)?.chapters?.first()?.event?.count)
        assertEquals(listOf(MonthCount("2026-08", 1)), listOf(MonthCount("2026-08", 2)).after(PhotoDocs.months, gone))
        assertEquals(19, FakeLibrary.places.after(PhotoDocs.places, gone)?.first()?.count)
        assertEquals(26, page(trip).after(inTrip, gone, PhotoChanges.restore(listOf(trip[0].copy(deletedAt = "x"))).single())?.total)
        assertEquals(0, bin.after(trash, PhotoChanges.emptyTrash())?.total)
    }

    @Test fun `stars come and go`() {
        val stars = PhotoDocs.assets(AssetQuery(favorite = true))
        val one = page(emptyList()).after(stars, PhotoChanges.favorite(listOf(trip[0]), true).single())
        assertEquals(1, one?.total)
        assertEquals(0, one.after(stars, PhotoChanges.favorite(one!!.assets, false).single())?.total)
    }

    @Test fun `a photo on a later page does not appear on the first`() {
        val cursor = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("${trip[20].takenAt}|${trip[20].id}".toByteArray())
        val first = page(trip.drop(20), cursor, 26)
        val older = trip[0].copy(id = "new", eventId = null)
        val change = PhotoChanges.move(listOf(older), "e1").single()
        val after = first.after(inTrip, change)!!
        assertEquals(6, after.assets.size)
        assertEquals(27, after.total)
    }

    @Test fun `a new moment exists before the server knows it`() {
        val photos = FakeLibrary.loose.take(3)
        val key = PhotoChanges.newKey()
        val change = PhotoChanges.createEvent(" Strand ", photos, key).single()
        assertEquals("Strand", null.after(PhotoDocs.event(key), change)?.title)
        assertEquals(3, null.after(PhotoDocs.assets(AssetQuery(eventId = key)), change)?.total)
        val chapters = FakeLibrary.timeline.after(PhotoDocs.timeline(), change)!!.chapters
        assertEquals(listOf("e1", null, key, "e2"), chapters.map { it.event?.id })
        assertEquals(10, chapters[1].count)
        assertEquals(mapOf(key to "id"), change.learn)
    }

    @Test fun `large selections travel in parts`() {
        val many = (0 until 900).map { trip[0].copy(id = "m$it") }
        assertEquals(listOf(400, 400, 100), PhotoChanges.trash(many).map { it.arg<List<Asset>>("assets")!!.size })
        assertEquals(listOf(PhotoChanges.EVENT_CREATE, PhotoChanges.MOVE, PhotoChanges.MOVE), PhotoChanges.createEvent("x", many, "-1").map { it.kind })
    }

    @Test fun `splitting and merging a moment`() {
        val event = FakeLibrary.event
        assertNull(PhotoChanges.split(event, trip, trip.first().takenAt))
        val key = PhotoChanges.newKey()
        val split = PhotoChanges.split(event, trip, "2026-08-15T00:00:00", key)!!
        assertEquals(11, event.after(PhotoDocs.event("e1"), split)?.count)
        assertEquals(15, null.after(PhotoDocs.event(key), split)?.count)
        assertEquals(11, page(trip).after(inTrip, split)?.total)
        assertEquals(15, null.after(PhotoDocs.assets(AssetQuery(eventId = key)), split)?.total)
        assertEquals(listOf(key, "e1", null, "e2"), FakeLibrary.timeline.after(PhotoDocs.timeline(), split)!!.chapters.map { it.event?.id })
        val merge = PhotoChanges.merge(event, FakeLibrary.suggested)
        assertEquals(34, event.after(PhotoDocs.event("e1"), merge)?.count)
        // It now began in July, before the loose photos.
        assertEquals(listOf(null, "e1"), FakeLibrary.timeline.after(PhotoDocs.timeline(), merge)!!.chapters.map { it.event?.id })
    }

    @Test fun `deleting a moment keeps its photos`() {
        val change = PhotoChanges.deleteEvent(FakeLibrary.event)
        val chapter = FakeLibrary.timeline.after(PhotoDocs.timeline(), change)!!.chapters.first()
        assertEquals("everyday" to 26, chapter.type to chapter.count)
        assertNull(FakeLibrary.detail.after(PhotoDocs.detail("a3"), change)?.event)
    }

    @Test fun `names and faces`() {
        val people = FakeLibrary.people
        assertEquals("Kim", people.after(PhotoDocs.people, PhotoChanges.namePerson("h4", " Kim "))!!.first { it.id == "h4" }.name)
        val merged = people.after(PhotoDocs.people, PhotoChanges.mergePeople(people[0], people[1]))!!
        assertEquals(79, merged.first().count)
        val review = Review(ReviewFace("f9", "a3", "2026-08-14T10:00:00"), people[1])
        val yes = PhotoChanges.answerFace(review, true)
        assertEquals("Noor", FakeLibrary.detail.after(PhotoDocs.detail("a3"), yes)!!.faces.last().person?.name)
        assertEquals(Reviews(emptyList(), 4), Reviews(listOf(review), 5).after(PhotoDocs.reviews, yes))
        // Nobody is on a photo twice.
        val moved = FakeLibrary.detail.after(PhotoDocs.detail("a3"), PhotoChanges.assignFace("f9", people[0]))!!
        assertEquals(listOf(null, "Sam"), moved.faces.map { it.person?.name })
    }
}
