package nl.sbase.photos

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.test.core.app.ApplicationProvider
import java.security.MessageDigest
import java.time.Instant
import nl.sbase.core.text.Lang
import nl.sbase.photos.event.shareOf
import nl.sbase.photos.timeline.MonthPlaces
import nl.sbase.photos.viewer.Pull
import nl.sbase.photos.viewer.Zoom
import nl.sbase.photos.viewer.fitted
import nl.sbase.photos.viewer.keepShown
import nl.sbase.photos.viewer.pullOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Mirrors the tests of the web app where a rule was ported. */
@RunWith(RobolectricTestRunner::class)
class RulesTest {
    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun event(start: String, end: String, places: List<String> = listOf("Utrecht"), title: String = "", status: String = "confirmed") =
        PhotoText.title(Event("e", title, status, start, end, places = places))

    @Test fun titles() {
        assertEquals("Zomer", event("2026-07-13T10:00:00", "2026-07-24T10:00:00", listOf("Rome"), " Zomer "))
        assertEquals("Avond in Utrecht", event("2026-10-10T19:00:00", "2026-10-10T23:00:00"))
        assertEquals("Dag in Utrecht", event("2026-10-10T11:00:00", "2026-10-10T15:00:00"))
        assertEquals("Avond in Utrecht", event("2026-10-10T19:00:00", "2026-10-10T23:00:00", title = "Utrecht", status = "suggested"))
        assertEquals("Utrecht", event("2026-10-10T19:00:00", "2026-10-10T23:00:00", title = "Utrecht"))
        assertEquals("Weekend in Sneek", event("2026-09-05T10:00:00", "2026-09-06T18:00:00", listOf("Sneek")))
        assertEquals("Reis naar Rome", event("2026-07-24T10:00:00", "2026-07-13T10:00:00", listOf("Rome")))
        assertEquals("Moment van 10 oktober", event("2026-10-10T11:00:00", "2026-10-10T15:00:00", emptyList()))
        assertEquals("3 dagen vanaf 10 oktober", event("2026-10-10T11:00:00", "2026-10-12T15:00:00", emptyList()))
    }

    @Test fun `dates and sizes`() {
        assertEquals("14 - 16 augustus 2026", PhotoText.range("2026-08-16T10:00:00", "2026-08-14T10:00:00"))
        assertEquals("30 juli - 2 augustus 2026", PhotoText.range("2026-07-30", "2026-08-02"))
        assertEquals("1:13", PhotoText.duration(73_000))
        assertEquals("1:00:05", PhotoText.duration(3_605_000))
        assertEquals(listOf("0 B", "1,5 GB", "2 TB"), listOf(PhotoText.bytes(0), PhotoText.bytes(1_500_000_000), PhotoText.bytes(2_000_000_000_000)))
        val now = Instant.parse("2026-08-10T12:00:00Z")
        assertEquals(30, trashDaysLeft(null, now))
        assertEquals(1, trashDaysLeft("2026-07-12T10:00:00Z", now))
        assertEquals(21, trashDaysLeft("2026-08-01T10:00:00Z", now))
    }

    @Test fun sharing() {
        val url = shareUrl("https://example.test", "abc")
        assertEquals("https://example.test/m/abc", url)
        assertTrue("zet die van jou erbij" in shareMessage("Rome", url, true))
        assertFalse("erbij" in shareMessage("Rome", url, false))
        assertEquals("https://wa.me/?text=a%20%26%20b%3F", whatsappUrl("a & b?"))
        assertNull(shareOf(kotlinx.serialization.json.JsonNull))
    }

    @Test fun pairing() {
        assertEquals("sbasefoto://pair?url=https%3A%2F%2Fphotos.example.test&code=AB12CD34", pairingUri("https://photos.example.test", "AB12CD34"))
        assertEquals("http://100.64.0.1:3000", serverAddress("100.64.0.1:3000/x"))
        assertEquals("https://server.example.test", serverAddress("server.example.test"))
        assertEquals("http://server:3000", serverAddress("http://server:3000/"))
        assertNull(serverAddress("  "))
        val at = "2026-01-01T10:10:00.000Z"
        assertEquals("9:05", countdown(at, Instant.parse("2026-01-01T10:00:55Z").toEpochMilli()))
        assertEquals("0:00", countdown(at, Instant.parse("2026-01-01T11:00:00Z").toEpochMilli()))
    }

    @Test fun people() {
        assertTrue(sameName("Zoë", " zoë "))
        assertFalse(sameName(null, ""))
        val people = listOf(Person("1", "Joanne", count = 2), Person("2", "Anna", count = 5), Person("3", null, count = 9))
        assertEquals(listOf("Anna", "Joanne"), matchPeople(people, "an").map { it.name })
    }

    @Test fun search() {
        assertEquals("rood blauwe auto", withColor("blauwe auto blauw", "rood"))
        assertEquals("geel", withColor("", "geel"))
        val found = listOf(Place("1", "Utrecht"))
        assertEquals(1, placeChoices(found, "utrecht", "utrecht").size)
        assertEquals("Oma", placeChoices(found, "Oma", "Oma").last().name)
        assertEquals(1, placeChoices(found, "Oma", "Om").size)
    }

    /** The hashes come from the library of the web app, for the same mask. */
    @Test fun `codes are the ones the web app draws`() {
        fun hash(text: String, mask: Int) = Qr.of(text, mask).let { code ->
            val bits = buildString { for (y in 0 until code.size) for (x in 0 until code.size) append(if (code[x, y]) '1' else '0') }
            MessageDigest.getInstance("SHA-256").digest(bits.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
        }
        assertEquals("4108ae0bd9b56c15", hash("hallo", 2))
        assertEquals("797af12a899a7ed2", hash("https://example.com/m/abcdefghijklmnopqrstuvwx", 2))
        assertEquals("315b7b7d7116eef4", hash("sbasefoto://pair?url=https%3A%2F%2Fphotos.example.com&code=ABCD-1234-EFGH-5678-abcdefghijkl", 2))
        assertEquals("1b0ce35009886d14", hash("x".repeat(300), 0))
    }

    @Test fun map() {
        assertEquals(500f, project(0.0, 0.0).x, 0.01f)
        val (lat, lon) = unproject(project(52.09, 5.12))
        assertEquals(52.09, lat, 0.01)
        assertEquals(5.12, lon, 0.01)
        val size = Size(400f, 800f)
        val view = fitView(listOf(Offset(500f, 300f), Offset(520f, 330f)), size, 40f, 200f)
        for (point in listOf(Offset(500f, 300f), Offset(520f, 330f))) view.toScreen(point).let { assertTrue(it.x in 0f..400f && it.y in 0f..800f) }
        val at = Offset(100f, 200f)
        assertEquals(0f, (view.toWorld(at) - zoomMap(view, 2f, at, size).toWorld(at)).getDistance(), 0.01f)
        assertEquals(0.8f, clampView(MapView(0.01f, 5f, 5f), size).scale, 0.001f)
        val pins = listOf(Pin("a", Offset(10f, 10f), 1), Pin("b", Offset(11f, 10f), 5), Pin("c", Offset(90f, 10f), 2))
        assertEquals(listOf("b" to 6, "c" to 2), clusterPins(pins, 1f, 20f).map { it.key to it.count })
        assertEquals(3, clusterPins(pins, 50f, 20f).size)
    }

    @Test fun selecting() {
        val order = listOf("a", "b", "c", "d")
        assertEquals(setOf("x", "b", "c"), dragSelection(setOf("x"), order, 2, 1, true))
        assertEquals(setOf("a"), dragSelection(setOf("a", "b", "c"), order, 1, 9, false))
    }

    @Test fun stories() {
        val stories = flashbackStories(FakeLibrary.flashbacks)
        var state = StoryState().copy(loading = false)
        state = state.tick(stories, 5_000)
        assertEquals(0 to 1, state.story to state.item)
        assertTrue(state.loading)
        assertEquals(state, state.tick(stories, 9_000))
        assertEquals(1 to 0, state.nextStory(stories).let { it.story to it.item })
        assertTrue(StoryState(story = 1, item = 2).next(stories).done)
        assertEquals(0 to 0, StoryState(story = 1).previous().let { it.story to it.item })
        assertEquals(73_000L, storyDuration(stories[0].assets[4]))
    }

    @Test fun viewer() {
        val stage = Size(400f, 800f)
        assertEquals(Size(400f, 300f), fitted(stage, 4000, 3000))
        assertEquals(Zoom(), Zoom(0.5f, Offset(40f, 40f)).clamp(stage, stage))
        assertEquals(Zoom(2f, Offset(200f, 0f)), Zoom(2f, Offset(900f, 50f)).clamp(stage, Size(400f, 300f)))
        assertEquals(Pull.Close, pullOf(200f, 0f, 800f))
        assertEquals(Pull.Close, pullOf(20f, 2_000f, 800f))
        assertEquals(Pull.Details, pullOf(-120f, 0f, 800f))
        assertNull(pullOf(20f, 0f, 800f))
    }

    /** Taking away a star in the favourites keeps the photo on screen until the viewer closes; a deleted one goes. */
    @Test fun `the viewer keeps what it shows`() {
        val (a, b, c) = FakeLibrary.all.take(3)
        assertEquals(listOf(a, b, c), keepShown(listOf(a, b, c), listOf(a, c), emptySet()))
        assertEquals(listOf(a, c), keepShown(listOf(a, b, c), listOf(a, c), setOf(b.id)))
    }

    @Test fun `the grid of all photos`() {
        val photos = (0..40).map { FakeLibrary.all[it % FakeLibrary.all.size].copy(id = "p$it") }
        for (count in 0..40) assertEquals(photos.take(count), justify(photos.take(count), 380f, 118f).flatMap { row -> row.tiles.map { it.asset } })
        val places = MonthPlaces(listOf(MonthCount("2026-08", 3), MonthCount("2026-07", 2)))
        assertEquals(7, places.total)
        assertEquals(4, places.startOf("2026-07"))
        assertEquals(listOf(0, 0, 1, 1), listOf(0, 3, 4, 6).map(places::indexAt))
        assertEquals(listOf("2026-08-14", "2026-08-15", "2026-08-16"), eventDays(FakeLibrary.trip).map { it.date })
    }

    private fun sized(id: String, width: Int, height: Int) = FakeLibrary.all.first().copy(id = id, width = width, height = height)

    @Test fun `rows of photos fill the width`() {
        val assets = (0 until 20).map { if (it % 3 == 0) sized("$it", 800, 1200) else sized("$it", 1200, 800) }
        val rows = justify(assets, 1000f, 160f)
        for (row in rows.dropLast(1)) {
            assertEquals(1000f, row.tiles.map { it.width }.sum() + GRID_GAP * (row.tiles.size - 1), 0.01f)
            assertTrue(row.height <= 160f)
        }
        assertEquals(assets.map { it.id }, rows.flatMap { row -> row.tiles.map { it.asset.id } })
        val single = justify(listOf(sized("a", 1200, 800)), 1000f, 160f).single()
        assertEquals(160f, single.height, 0.01f)
        assertEquals(240f, single.tiles.single().width, 0.01f)
        assertEquals(133.33f, justify(listOf(sized("a", 0, 0)), 1000f, 100f).single().tiles.single().width, 0.01f)
        assertEquals(emptyList<TileRow>(), justify(assets, 0f, 160f))
        assertEquals(0, expectedRows(0, 380f, 118f))
        assertEquals(1, expectedRows(3, 380f, 118f))
    }
}
