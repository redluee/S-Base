package nl.sbase.photos

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.Serializable

/** The types of `backend/src/types/photos.ts`. Times of photos are wall clock times, without a zone. */
@Serializable
@Immutable
data class PlaceRef(val id: String, val name: String)

@Serializable
@Immutable
data class Asset(
    val id: String,
    val kind: String = "image",
    val status: String = "ready",
    val name: String = "",
    val takenAt: String = "1970-01-01T00:00:00",
    val width: Int = 1,
    val height: Int = 1,
    val durationMs: Long? = null,
    val favorite: Boolean = false,
    val tint: String? = null,
    val place: PlaceRef? = null,
    val eventId: String? = null,
    val hasLive: Boolean = false,
    val guestName: String? = null,
    val deletedAt: String? = null,
) {
    val isVideo get() = kind == "video"
    val isReady get() = status == "ready"
    val day get() = takenAt.take(10)
    val month get() = takenAt.take(7)
}

@Serializable
data class AssetPage(val assets: List<Asset> = emptyList(), val next: String? = null, val total: Int = 0)

@Serializable
@Immutable
data class PersonRef(val id: String, val name: String? = null, val faceId: String? = null)

@Serializable
data class FaceBox(
    val id: String,
    val person: PersonRef? = null,
    val confirmed: Boolean = false,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val w: Double = 0.0,
    val h: Double = 0.0,
)

@Serializable
data class Label(val nl: String, val en: String = "")

@Serializable
data class EventRef(val id: String, val title: String = "")

@Serializable
data class Detail(
    val id: String,
    val kind: String = "image",
    val status: String = "ready",
    val name: String = "",
    val takenAt: String = "1970-01-01T00:00:00",
    val width: Int = 1,
    val height: Int = 1,
    val durationMs: Long? = null,
    val favorite: Boolean = false,
    val tint: String? = null,
    val place: PlaceRef? = null,
    val eventId: String? = null,
    val hasLive: Boolean = false,
    val guestName: String? = null,
    val deletedAt: String? = null,
    val size: Long = 0,
    val camera: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val source: String? = null,
    val folder: String? = null,
    val labels: List<Label>? = null,
    val faces: List<FaceBox> = emptyList(),
    val event: EventRef? = null,
) {
    val asset get() = Asset(
        id, kind, status, name, takenAt, width, height, durationMs, favorite, tint, place, eventId, hasLive, guestName, deletedAt,
    )

    fun with(asset: Asset) = copy(
        takenAt = asset.takenAt, favorite = asset.favorite, place = asset.place, eventId = asset.eventId, deletedAt = asset.deletedAt,
    )
}

@Serializable
@Immutable
data class Event(
    val id: String,
    val title: String = "",
    val status: String = "confirmed",
    val startAt: String = "1970-01-01T00:00:00",
    val endAt: String = "1970-01-01T00:00:00",
    val count: Int = 0,
    val cover: Asset? = null,
    val places: List<String> = emptyList(),
    val people: List<PersonRef> = emptyList(),
    val shared: Boolean = false,
) {
    val isSuggested get() = status == "suggested"
}

@Serializable
@Immutable
data class Chapter(
    val type: String,
    val event: Event? = null,
    val startAt: String = "",
    val endAt: String = "",
    val count: Int = 0,
    val preview: List<Asset> = emptyList(),
) {
    val key get() = event?.let { "event-${it.id}" } ?: "everyday-$startAt"
}

@Serializable
data class Timeline(val chapters: List<Chapter> = emptyList(), val next: String? = null)

@Serializable
data class MonthCount(val month: String, val count: Int)

@Serializable
data class YearCount(val year: String, val count: Int, val events: Int = 0, val cover: Asset? = null)

@Serializable
@Immutable
data class Flashback(
    val id: String,
    val kind: String,
    val yearsAgo: Int,
    val title: String? = null,
    val date: String,
    val assets: List<Asset> = emptyList(),
) {
    val eventId get() = if (kind == "event") id.removePrefix("event-") else null
}

/** A place, both from the map and from the search for a place. Without an [id] it is a suggestion of the server. */
@Serializable
@Immutable
data class Place(
    val id: String? = null,
    val name: String,
    val country: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val custom: Boolean = false,
    val count: Int = 0,
    val cover: Asset? = null,
)

@Serializable
@Immutable
data class Person(
    val id: String,
    val name: String? = null,
    val faceId: String? = null,
    val hidden: Boolean = false,
    val count: Int = 0,
)

@Serializable
data class ReviewFace(val id: String, val assetId: String, val takenAt: String)

@Serializable
data class Review(val face: ReviewFace, val person: Person)

@Serializable
data class Reviews(val questions: List<Review> = emptyList(), val remaining: Int = 0)

@Serializable
data class Share(
    val id: String = "",
    val eventId: String = "",
    val token: String = "",
    val allowUpload: Boolean = true,
    val allowDownload: Boolean = true,
    val expiresAt: String? = null,
)

@Serializable
data class Device(val id: String, val name: String, val createdAt: String = "", val lastSeenAt: String? = null)

@Serializable
data class JobCount(val type: String, val status: String, val count: Int)

@Serializable
data class Status(
    val assets: Int = 0,
    val bytes: Long = 0,
    val freeBytes: Long? = null,
    val jobs: List<JobCount> = emptyList(),
    val workerSeenAt: String? = null,
) {
    val waiting get() = jobs.filter { it.status == "queued" || it.status == "running" }.sumOf { it.count }
    val failed get() = jobs.filter { it.status == "failed" }.sumOf { it.count }
}

@Serializable
data class SearchChip(val kind: String, val label: String)

@Serializable
data class SearchResult(val assets: List<Asset> = emptyList(), val chips: List<SearchChip> = emptyList(), val semantic: Boolean = true)

@Serializable
data class PairingCode(val code: String, val expiresAt: String)

fun wallTime(value: String): LocalDateTime? = runCatching { LocalDateTime.parse(value.take(19)) }.getOrNull()
fun wallDay(value: String): LocalDate? = runCatching { LocalDate.parse(value.take(10)) }.getOrNull()
