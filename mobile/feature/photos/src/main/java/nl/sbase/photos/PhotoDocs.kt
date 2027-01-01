package nl.sbase.photos

import java.util.Base64
import kotlinx.serialization.json.JsonElement
import nl.sbase.core.store.doc

const val PHOTOS = "photos"

/** Which photos a grid shows; the filters of `GET /api/photos/assets`. */
data class AssetQuery(
    val eventId: String? = null,
    val placeId: String? = null,
    val personId: String? = null,
    val favorite: Boolean = false,
    val month: String? = null,
    val from: String? = null,
    val to: String? = null,
    val noPlace: Boolean = false,
    val trash: Boolean = false,
) {
    fun path(cursor: String?): String {
        val params = listOf(
            "limit" to PAGE.toString(), "eventId" to eventId, "placeId" to placeId, "personId" to personId,
            "favorite" to "true".takeIf { favorite }, "month" to month, "everydayStart" to from, "everydayEnd" to to,
            "noPlace" to "true".takeIf { noPlace }, "cursor" to cursor,
        ).filter { it.second != null }.joinToString("&") { (name, value) -> "$name=${urlPart(value!!)}" }
        return "/photos/${if (trash) "trash" else "assets"}?$params"
    }

    /** Whether a photo belongs here. Who is on it cannot be told from the photo itself, so [personId] is left out. */
    fun holds(asset: Asset): Boolean = (asset.deletedAt != null) == trash &&
        (eventId == null || asset.eventId == eventId) &&
        (placeId == null || asset.place?.id == placeId) &&
        (!favorite || asset.favorite) &&
        (month == null || asset.month == month) &&
        (!noPlace || asset.place == null) &&
        (from == null || asset.takenAt >= from && asset.eventId == null) &&
        (to == null || asset.takenAt <= (if (to.length == 10) "${to}T23:59:59" else to))

    companion object {
        const val PAGE = 500
    }
}

internal fun cursorTime(cursor: String?): String? =
    cursor?.let { runCatching { String(Base64.getUrlDecoder().decode(it)).substringBefore('|') }.getOrNull() }

object PhotoDocs {
    fun timeline(cursor: String? = null) = doc<Timeline>(
        "/photos/timeline" + cursor?.let { "?cursor=${urlPart(it)}" }.orEmpty(), PHOTOS,
    ) { value, change -> value?.reduce(change, cursorTime(cursor)) }

    val flashbacks = doc<List<Flashback>>("/photos/flashbacks", PHOTOS, freshForMs = 600_000) { value, change -> value?.reduceFlashbacks(change) }
    val months = doc<List<MonthCount>>("/photos/months", PHOTOS) { value, change -> value?.reduceMonths(change) }
    val years = doc<List<YearCount>>("/photos/years", PHOTOS) { value, change -> value?.reduceYears(change) }

    fun assets(query: AssetQuery, cursor: String? = null) =
        doc<AssetPage>(query.path(cursor), PHOTOS) { value, change -> value.reduce(query, cursor, change) }

    fun event(id: String) = doc<Event>("/photos/events/$id", PHOTOS) { value, change -> reduceEvent(id, value, change) }

    /** `null` in JSON when the event is not shared. */
    fun share(eventId: String) = doc<JsonElement>("/photos/events/$eventId/share", PHOTOS)
    fun detail(id: String) = doc<Detail>("/photos/assets/$id", PHOTOS) { value, change -> value?.reduce(change) }

    val places = doc<List<Place>>("/photos/places", PHOTOS) { value, change -> value?.reducePlaces(change) }

    /** Hidden people as well; screens leave those out themselves. */
    val people = doc<List<Person>>("/photos/people?hidden=true", PHOTOS) { value, change -> value?.reducePeople(change) }
    val reviews = doc<Reviews>("/photos/people/review", PHOTOS) { value, change -> value?.reduce(change) }
    val status = doc<Status>("/photos/status", PHOTOS, freshForMs = 4_000)
    val devices = doc<List<Device>>("/photos/devices", PHOTOS, freshForMs = 4_000) { value, change ->
        if (change.kind == PhotoChanges.DEVICE_REMOVE) value?.filter { it.id != change.pathValue("devices") } else value
    }

    fun search(query: String) = doc<SearchResult>("/photos/search?q=${urlPart(query)}&limit=200", PHOTOS, freshForMs = 60_000) { value, change ->
        val effect = change.effect()
        if (value == null || effect == null) value else value.copy(assets = value.assets.mapNotNull(effect::on).filter { it.deletedAt == null })
    }
}
