package nl.sbase.photos

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.text.t

/**
 * Everything that organises photos. The photos themselves travel along in `args`, so lists they move to can show them
 * before the server answered.
 */
object PhotoChanges {
    const val FAVORITE = "assets.favorite"
    const val TRASH = "assets.trash"
    const val RESTORE = "assets.restore"
    const val PURGE = "assets.purge"
    const val MOVE = "assets.event"
    const val PLACE = "assets.place"
    const val DATE = "assets.date"
    const val EMPTY_TRASH = "trash.empty"
    const val EVENT_CREATE = "event.create"
    const val EVENT_UPDATE = "event.update"
    const val EVENT_DISMISS = "event.dismiss"
    const val EVENT_DELETE = "event.delete"
    const val EVENT_MERGE = "event.merge"
    const val EVENT_SPLIT = "event.split"
    const val PLACE_CREATE = "place.create"
    const val PLACE_UPDATE = "place.update"
    const val PLACE_DELETE = "place.delete"
    const val PERSON_UPDATE = "person.update"
    const val PERSON_MERGE = "person.merge"
    const val FACE_ANSWER = "face.answer"
    const val FACE_PERSON = "face.person"
    const val DEVICE_REMOVE = "device.remove"

    /** The server takes 1000 at once; smaller parts keep one unsent change small enough to store. */
    private const val PART = 400

    fun newKey() = Ids.next().toString()
    fun isTemporary(id: String) = id.toLongOrNull()?.let(Ids::isTemporary) == true

    private fun change(kind: String, method: String, path: String, body: JsonObject?, label: String, args: JsonObject? = null, learn: Map<String, String> = emptyMap(), merge: String? = null, settledBy: List<String> = emptyList()) =
        Change(PHOTOS, kind, method, "/photos$path", body, args, learn = learn, merge = merge, settledBy = settledBy, label = label)

    private fun bulk(kind: String, assets: List<Asset>, label: String, body: (List<String>) -> JsonObject, vararg args: Pair<String, Any?>) =
        assets.distinctBy { it.id }.chunked(PART).map { part ->
            change(kind, "POST", "/assets/bulk", body(part.map { it.id }), label, body("assets" to AppJson.encodeToJsonElement(part), *args))
        }

    fun favorite(assets: List<Asset>, on: Boolean) = bulk(
        FAVORITE, assets, t(if (on) "photos.favorite" else "photos.unfavorite"),
        { body("ids" to it, "action" to if (on) "favorite" else "unfavorite") }, "on" to on,
    )

    fun trash(assets: List<Asset>, now: String = java.time.Instant.now().toString()) =
        bulk(TRASH, assets, t("photos.toTrash"), { body("ids" to it, "action" to "trash") }, "at" to now)

    fun restore(assets: List<Asset>) = bulk(RESTORE, assets, t("photos.trashPage.restore"), { body("ids" to it, "action" to "restore") })
    fun purge(assets: List<Asset>) = bulk(PURGE, assets, t("photos.trashPage.purge"), { body("ids" to it, "action" to "purge") })
    fun emptyTrash() = change(EMPTY_TRASH, "DELETE", "/trash", null, t("photos.trashPage.emptyAll"))

    fun move(assets: List<Asset>, eventId: String?) =
        bulk(MOVE, assets, t("photos.moveToEvent"), { body("ids" to it, "action" to "moveToEvent", "eventId" to eventId) }, "eventId" to eventId)

    fun place(assets: List<Asset>, place: PlaceRef?) = bulk(
        PLACE, assets, t("photos.setPlace"),
        { body("ids" to it, "action" to "setPlace", "placeId" to place?.id) }, "placeId" to place?.id, "placeName" to place?.name,
    )

    fun date(asset: Asset, takenAt: String) = change(
        DATE, "PATCH", "/assets/${asset.id}", body("takenAt" to takenAt), t("photos.editDate"),
        body("assets" to AppJson.encodeToJsonElement(listOf(asset)), "takenAt" to takenAt),
    )

    /** More photos than fit in one change follow as moves. */
    fun createEvent(title: String, assets: List<Asset>, key: String = newKey()): List<Change> {
        val first = assets.take(PART)
        val event = Event(
            key, title.trim(), startAt = assets.minOf { it.takenAt }, endAt = assets.maxOf { it.takenAt }, count = first.size,
            cover = first.firstOrNull(), places = first.mapNotNull { it.place?.name }.distinct(),
        )
        val create = change(
            EVENT_CREATE, "POST", "/events", body("title" to title.trim(), "assetIds" to first.map { it.id }), t("photos.newEventName"),
            body("assets" to AppJson.encodeToJsonElement(first), "eventId" to key, "event" to AppJson.encodeToJsonElement(event)),
            learn = mapOf(key to "id"),
        )
        return listOf(create) + if (assets.size > PART) move(assets.drop(PART), key) else emptyList()
    }

    /** Also confirms a suggestion, as the server does. */
    fun rename(id: String, title: String) = change(
        EVENT_UPDATE, "PATCH", "/events/$id", body("title" to title.trim(), "status" to "confirmed"), t("photos.eventName"), merge = "event-title-$id",
    )

    fun cover(id: String, asset: Asset) = change(
        EVENT_UPDATE, "PATCH", "/events/$id", body("coverId" to asset.id), t("photos.setCover"), body("cover" to AppJson.encodeToJsonElement(asset)),
    )

    fun dismiss(event: Event) = change(EVENT_DISMISS, "PATCH", "/events/${event.id}", body("status" to "dismissed"), t("photos.noEvent"))
    fun deleteEvent(event: Event) = change(EVENT_DELETE, "DELETE", "/events/${event.id}", null, t("photos.deleteEvent"))

    /** [photos] are those of [other], as far as they are known here. */
    fun merge(event: Event, other: Event, photos: List<Asset> = emptyList()): Change {
        val merged = event.copy(
            title = event.title.ifEmpty { other.title }, status = "confirmed",
            startAt = minOf(event.startAt, other.startAt), endAt = maxOf(event.endAt, other.endAt), count = event.count + other.count,
            cover = event.cover ?: other.cover, places = (event.places + other.places).distinct(), people = (event.people + other.people).distinctBy { it.id },
        )
        return change(
            EVENT_MERGE, "POST", "/events/${event.id}/merge", body("otherId" to other.id), t("photos.mergeEvent"),
            body("otherId" to other.id, "merged" to AppJson.encodeToJsonElement(merged), "assets" to AppJson.encodeToJsonElement(photos)),
        )
    }

    /** Null when one side would be empty. [assets] are all photos of the event. */
    fun split(event: Event, assets: List<Asset>, at: String, key: String = newKey()): Change? {
        val (later, earlier) = assets.partition { it.takenAt >= at }
        if (later.isEmpty() || earlier.isEmpty()) return null
        fun part(id: String, photos: List<Asset>) = event.copy(
            id = id, status = "confirmed", startAt = photos.minOf { it.takenAt }, endAt = photos.maxOf { it.takenAt }, count = photos.size,
            cover = event.cover?.takeIf { cover -> photos.any { it.id == cover.id } } ?: photos.first(),
            places = photos.mapNotNull { it.place?.name }.distinct(), shared = event.shared && id == event.id,
        )
        return change(
            EVENT_SPLIT, "POST", "/events/${event.id}/split", body("at" to at), t("photos.splitEvent"),
            body(
                "at" to at, "eventId" to key, "kept" to AppJson.encodeToJsonElement(part(event.id, earlier)),
                "made" to AppJson.encodeToJsonElement(part(key, later)), "preview" to AppJson.encodeToJsonElement(later.sortedBy { it.takenAt }.take(8)),
                "assets" to AppJson.encodeToJsonElement(later),
            ),
            learn = mapOf(key to "1.id"),
        )
    }

    fun createPlace(place: Place, key: String = newKey()) = change(
        PLACE_CREATE, "POST", "/places",
        body("name" to place.name, "country" to place.country, "lat" to place.lat, "lon" to place.lon, "custom" to place.custom), t("photos.addPlace"),
        body("place" to AppJson.encodeToJsonElement(place.copy(id = key, count = 0))), learn = mapOf(key to "id"),
    )

    fun updatePlace(id: String, name: String, lat: Double?, lon: Double?) = change(
        PLACE_UPDATE, "PATCH", "/places/$id", body("name" to name.trim(), "lat" to lat, "lon" to lon), t("photos.changePlace"),
    )

    fun deletePlace(id: String) = change(PLACE_DELETE, "DELETE", "/places/$id", null, t("photos.places.clear"))

    fun namePerson(id: String, name: String) =
        change(PERSON_UPDATE, "PATCH", "/people/$id", body("name" to name.trim()), t("photos.people.name"), merge = "person-name-$id")
    fun hidePerson(id: String, hidden: Boolean) =
        change(PERSON_UPDATE, "PATCH", "/people/$id", body("hidden" to hidden), t(if (hidden) "photos.people.hide" else "photos.people.unhide"))
    fun personCover(id: String, faceId: String) =
        change(PERSON_UPDATE, "PATCH", "/people/$id", body("coverFaceId" to faceId), t("photos.people.useAsCover"))

    /** Everything of [other] goes to [target], whose name stays when it has one. */
    fun mergePeople(target: Person, other: Person) =
        change(PERSON_MERGE, "POST", "/people/${target.id}/merge", body("otherId" to other.id), t("photos.people.merge"))

    fun answerFace(review: Review, same: Boolean) = change(
        FACE_ANSWER, "POST", "/faces/${review.face.id}/answer", body("personId" to review.person.id, "same" to same), t("photos.review.title"),
        body("assetId" to review.face.assetId, "person" to AppJson.encodeToJsonElement(PersonRef(review.person.id, review.person.name, review.person.faceId))),
    )

    fun assignFace(faceId: String, person: Person?, name: String? = null) = change(
        FACE_PERSON, "PUT", "/faces/$faceId/person", if (person == null && name != null) body("name" to name.trim()) else body("personId" to person?.id), t("photos.whoIsThis"),
        body("person" to (person?.let { AppJson.encodeToJsonElement(PersonRef(it.id, it.name, it.faceId)) } ?: name?.let { AppJson.encodeToJsonElement(PersonRef("", it.trim(), faceId)) })),
    )

    fun removeDevice(id: String) = change(DEVICE_REMOVE, "DELETE", "/devices/$id", null, t("photos.devices.unlink"))
}

internal inline fun <reified T> Change.arg(name: String): T? =
    args?.get(name)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.let { runCatching { AppJson.decodeFromJsonElement<T>(it) }.getOrNull() }
