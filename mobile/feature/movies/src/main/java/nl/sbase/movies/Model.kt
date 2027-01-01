package nl.sbase.movies

import kotlinx.serialization.Serializable

/** What every list of the server tells about a film. */
interface Film {
    val tconst: String
    val title: String
    val originalTitle: String
    val year: Int?
    val runtime: Int?
    val imdbRating: Double?
    val genres: List<String>
    val directors: List<String>
    val backdropPath: String?
    val posterPath: String?
}

fun Film.summary(): Movie = this as? Movie
    ?: Movie(tconst, title, originalTitle, year, runtime, imdbRating, genres, directors, backdropPath, posterPath)

@Serializable
data class Movie(
    override val tconst: String,
    override val title: String,
    override val originalTitle: String = "",
    override val year: Int? = null,
    override val runtime: Int? = null,
    override val imdbRating: Double? = null,
    override val genres: List<String> = emptyList(),
    override val directors: List<String> = emptyList(),
    override val backdropPath: String? = null,
    override val posterPath: String? = null,
    /** Only for the first recommendation. */
    val overview: String? = null,
) : Film

@Serializable
data class WatchlistItem(
    override val tconst: String,
    override val title: String,
    override val originalTitle: String = "",
    override val year: Int? = null,
    override val runtime: Int? = null,
    override val imdbRating: Double? = null,
    override val genres: List<String> = emptyList(),
    override val directors: List<String> = emptyList(),
    override val backdropPath: String? = null,
    override val posterPath: String? = null,
    val addedAt: Long = 0,
    val match: Int? = null,
) : Film

@Serializable
data class Watchlist(val items: List<WatchlistItem> = emptyList(), val totalRuntime: Int = 0)

@Serializable
data class WatchedItem(
    override val tconst: String,
    override val title: String,
    override val originalTitle: String = "",
    override val year: Int? = null,
    override val runtime: Int? = null,
    override val imdbRating: Double? = null,
    override val genres: List<String> = emptyList(),
    override val directors: List<String> = emptyList(),
    override val backdropPath: String? = null,
    override val posterPath: String? = null,
    val rating: Int? = null,
    val lastWatchedOn: String? = null,
    val watchCount: Int = 1,
    val favourite: Boolean = false,
) : Film

@Serializable
data class WatchedPage(val items: List<WatchedItem> = emptyList(), val total: Int = 0)

@Serializable
data class Favourite(
    override val tconst: String,
    override val title: String,
    override val originalTitle: String = "",
    override val year: Int? = null,
    override val runtime: Int? = null,
    override val imdbRating: Double? = null,
    override val genres: List<String> = emptyList(),
    override val directors: List<String> = emptyList(),
    override val backdropPath: String? = null,
    override val posterPath: String? = null,
    val rating: Int? = null,
    val lastWatchedOn: String? = null,
    val favouritedAt: Long = 0,
) : Film

@Serializable
data class SearchResult(
    override val tconst: String,
    override val title: String,
    override val originalTitle: String = "",
    override val year: Int? = null,
    override val runtime: Int? = null,
    override val imdbRating: Double? = null,
    override val genres: List<String> = emptyList(),
    override val directors: List<String> = emptyList(),
    override val backdropPath: String? = null,
    override val posterPath: String? = null,
    val watched: Boolean = false,
    val onWatchlist: Boolean = false,
    val favourite: Boolean = false,
) : Film

@Serializable
data class SearchPage(val items: List<SearchResult> = emptyList(), val hasMore: Boolean = false)

@Serializable
data class Match(val percent: Int)

@Serializable
data class Tip(val movie: Movie, val match: Match)

@Serializable
data class Tips(
    val coldStart: Boolean = false,
    val top: Tip? = null,
    val items: List<Tip> = emptyList(),
    val genres: List<String> = emptyList(),
    val hasMore: Boolean = false,
    val listId: String = "",
)

/** Only the hours: the rest follows from the watched films. */
@Serializable
data class YearStats(val hours: Double = 0.0)

@Serializable
data class Watch(val id: Long, val watchedOn: String? = null, val note: String? = null, val createdAt: Long = 0)

/** What the user keeps about one film. */
@Serializable
data class Entry(
    val rating: Int? = null,
    val onWatchlist: Boolean = false,
    val watchlistAddedAt: Long? = null,
    val dismissed: Boolean = false,
    val favourite: Boolean = false,
    val watches: List<Watch> = emptyList(),
) {
    val isEmpty get() = watches.isEmpty() && rating == null && !onWatchlist && !dismissed
}

@Serializable
data class Provider(val id: Long, val name: String, val logoPath: String? = null)

@Serializable
data class Streaming(val providers: List<Provider> = emptyList(), val link: String? = null)

@Serializable
data class Detail(
    override val tconst: String,
    override val title: String,
    override val originalTitle: String = "",
    override val year: Int? = null,
    override val runtime: Int? = null,
    override val imdbRating: Double? = null,
    override val genres: List<String> = emptyList(),
    override val directors: List<String> = emptyList(),
    override val backdropPath: String? = null,
    override val posterPath: String? = null,
    val overview: String? = null,
    val language: String? = null,
    val writers: List<String> = emptyList(),
    val cast: List<String> = emptyList(),
    val entry: Entry? = null,
    val match: Match? = null,
    val streaming: Streaming? = null,
) : Film

/** An [Entry] in short: what the lists know about a film. */
@Serializable
data class Mark(
    val rating: Int? = null,
    val onWatchlist: Boolean = false,
    val addedAt: Long? = null,
    val match: Int? = null,
    val dismissed: Boolean = false,
    val favourite: Boolean = false,
    val favouritedAt: Long? = null,
    val watchCount: Int = 0,
    val lastWatchedOn: String? = null,
) {
    val isWatched get() = watchCount > 0
}

fun Entry?.mark(match: Int? = null): Mark = if (this == null) Mark(match = match) else Mark(
    rating = rating,
    onWatchlist = onWatchlist,
    addedAt = watchlistAddedAt,
    match = match,
    dismissed = dismissed,
    favourite = favourite,
    watchCount = watches.size,
    lastWatchedOn = lastDay(watches),
)

fun lastDay(watches: List<Watch>): String? = watches.mapNotNull { it.watchedOn }.maxOrNull()
