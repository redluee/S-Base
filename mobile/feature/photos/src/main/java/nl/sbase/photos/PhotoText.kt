package nl.sbase.photos

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToLong
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/** Dates and sizes as `shared/format.ts` writes them. */
object PhotoText {
    private fun pattern(text: String) = DateTimeFormatter.ofPattern(text, Dates.dutch)
    private val shortDay = pattern("EEE d MMM yyyy")
    private val longDay = pattern("d MMMM yyyy")
    private val dayMonth = pattern("d MMMM")
    private val month = pattern("MMMM yyyy")
    private val monthName = pattern("LLL")
    private val weekDay = pattern("EEEE d MMMM")

    private fun write(value: String, format: DateTimeFormatter) = wallDay(value)?.format(format).orEmpty()

    fun shortDay(value: String) = write(value, shortDay).replace(".", "")
    fun longDay(value: String) = write(value, longDay)
    fun dayMonth(value: String) = write(value, dayMonth)
    fun weekDay(value: String) = write(value, weekDay)
    fun month(value: String) = write("${value.take(7)}-01", month)
    fun monthName(value: String) = write("${value.take(7)}-01", monthName).replace(".", "")
    fun time(value: String) = value.drop(11).take(5)

    fun range(startAt: String, endAt: String): String {
        val (start, end) = if (startAt <= endAt) startAt to endAt else endAt to startAt
        return when {
            start.take(10) == end.take(10) -> shortDay(start)
            start.take(7) == end.take(7) -> "${start.substring(8, 10).toInt()} - ${longDay(end)}"
            start.take(4) == end.take(4) -> "${dayMonth(start)} - ${longDay(end)}"
            else -> "${longDay(start)} - ${longDay(end)}"
        }
    }

    fun duration(ms: Long): String {
        val total = max(0L, (ms / 1000.0).roundToLong())
        val seconds = (total % 60).toString().padStart(2, '0')
        val minutes = total % 3600 / 60
        return if (total >= 3600) "${total / 3600}:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
    }

    fun bytes(bytes: Long): String {
        val units = listOf("B", "kB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1000 && unit < units.lastIndex) {
            value /= 1000
            unit++
        }
        val format = NumberFormat.getNumberInstance(Dates.dutch).apply { maximumFractionDigits = if (unit < 2) 0 else 1 }
        return "${format.format(value)} ${units[unit]}"
    }

    fun count(count: Int) = if (count == 1) t("photos.countOne") else t("photos.countMany", "count" to count)
    fun yearsAgo(years: Int) = if (years == 1) t("photos.yearAgo") else t("photos.yearsAgo", "count" to years)
    fun describe(asset: Asset) = t(if (asset.isVideo) "photos.openVideo" else "photos.openPhoto", "date" to shortDay(asset.takenAt))

    /** The name of a moment: what the user gave it, or something readable made from its dates and place. */
    fun title(event: Event): String {
        val given = event.title.trim()
        val (start, end) = if (event.startAt <= event.endAt) event.startAt to event.endAt else event.endAt to event.startAt
        val first = wallDay(start) ?: return given
        val days = ChronoUnit.DAYS.between(first, wallDay(end) ?: first).toInt() + 1
        val place = event.places.firstOrNull()
        val onlyPlace = event.isSuggested && days == 1 && given == place
        return when {
            given.isNotEmpty() && !onlyPlace -> given
            place == null && days == 1 -> t("photos.titleDate", "date" to dayMonth(start))
            place == null -> t("photos.titleDates", "date" to dayMonth(start), "days" to days)
            days == 1 -> t(if ((wallTime(start)?.hour ?: 0) >= 17) "photos.titleEvening" else "photos.titleDay", "place" to place)
            isWeekend(first, days) -> t("photos.titleWeekend", "place" to place)
            else -> t("photos.titleTrip", "place" to place)
        }
    }

    private fun isWeekend(first: LocalDate, days: Int) =
        days <= 3 && (first.dayOfWeek == DayOfWeek.FRIDAY && days >= 2 || first.dayOfWeek == DayOfWeek.SATURDAY && days == 2)
}

const val TRASH_DAYS = 30

fun trashDaysLeft(deletedAt: String?, now: java.time.Instant = java.time.Instant.now()): Int {
    val deleted = deletedAt?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() } ?: return TRASH_DAYS
    val left = ChronoUnit.SECONDS.between(now, deleted.plus(TRASH_DAYS.toLong(), ChronoUnit.DAYS))
    return ((max(0L, left) + 86_399) / 86_400).toInt()
}

data class Day(val date: String, val places: List<String>, val assets: List<Asset>)

/** Oldest first, however the server gave them. */
fun eventDays(assets: List<Asset>): List<Day> = assets.sortedWith(compareBy({ it.takenAt }, { it.id })).groupBy { it.day }
    .map { (date, photos) -> Day(date, photos.mapNotNull { it.place?.name }.distinct(), photos) }

private val accents = mapOf(
    'a' to "áàâäãå", 'c' to "ç", 'e' to "éèêë", 'i' to "íìîï", 'n' to "ñ", 'o' to "óòôöõ", 'u' to "úùûü", 'y' to "ýÿ",
).flatMap { (plain, letters) -> letters.map { it to plain } }.toMap()

/** Mirrors `backend/src/shared/search.ts`. */
fun fold(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC)
    .filterNot { it in " -/" }.lowercase().map { accents[it] ?: it }.joinToString("")

fun sameName(a: String?, b: String) = a != null && fold(a.trim()) == fold(b.trim())

/** Named people for the suggestions, those whose name starts with the input first. */
fun matchPeople(people: List<Person>, query: String): List<Person> {
    val wanted = fold(query.trim())
    return people.filter { it.name != null && wanted in fold(it.name) }.sortedByDescending { fold(it.name!!).startsWith(wanted) }
}

/** What the server found, plus "save what I typed as my own place" when nothing has that name yet. */
fun placeChoices(places: List<Place>, query: String, answered: String): List<Place> {
    val name = query.trim()
    if (name.isEmpty() || name != answered || places.any { fold(it.name) == fold(name) }) return places
    return places + Place(name = name, custom = true)
}

data class PhotoColor(val key: String, val en: String, val color: Long)

val PHOTO_COLORS = listOf(
    PhotoColor("rood", "red", 0xFFE5383B), PhotoColor("oranje", "orange", 0xFFF77F00), PhotoColor("geel", "yellow", 0xFFFFD60A),
    PhotoColor("groen", "green", 0xFF3A9D4F), PhotoColor("blauw", "blue", 0xFF2B7FFF), PhotoColor("paars", "purple", 0xFF8B46D8),
    PhotoColor("roze", "pink", 0xFFFF70B5), PhotoColor("bruin", "brown", 0xFF8A5A34), PhotoColor("wit", "white", 0xFFFFFFFF),
    PhotoColor("zwart", "black", 0xFF1D1D1F),
)

val SEARCH_EXAMPLES = listOf("hond in de sneeuw", "blue car", "zonsondergang", "pizza", "sailboat", "video", "vorige zomer")

/** Tapping a colour searches for it and keeps the other words. */
fun withColor(query: String, color: String): String {
    val words = PHOTO_COLORS.flatMap { listOf(it.key, it.en) }
    return (listOf(color) + query.split(Regex("\\s+")).filter { it.isNotEmpty() && it.lowercase() !in words }).joinToString(" ")
}

fun shareUrl(server: String?, token: String) = "${server.orEmpty()}/m/$token"
fun shareMessage(title: String, url: String, allowUpload: Boolean) =
    t(if (allowUpload) "photos.share.messageUpload" else "photos.share.message", "title" to title, "url" to url)

fun urlPart(text: String): String = java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20")
fun whatsappUrl(message: String) = "https://wa.me/?text=${urlPart(message)}"
fun pairingUri(server: String, code: String) = "sbasefoto://pair?url=${urlPart(server)}&code=$code"

/** A typed address as the backup app needs it: an origin. Bare IP addresses are reached over http. */
fun serverAddress(input: String): String? {
    val text = input.trim().ifEmpty { return null }
    val scheme = if (Regex("^(\\d{1,3}\\.){3}\\d{1,3}(:\\d+)?(/|$)").containsMatchIn(text)) "http" else "https"
    val full = if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(text)) text else "$scheme://$text"
    return runCatching { java.net.URI(full) }.getOrNull()?.takeIf { !it.host.isNullOrEmpty() }
        ?.let { "${it.scheme.lowercase()}://${it.host.lowercase()}${if (it.port >= 0) ":${it.port}" else ""}" }
}

fun countdown(expiresAt: String, now: Long): String {
    val end = runCatching { java.time.Instant.parse(expiresAt).toEpochMilli() }.getOrDefault(0)
    val seconds = max(0L, end - now + 999) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
