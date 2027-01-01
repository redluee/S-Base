package nl.sbase.photos

import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core

/** A made up library with colours for photos. */
object FakeLibrary {
    private val tints = listOf("#4a6b78", "#8a6f4d", "#3f5e3c", "#a1563f", "#5b5478", "#c2a35a", "#2f4858", "#7a8f6a", "#9a4f5f", "#4f7f8f")
    private val beach = PlaceRef("p1", "Zeeland")
    private val city = PlaceRef("p2", "Utrecht")

    fun asset(id: Int, at: String, event: String? = null, place: PlaceRef? = null, video: Boolean = false, star: Boolean = false, deletedAt: String? = null, status: String = "ready") = Asset(
        "a$id", if (video) "video" else "image", status, "IMG_$id.HEIC", at, if (id % 3 == 0) 3024 else 4032, if (id % 3 == 0) 4032 else 3024,
        if (video) 73_000 else null, star, tints[id % tints.size], place, event, deletedAt = deletedAt,
    )

    private fun run(from: Int, count: Int, day: String, event: String? = null, place: PlaceRef? = null) =
        (0 until count).map { asset(from + it, "${day}T${(10 + it / 6).toString().padStart(2, '0')}:${(it % 6 * 9).toString().padStart(2, '0')}:00", event, place, it == 4, it % 7 == 2) }

    val trip = run(0, 11, "2026-08-14", "e1", beach) + run(11, 9, "2026-08-15", "e1", beach) + run(20, 6, "2026-08-16", "e1", city)
    val party = run(40, 8, "2026-07-04", "e2", city)
    val loose = run(60, 13, "2026-07-20")
    val all = (trip + party + loose).sortedWith(newestFirst)
    val sam = Person("h1", "Sam", "f1", count = 48)
    val people = listOf(sam, Person("h2", "Noor", "f2", count = 31), Person("h3", "Opa Jan", "f3", count = 12), Person("h4", null, "f4", count = 9), Person("h5", null, "f5", count = 4), Person("h6", "Buur", "f6", true, 3))
    val event = Event("e1", "Weekje aan zee", "confirmed", trip.first().takenAt, trip.last().takenAt, trip.size, trip[3], listOf("Zeeland", "Utrecht"), people.take(2).map { PersonRef(it.id, it.name, it.faceId) }, true)
    val suggested = Event("e2", "", "suggested", party.first().takenAt, party.last().takenAt, party.size, party[2], listOf("Utrecht"))
    val places = listOf(
        Place("p1", "Zeeland", "Nederland", 51.5, 3.8, count = 20, cover = trip[1]), Place("p2", "Utrecht", "Nederland", 52.09, 5.12, count = 14, cover = trip[21]),
        Place("p3", "Barcelona", "Spanje", 41.39, 2.17, count = 120, cover = loose[3]), Place("p4", "Oslo", "Noorwegen", 59.91, 10.75, count = 33, cover = party[1]),
        Place("p5", "Rome", "Italië", 41.9, 12.5, count = 64, cover = loose[5]), Place("p6", "Oma's tuin", null, null, null, true, 7, loose[6]),
    )
    val flashbacks = listOf(
        Flashback("event-e1", "event", 1, "Weekje aan zee", "2025-08-14", trip.take(6)), Flashback("day-2", "day", 3, null, "2023-08-14", party.take(3)),
    )
    val timeline = Timeline(
        listOf(
            Chapter("event", event, preview = trip.take(8)), Chapter("everyday", null, loose.first().takenAt, loose.last().takenAt, loose.size, loose.take(8)),
            Chapter("event", suggested, preview = party),
        ),
    )
    val detail = trip[3].let {
        Detail(
            it.id, it.kind, it.status, it.name, it.takenAt, it.width, it.height, tint = it.tint, favorite = true, place = it.place, eventId = "e1", size = 3_400_000, camera = "Pixel 9",
            lat = 51.5, lon = 3.8, folder = "Camera", labels = listOf(Label("strand"), Label("zee")),
            faces = listOf(FaceBox("f1", PersonRef("h1", "Sam", "f1"), true, 0.3, 0.3, 0.1, 0.1), FaceBox("f9", null, false, 0.6, 0.3, 0.1, 0.1)), event = EventRef("e1", event.title),
        )
    }

    private fun page(assets: List<Asset>) = assets.sortedWith(newestFirst).let { AssetPage(it, null, it.size) }

    fun fill(core: Core) = runBlocking {
        core.store.open(core.session.owner)
        val store = core.store
        store.put(PhotoDocs.timeline(), timeline)
        store.put(PhotoDocs.flashbacks, flashbacks)
        store.put(PhotoDocs.months, all.groupBy { it.month }.map { MonthCount(it.key, it.value.size) }.sortedByDescending { it.month })
        store.put(PhotoDocs.years, listOf(YearCount("2026", all.size, 2, trip[3]), YearCount("2025", 412, 9, party[3])))
        for (month in listOf("2026-08", "2026-07")) store.put(PhotoDocs.assets(AssetQuery(month = month)), page(all.filter { it.month == month }))
        store.put(PhotoDocs.assets(AssetQuery(eventId = "e1")), page(trip))
        store.put(PhotoDocs.assets(AssetQuery(eventId = "e2")), page(party))
        store.put(PhotoDocs.assets(AssetQuery(placeId = "p1")), page(trip.filter { it.place?.id == "p1" }))
        store.put(PhotoDocs.assets(AssetQuery(placeId = "p2")), page(all.filter { it.place?.id == "p2" }))
        store.put(PhotoDocs.assets(AssetQuery(personId = "h1")), page(trip))
        store.put(PhotoDocs.assets(AssetQuery(favorite = true)), page(all.filter { it.favorite }))
        store.put(PhotoDocs.assets(AssetQuery(trash = true)), page(trip.take(7).map { it.copy(deletedAt = java.time.Instant.now().minusSeconds(86_400L * 9).toString()) }))
        store.put(PhotoDocs.assets(AssetQuery(noPlace = true)), page(loose))
        store.put(PhotoDocs.event("e1"), event)
        store.put(PhotoDocs.event("e2"), suggested)
        store.put(PhotoDocs.people, people)
        store.put(PhotoDocs.places, places)
        store.put(PhotoDocs.reviews, Reviews(listOf(Review(ReviewFace("f20", "a3", "2026-08-14T10:00:00"), sam), Review(ReviewFace("f21", "a4", "2026-08-14T10:00:00"), sam)), 14))
        store.put(PhotoDocs.detail("a3"), detail)
        store.put(PhotoDocs.devices, listOf(Device("d1", "Pixel 9", lastSeenAt = "2026-08-16T10:00:00Z"), Device("d2", "Oude telefoon")))
        store.put(PhotoDocs.status, Status(8412, 61_400_000_000, 412_000_000_000, listOf(JobCount("faces", "queued", 132), JobCount("derive", "failed", 2)), "2026-08-16T10:02:00Z"))
        store.put(PhotoDocs.search("sam zeeland"), SearchResult(trip.take(9), listOf(SearchChip("person", "Sam"), SearchChip("place", "Zeeland")), false))
    }
}
