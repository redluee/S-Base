package nl.sbase.movies

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import nl.sbase.core.text.Lang
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/** Port of `backend/src/shared/movies.ts` and the formats of `frontend/src/app/movies`. */
object Rules {
    const val NOTE_MAX = 500
    const val QUERY_MAX = 100
    val ratings = 1..5
    val firstDay: LocalDate = LocalDate.of(1888, 1, 1)
    private val tconst = Regex("^tt\\d{7,9}$")
    private val todayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Dates.dutch)
    private val monthFormat = DateTimeFormatter.ofPattern("MMM", Dates.dutch)

    fun today(): String = Dates.today().toString()
    fun isTconst(value: String?) = value != null && tconst.matches(value)
    fun isWatchDay(day: LocalDate, today: LocalDate = Dates.today()) = day >= firstDay && day <= today

    fun image(path: String?, size: String): String? = if (path.isNullOrEmpty()) null
    else "https://image.tmdb.org/t/p/$size" + if (path.startsWith("/")) path else "/$path"

    /** The backdrop, or else the poster. */
    fun image(film: Film, size: String) = image(film.backdropPath ?: film.posterPath, size)

    fun runtime(minutes: Int?): String {
        if (minutes == null || minutes <= 0) return ""
        val hours = minutes / 60
        val rest = minutes % 60
        return if (hours == 0) "${rest}m" else if (rest == 0) "${hours}u" else "${hours}u ${rest}m"
    }

    fun genre(name: String): String = "movies.genreName.$name".let { if (Lang.has(it)) t(it) else name }

    fun word(rating: Int?, none: String = "movies.detail.ratingNone"): String =
        if (rating != null && rating in ratings) t("movies.rating.$rating") else t(none)

    fun count(films: Int): String = if (films == 1) t("movies.filmCountOne") else t("movies.filmCount", "count" to films)

    /** "2023 · 2u 4m": the parts that are known. */
    fun meta(film: Film): String = listOf(film.year?.toString().orEmpty(), runtime(film.runtime)).filter { it.isNotEmpty() }.joinToString(" · ")

    /** "2023 · Drama · 2u 4m · Wim Wenders". */
    fun fullMeta(film: Film, director: Boolean = true): String = listOf(
        film.year?.toString(), film.genres.firstOrNull()?.let(::genre), runtime(film.runtime), if (director) film.directors.firstOrNull() else null,
    ).filter { !it.isNullOrEmpty() }.joinToString(" · ")

    /** Day and short month ("06" to "dec"), or null when the day is unknown. */
    fun dayMonth(date: String?): Pair<String, String>? {
        val day = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return day.dayOfMonth.toString().padStart(2, '0') to monthFormat.format(day).replace(".", "")
    }

    /** "za 2 jan" */
    fun todayLabel(today: LocalDate = Dates.today()): String = todayFormat.format(today).replace(".", "")

    fun average(value: Double?): String = if (value == null) "–" else String.format(Dates.dutch, "%.1f", value)

    fun language(code: String?): String {
        if (code.isNullOrEmpty()) return ""
        val name = Locale.forLanguageTag(code).getDisplayLanguage(Dates.dutch)
        return if (name.isEmpty() || name.equals(code, ignoreCase = true)) code.uppercase() else name.replaceFirstChar { it.titlecase(Dates.dutch) }
    }

    fun chips(film: Film, language: String?): List<String> = (film.genres.map(::genre) + listOf(
        runtime(film.runtime), film.directors.firstOrNull(), language(language),
        film.imdbRating?.let { t("movies.detail.imdb", "rating" to average(it)) },
    )).filterNotNull().filter { it.isNotEmpty() }

    /** Italics suit Latin script only. */
    fun isLatin(text: String): Boolean = text.codePoints().allMatch {
        when (Character.UnicodeScript.of(it)) {
            Character.UnicodeScript.LATIN, Character.UnicodeScript.COMMON, Character.UnicodeScript.INHERITED -> true
            else -> false
        }
    }

    fun query(text: String): String = text.trim().replace(Regex("\\s+"), " ").take(QUERY_MAX).trim()

    data class PastWatch(val watch: Watch, val isFirst: Boolean)

    /** Newest first, unknown days last. The earliest known one is the first time, the others are rewatches. */
    fun history(watches: List<Watch>): List<PastWatch> {
        val oldestFirst = watches.sortedWith(compareBy<Watch, String?>(nullsLast()) { it.watchedOn }.thenBy { it.createdAt })
        val first = oldestFirst.firstOrNull { it.watchedOn != null } ?: oldestFirst.firstOrNull()
        val (dated, undated) = oldestFirst.partition { it.watchedOn != null }
        return (dated.reversed() + undated).map { PastWatch(it, it === first) }
    }

    enum class Sort { added, match, runtime }

    fun sorted(items: List<WatchlistItem>, sort: Sort): List<WatchlistItem> {
        val newest = compareByDescending<WatchlistItem> { it.addedAt }.thenBy { it.tconst }
        return items.sortedWith(
            when (sort) {
                Sort.added -> newest
                Sort.match -> compareByDescending<WatchlistItem, Int?>(nullsFirst()) { it.match }.then(newest)
                Sort.runtime -> compareBy<WatchlistItem, Int?>(nullsLast()) { it.runtime }.then(newest)
            },
        )
    }

    data class GenreCount(val genre: String, val count: Int)
    data class Stats(val films: Int, val hours: Int, val average: Double?, val genres: List<GenreCount>)

    /**
     * As `LibraryLists.stats`. A film belongs to this [year] when its last day does, because no day lies in the future.
     * The hours of a year need every separate day, so those come from the server.
     */
    fun stats(watched: List<WatchedItem>, year: Int?, yearHours: Double? = null): Stats {
        val films = if (year == null) watched else watched.filter { it.lastWatchedOn?.startsWith("$year-") == true }
        val ratings = films.mapNotNull { it.rating }
        val minutes = films.sumOf { (it.runtime ?: 0) * (if (year == null) it.watchCount else 1) }
        return Stats(
            films = films.size,
            hours = Math.round(if (year != null && yearHours != null) yearHours else minutes / 60.0).toInt(),
            average = if (ratings.isEmpty()) null else Math.round(ratings.average() * 10) / 10.0,
            genres = films.flatMap { it.genres }.groupingBy { it }.eachCount().map { GenreCount(it.key, it.value) }
                .sortedWith(compareByDescending<GenreCount> { it.count }.thenBy { it.genre }).take(5),
        )
    }

    enum class Palette { Blue, Pink, Amber, Lime, Violet }
    enum class Shape { Circle, Square, Triangle }
    data class ArtSeed(val palette: Palette, val shape: Shape, val mirrored: Boolean)

    /** FNV-1a, so a film gets the same drawing here and on the web. */
    fun hash(value: String): Long {
        var hash = 0x811c9dc5.toInt()
        for (char in value) hash = (hash xor char.code) * 0x01000193
        return hash.toLong() and 0xffffffffL
    }

    fun art(tconst: String): ArtSeed {
        val hash = hash(tconst)
        return ArtSeed(Palette.entries[(hash % 5).toInt()], Shape.entries[(hash / 5 % 3).toInt()], hash / 15 % 2 == 1L)
    }
}
