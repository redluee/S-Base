package nl.sbase.movies

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.net.encode
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.int
import nl.sbase.core.store.long
import nl.sbase.core.store.string
import nl.sbase.core.text.t

/**
 * Everything the user can change. `args` carries the film and what was known about it, because a list that does not
 * have the film yet must be able to show it.
 */
object Changes {
    const val MODULE = "movies"
    const val WATCHLIST = "movie.watchlist"
    const val RATE = "movie.rate"
    const val WATCH = "movie.watch"
    const val EDIT_WATCH = "movie.watch.edit"
    const val DELETE_WATCH = "movie.watch.delete"
    const val DISMISS = "movie.dismiss"
    const val UNDISMISS = "movie.undismiss"
    const val FAVOURITE = "movie.favourite"
    const val UNFAVOURITE = "movie.unfavourite"

    private fun change(
        kind: String, method: String, path: String, film: Film, was: Mark, label: String,
        fields: JsonObject? = null, args: JsonObject = JsonObject(emptyMap()), at: Long = System.currentTimeMillis(),
    ) = Change(
        module = MODULE, kind = kind, method = method, path = path, body = fields,
        args = JsonObject(
            body(
                "tconst" to film.tconst, "at" to at, "year" to Rules.today().take(4),
                "movie" to Movie.serializer().encode(film.summary().copy(overview = null)), "was" to Mark.serializer().encode(was),
            ) + args,
        ),
        label = "${film.title}: $label",
    )

    private fun of(film: Film) = "/movies/movie/${film.tconst}"

    fun watchlist(film: Film, was: Mark, on: Boolean) = change(
        WATCHLIST, "PUT", of(film) + "/entry", film, was,
        t(if (on) "movies.detail.onWatchlist" else "movies.change.offWatchlist"), body("onWatchlist" to on),
    )

    fun rate(film: Film, was: Mark, rating: Int?) = change(
        RATE, "PUT", of(film) + "/entry", film, was, t("movies.detail.rating"), body("rating" to rating),
    ).copy(merge = "movies.rate.${film.tconst}")

    /** [rating] null keeps the one there is; [favourite] null changes nothing. */
    fun watch(film: Film, was: Mark, day: String?, note: String? = null, rating: Int? = null, favourite: Boolean? = null): Change {
        val fields = buildMap {
            put("watchedOn", day)
            put("note", note?.trim()?.ifEmpty { null })
            if (rating != null) put("rating", rating)
            if (favourite != null) put("favourite", favourite)
        }
        return change(
            WATCH, "POST", of(film) + "/watches", film, was, t("movies.log.eyebrow"), body(*fields.toList().toTypedArray()),
            body("watchCount" to was.watchCount + 1, "lastWatchedOn" to listOfNotNull(was.lastWatchedOn, day).maxOrNull()),
        ).copy(newId = Ids.next(), idField = "watches.newest.id")
    }

    /** Null when nothing is different. */
    fun editWatch(film: Film, entry: Entry, watch: Watch, day: String?, note: String?): Change? {
        val text = note?.trim()?.ifEmpty { null }
        val fields = buildMap {
            if (day != watch.watchedOn) put("watchedOn", day)
            if (text != watch.note) put("note", text)
        }
        if (fields.isEmpty()) return null
        val after = entry.watches.map { if (it.id == watch.id) it.copy(watchedOn = day) else it }
        return change(
            EDIT_WATCH, "PATCH", "/movies/watches/${watch.id}", film, entry.mark(), t("movies.detail.editWatch"),
            body(*fields.toList().toTypedArray()),
            body("watchCount" to after.size, "lastWatchedOn" to lastDay(after), "oldDay" to watch.watchedOn),
        )
    }

    fun deleteWatch(film: Film, entry: Entry, watch: Watch): Change {
        val after = entry.watches.filter { it.id != watch.id }
        return change(
            DELETE_WATCH, "DELETE", "/movies/watches/${watch.id}", film, entry.mark(), t("movies.change.deleteWatch"),
            args = body("watchCount" to after.size, "lastWatchedOn" to lastDay(after), "oldDay" to watch.watchedOn),
        )
    }

    fun dismiss(film: Film, was: Mark) = change(DISMISS, "PUT", of(film) + "/dismiss", film, was, t("movies.detail.dismiss"))

    fun undismiss(film: Film, was: Mark) = change(UNDISMISS, "DELETE", of(film) + "/dismiss", film, was, t("movies.detail.undismiss"))

    fun favourite(film: Film, was: Mark, on: Boolean) = change(
        if (on) FAVOURITE else UNFAVOURITE, if (on) "PUT" else "DELETE", of(film) + "/favourite", film, was,
        t(if (on) "movies.favourite.label" else "movies.change.offFavourites"),
    )
}

internal val Change.tconst: String? get() = args?.string("tconst")
internal val Change.movie: Movie? get() = (args?.get("movie"))?.let { AppJson.decodeFromJsonElement(Movie.serializer(), it) }
internal val Change.at: Long get() = args?.long("at") ?: 0

/** What the server says about the film now; null when it did not say anything. A film without an entry is an empty one. */
internal fun Change.answered(): Entry? {
    val answer = answer as? JsonObject ?: return null
    val entry = if (method == "DELETE") answer["entry"] ?: return null else answer
    return if (entry is JsonNull) Entry() else AppJson.decodeFromJsonElement(Entry.serializer(), entry)
}

/** What the lists should know after the change. Follows `movies-library-mutations.ts`. */
internal fun Change.markAfter(): Mark? {
    val args = args ?: return null
    val was = args["was"]?.let { AppJson.decodeFromJsonElement(Mark.serializer(), it) } ?: return null
    answered()?.let { entry ->
        return entry.mark(was.match).copy(favouritedAt = if (entry.favourite) was.favouritedAt ?: at else null)
    }
    return when (kind) {
        Changes.WATCHLIST -> if (body.on("onWatchlist")) {
            was.copy(onWatchlist = true, addedAt = if (was.onWatchlist) was.addedAt else at, dismissed = false)
        } else was.copy(onWatchlist = false, addedAt = null)
        Changes.RATE -> was.copy(rating = body?.int("rating"))
        Changes.WATCH -> {
            val favourite = if (has("favourite")) body.on("favourite") else was.favourite
            was.copy(
                onWatchlist = false, addedAt = null, dismissed = false,
                rating = if (has("rating")) body?.int("rating") else was.rating,
                favourite = favourite, favouritedAt = if (favourite) was.favouritedAt ?: at else null,
                watchCount = args.int("watchCount") ?: 1, lastWatchedOn = args.string("lastWatchedOn"),
            )
        }
        Changes.EDIT_WATCH -> was.copy(lastWatchedOn = args.string("lastWatchedOn"))
        Changes.DELETE_WATCH -> {
            val left = args.int("watchCount") ?: 0
            was.copy(watchCount = left, lastWatchedOn = args.string("lastWatchedOn"), favourite = was.favourite && left > 0)
        }
        Changes.DISMISS -> was.copy(dismissed = true, onWatchlist = false, addedAt = null)
        Changes.UNDISMISS -> was.copy(dismissed = false)
        Changes.FAVOURITE -> was.copy(favourite = true, favouritedAt = was.favouritedAt ?: at)
        Changes.UNFAVOURITE -> was.copy(favourite = false, favouritedAt = null)
        else -> null
    }
}

private fun JsonObject?.on(name: String) = this?.string(name) == "true"

/** The entry of a film after the change; null when nothing is left of it. */
internal fun Entry?.after(change: Change): Entry? {
    change.answered()?.let { answer -> return answer.takeUnless { it.isEmpty } }
    val entry = this ?: Entry()
    val body = change.body
    val next = when (change.kind) {
        Changes.WATCHLIST -> if (body.on("onWatchlist")) {
            entry.copy(onWatchlist = true, watchlistAddedAt = entry.watchlistAddedAt ?: change.at, dismissed = false)
        } else entry.copy(onWatchlist = false, watchlistAddedAt = null)
        Changes.RATE -> entry.copy(rating = body?.int("rating"))
        Changes.WATCH -> entry.copy(
            onWatchlist = false, watchlistAddedAt = null, dismissed = false,
            rating = if (change.has("rating")) body?.int("rating") else entry.rating,
            favourite = if (change.has("favourite")) body.on("favourite") else entry.favourite,
            watches = ordered(entry.watches + Watch(change.newId ?: 0, body?.string("watchedOn"), body?.string("note"), change.at)),
        )
        Changes.EDIT_WATCH -> entry.copy(
            watches = ordered(entry.watches.map { watch ->
                if (watch.id != change.id("watches")) watch else watch.copy(
                    watchedOn = if (change.has("watchedOn")) body?.string("watchedOn") else watch.watchedOn,
                    note = if (change.has("note")) body?.string("note") else watch.note,
                )
            }),
        )
        Changes.DELETE_WATCH -> entry.watches.filter { it.id != change.id("watches") }.let { left ->
            entry.copy(watches = left, favourite = entry.favourite && left.isNotEmpty())
        }
        Changes.DISMISS -> entry.copy(dismissed = true, onWatchlist = false, watchlistAddedAt = null)
        Changes.UNDISMISS -> entry.copy(dismissed = false)
        Changes.FAVOURITE -> entry.copy(favourite = true)
        Changes.UNFAVOURITE -> entry.copy(favourite = false)
        else -> return this
    }
    return next.takeUnless { it.isEmpty }
}

/** As the server gives them: oldest day first, days unknown last. */
private fun ordered(watches: List<Watch>) =
    watches.sortedWith(compareBy<Watch, String?>(nullsLast()) { it.watchedOn }.thenBy { it.createdAt })
