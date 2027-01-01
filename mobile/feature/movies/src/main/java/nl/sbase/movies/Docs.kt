package nl.sbase.movies

import java.net.URLEncoder
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.doc
import nl.sbase.core.store.string

object Docs {
    const val PAGE = 200
    private const val TIPS = 50
    /** Tips are made from the library but do not follow it at once: a list that changes under your finger is worse. */
    private const val TIPS_MODULE = "movies.tips"
    private const val LISTS_FRESH = 60_000L

    val watchlist = doc<Watchlist>("/movies/watchlist?sort=added", Changes.MODULE, freshForMs = LISTS_FRESH) { value, change -> value?.after(change) }
    val favourites = doc<List<Favourite>>("/movies/favourites", Changes.MODULE, freshForMs = LISTS_FRESH) { value, change -> value?.favouritesAfter(change) }
    val hidden = doc<List<Movie>>("/movies/hidden", Changes.MODULE, freshForMs = LISTS_FRESH) { value, change -> value?.hiddenAfter(change) }
    val year = doc<YearStats>("/movies/stats?period=year", Changes.MODULE, freshForMs = LISTS_FRESH) { value, change -> value?.after(change) }
    val onboarding = doc<List<Movie>>("/movies/onboarding?limit=20", TIPS_MODULE)

    fun watched(page: Int) = doc<WatchedPage>("/movies/watched?limit=$PAGE&offset=${page * PAGE}", Changes.MODULE, freshForMs = LISTS_FRESH) { value, change ->
        value?.after(change, first = page == 0)
    }

    fun detail(tconst: String): Doc<Detail> = doc("/movies/movie/$tconst", Changes.MODULE) { value, change ->
        if (value == null || change.tconst != tconst) value else value.copy(entry = value.entry.after(change))
    }

    /** The first page of tips, for all genres when [genre] is empty. */
    fun tips(genre: String = "") = doc<Tips>(tipsPath(genre), TIPS_MODULE, freshForMs = 30_000)

    fun tipsPath(genre: String) =
        "/movies/recommendations?limit=$TIPS" + if (genre.isEmpty()) "" else "&genre=" + URLEncoder.encode(genre, "UTF-8")
}

internal fun Watchlist.after(change: Change): Watchlist {
    val mark = change.markAfter() ?: return this
    val movie = change.movie ?: return this
    val old = items.firstOrNull { it.tconst == movie.tconst }
    val next = when {
        !mark.onWatchlist -> if (old == null) return this else items - old
        old == null -> listOf(
            WatchlistItem(
                movie.tconst, movie.title, movie.originalTitle, movie.year, movie.runtime, movie.imdbRating, movie.genres, movie.directors,
                movie.backdropPath, movie.posterPath, mark.addedAt ?: change.at, mark.match,
            ),
        ) + items
        mark.addedAt != null && mark.addedAt != old.addedAt -> items.map { if (it === old) it.copy(addedAt = mark.addedAt) else it }
        else -> return this
    }
    return Watchlist(next, next.sumOf { it.runtime ?: 0 })
}

internal fun List<Favourite>.favouritesAfter(change: Change): List<Favourite> {
    val mark = change.markAfter() ?: return this
    val movie = change.movie ?: return this
    val old = firstOrNull { it.tconst == movie.tconst }
    return when {
        !mark.favourite || !mark.isWatched -> if (old == null) this else this - old
        old != null -> map { if (it === old) it.copy(rating = mark.rating, lastWatchedOn = mark.lastWatchedOn) else it }
        else -> listOf(
            Favourite(
                movie.tconst, movie.title, movie.originalTitle, movie.year, movie.runtime, movie.imdbRating, movie.genres, movie.directors,
                movie.backdropPath, movie.posterPath, mark.rating, mark.lastWatchedOn, mark.favouritedAt ?: change.at,
            ),
        ) + this
    }
}

internal fun List<Movie>.hiddenAfter(change: Change): List<Movie> {
    val mark = change.markAfter() ?: return this
    val movie = change.movie ?: return this
    val there = any { it.tconst == movie.tconst }
    return when {
        mark.dismissed && !there -> listOf(movie) + this
        !mark.dismissed && there -> filter { it.tconst != movie.tconst }
        else -> this
    }
}

/** Only the [first] page takes in films that it does not have; [watchedFrom] puts the pages together. */
internal fun WatchedPage.after(change: Change, first: Boolean): WatchedPage {
    val mark = change.markAfter() ?: return this
    val movie = change.movie ?: return this
    val old = items.firstOrNull { it.tconst == movie.tconst }
    val wasWatched = (change.args?.get("was") as? kotlinx.serialization.json.JsonObject)?.string("watchCount")?.toIntOrNull()?.let { it > 0 } ?: false
    val count = total + (if (mark.isWatched) 1 else 0) - (if (wasWatched) 1 else 0)
    if (!mark.isWatched) return if (old == null) copy(total = count) else WatchedPage(items - old, count)
    if (old == null && !first) return copy(total = count)
    val item = (old ?: WatchedItem(
        movie.tconst, movie.title, movie.originalTitle, movie.year, movie.runtime, movie.imdbRating, movie.genres, movie.directors,
        movie.backdropPath, movie.posterPath,
    )).copy(rating = mark.rating, favourite = mark.favourite, watchCount = mark.watchCount, lastWatchedOn = mark.lastWatchedOn)
    if (old != null && old.lastWatchedOn == item.lastWatchedOn && change.kind != Changes.WATCH) {
        return WatchedPage(items.map { if (it === old) item else it }, count)
    }
    val rest = if (old == null) items else items - old
    val day = item.lastWatchedOn
    val place = rest.indexOfFirst { it.lastWatchedOn == null || (day != null && it.lastWatchedOn <= day) }.let { if (it < 0) rest.size else it }
    return WatchedPage(rest.subList(0, place) + item + rest.subList(place, rest.size), count)
}

/** All watched films from the pages of the server, newest first, unknown days last. */
internal fun watchedFrom(pages: List<WatchedPage>): List<WatchedItem> =
    pages.flatMap { it.items }.distinctBy { it.tconst }.sortedWith(compareByDescending(nullsFirst()) { it.lastWatchedOn })

internal fun YearStats.after(change: Change): YearStats {
    val year = change.args?.string("year") ?: return this
    val hours = (change.movie?.runtime ?: 0) / 60.0
    fun counts(day: String?) = if (day?.startsWith("$year-") == true) 1 else 0
    val old = counts(change.args?.string("oldDay"))
    val added = when (change.kind) {
        Changes.WATCH -> counts(change.body?.string("watchedOn"))
        Changes.EDIT_WATCH -> if (change.has("watchedOn")) counts(change.body?.string("watchedOn")) - old else 0
        Changes.DELETE_WATCH -> -old
        else -> 0
    }
    return if (added == 0) this else YearStats((this.hours + added * hours).coerceAtLeast(0.0))
}
