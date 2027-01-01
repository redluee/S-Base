package nl.sbase.photos

import nl.sbase.core.store.Change
import nl.sbase.core.store.bool
import nl.sbase.core.store.double
import nl.sbase.core.store.string

/** What a change does to photos: [before] are the ones it names, [on] gives a photo as it will be, or null when it is gone. */
internal class Effect(val before: List<Asset>, private val touches: (Asset) -> Boolean, private val patch: (Asset) -> Asset?) {
    fun on(asset: Asset): Asset? = if (touches(asset)) patch(asset) else asset

    /** How many photos more fit a condition after the change. */
    fun gain(test: (Asset) -> Boolean): Int = before.sumOf { asset ->
        (if (on(asset)?.let(test) == true) 1 else 0) - (if (test(asset)) 1 else 0)
    }
}

private val effects = object : LinkedHashMap<String, Effect>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: Map.Entry<String, Effect>) = size > 64
}

/** Every document asks for the same few changes, and some carry hundreds of photos. */
internal fun Change.effect(): Effect? {
    val cacheKey = "$key ${path.hashCode()} ${args?.string("eventId")} ${args?.string("placeId")}"
    synchronized(effects) { effects[cacheKey]?.let { return it } }
    val made = makeEffect() ?: return null
    synchronized(effects) { effects[cacheKey] = made }
    return made
}

private fun Change.makeEffect(): Effect? {
    fun named(patch: (Asset) -> Asset?): Effect {
        val before = arg<List<Asset>>("assets").orEmpty()
        val ids = before.mapTo(HashSet()) { it.id }
        return Effect(before, { it.id in ids }, patch)
    }
    fun all(test: (Asset) -> Boolean, before: List<Asset> = emptyList(), patch: (Asset) -> Asset?) = Effect(before, test, patch)
    val eventId = args?.string("eventId")
    val id = pathValue("events")
    return when (kind) {
        PhotoChanges.FAVORITE -> (args?.bool("on") == true).let { on -> named { it.copy(favorite = on) } }
        PhotoChanges.TRASH -> named { it.copy(deletedAt = args?.string("at")) }
        PhotoChanges.RESTORE -> named { it.copy(deletedAt = null) }
        PhotoChanges.PURGE -> named { null }
        PhotoChanges.EMPTY_TRASH -> all({ it.deletedAt != null }) { null }
        PhotoChanges.MOVE, PhotoChanges.EVENT_CREATE -> named { it.copy(eventId = eventId) }
        PhotoChanges.PLACE -> args?.string("placeId")?.let { PlaceRef(it, args?.string("placeName").orEmpty()) }.let { place -> named { it.copy(place = place) } }
        PhotoChanges.DATE -> args?.string("takenAt")?.let { at -> named { it.copy(takenAt = at) } }
        PhotoChanges.EVENT_DISMISS, PhotoChanges.EVENT_DELETE -> all({ it.eventId == id }) { it.copy(eventId = null) }
        PhotoChanges.EVENT_MERGE -> args?.string("otherId").let { other -> all({ it.eventId == other }, arg<List<Asset>>("assets").orEmpty()) { it.copy(eventId = id) } }
        PhotoChanges.EVENT_SPLIT -> args?.string("at")?.let { at -> all({ it.eventId == id && it.takenAt >= at }, arg<List<Asset>>("assets").orEmpty()) { it.copy(eventId = eventId) } }
        PhotoChanges.PLACE_DELETE -> pathValue("places").let { place -> all({ it.place?.id == place }) { it.copy(place = null) } }
        PhotoChanges.PLACE_UPDATE -> pathValue("places").let { place ->
            val name = body?.string("name")
            all({ it.place?.id == place && name != null }) { it.copy(place = PlaceRef(place!!, name!!)) }
        }
        else -> null
    }
}

internal val newestFirst = compareByDescending<Asset> { it.takenAt }.thenByDescending { it.id }

/** Without an answer there is still something to show for a moment or place that was just made. */
internal fun AssetPage?.reduce(query: AssetQuery, cursor: String?, change: Change): AssetPage? {
    val made = query.eventId?.let(PhotoChanges::isTemporary) == true || query.placeId?.let(PhotoChanges::isTemporary) == true
    val effect = change.effect() ?: return this
    val page = this ?: if (made && cursor == null) AssetPage() else return null
    val known = page.assets.mapTo(HashSet()) { it.id }
    val kept = page.assets.mapNotNull { asset ->
        val after = effect.on(asset)
        if (after == null || after !== asset && !query.holds(after)) null else after
    }
    val end = if (page.next == null) "" else page.assets.lastOrNull()?.takenAt.orEmpty()
    val start = cursorTime(cursor) ?: "~"
    val outside = effect.before.filter { it.id !in known }
    val arriving = if (query.personId != null) emptyList() else outside.mapNotNull(effect::on).filter(query::holds)
    val here = arriving.filter { it.takenAt in end..start }
    val leftElsewhere = if (query.personId != null) 0 else outside.count(query::holds)
    val total = page.total - (page.assets.size - kept.size) + arriving.size - leftElsewhere
    if (here.isEmpty() && kept == page.assets && total == page.total) return page
    return AssetPage(if (here.isEmpty() && change.kind != PhotoChanges.DATE) kept else (kept + here).sortedWith(newestFirst), page.next, maxOf(0, total))
}

private fun Event.with(effect: Effect): Event {
    val gain = effect.gain { it.eventId == id && it.deletedAt == null }
    val newCover = cover?.let(effect::on)?.takeIf { it.deletedAt == null && it.eventId == id }
    // Photos that join can stretch a moment. How far it shrinks when one leaves, only the server knows.
    val joined = effect.before.mapNotNull(effect::on).filter { it.eventId == id && it.deletedAt == null }.map { it.takenAt }
    return copy(
        count = maxOf(0, count + gain), cover = newCover ?: cover.takeIf { gain == 0 },
        startAt = (joined + startAt).min(), endAt = (joined + endAt).max(),
    )
}

internal fun reduceEvent(id: String, value: Event?, change: Change): Event? {
    val own = change.pathValue("events") == id
    return when {
        change.kind == PhotoChanges.EVENT_CREATE && change.args?.string("eventId") == id -> change.arg<Event>("event")
        change.kind == PhotoChanges.EVENT_SPLIT && change.args?.string("eventId") == id -> change.arg<Event>("made")
        value == null -> null
        change.kind == PhotoChanges.EVENT_SPLIT && own -> change.arg<Event>("kept") ?: value
        change.kind == PhotoChanges.EVENT_MERGE && own -> change.arg<Event>("merged") ?: value
        change.kind == PhotoChanges.EVENT_UPDATE && own -> value.copy(
            title = change.body?.string("title") ?: value.title, status = "confirmed", cover = change.arg<Asset>("cover") ?: value.cover,
        )
        change.kind in setOf(PhotoChanges.EVENT_DELETE, PhotoChanges.EVENT_DISMISS, PhotoChanges.EVENT_MERGE, PhotoChanges.EVENT_SPLIT) -> value
        else -> change.effect()?.let { value.with(it) } ?: value
    }
}

internal fun Timeline.reduce(change: Change, before: String?): Timeline {
    val id = change.pathValue("events")
    fun make(event: Event?, preview: List<Asset>): List<Chapter> {
        val last = chapters.lastOrNull()?.let { it.event?.startAt ?: it.startAt }
        val fits = event != null && (before == null || event.startAt < before) && (next == null || last == null || event.startAt >= last)
        return if (fits && chapters.none { it.event?.id == event.id }) listOf(Chapter("event", event, preview = preview)) else emptyList()
    }
    val effect = change.effect()
    val changed: List<Chapter> = when (change.kind) {
        PhotoChanges.EVENT_DISMISS, PhotoChanges.EVENT_DELETE -> chapters.map { chapter ->
            val event = chapter.event
            if (event?.id != id || event == null) chapter
            else Chapter("everyday", null, event.startAt, event.endAt, event.count, chapter.preview.map { it.copy(eventId = null) })
        }
        PhotoChanges.EVENT_MERGE -> {
            val other = change.args?.string("otherId")
            val extra = chapters.firstOrNull { it.event?.id == other }?.preview.orEmpty()
            chapters.filter { it.event?.id != other }.map { chapter ->
                if (chapter.event?.id != id) chapter
                else chapter.copy(event = change.arg<Event>("merged") ?: chapter.event, preview = (chapter.preview + extra).sortedBy { it.takenAt }.take(8))
            }
        }
        PhotoChanges.EVENT_SPLIT -> {
            val at = change.args?.string("at").orEmpty()
            chapters.map { chapter ->
                if (chapter.event?.id != id) chapter
                else chapter.copy(event = change.arg<Event>("kept") ?: chapter.event, preview = chapter.preview.filter { it.takenAt < at })
            } + make(change.arg<Event>("made"), change.arg<List<Asset>>("preview").orEmpty())
        }
        PhotoChanges.EVENT_UPDATE -> chapters.map { chapter ->
            if (chapter.event?.id != id) chapter else chapter.copy(event = reduceEvent(id!!, chapter.event, change))
        }
        else -> if (effect == null) chapters else {
            val made = if (change.kind == PhotoChanges.EVENT_CREATE) make(change.arg<Event>("event"), effect.before.mapNotNull(effect::on).sortedBy { it.takenAt }.take(8)) else emptyList()
            chapters.mapNotNull { it.with(effect) } + made
        }
    }
    return if (changed == chapters) this else copy(chapters = changed.sortedByDescending { it.event?.startAt ?: it.startAt })
}

private fun Chapter.with(effect: Effect): Chapter? {
    val inside: (Asset) -> Boolean = { asset ->
        asset.deletedAt == null && if (event != null) asset.eventId == event.id else asset.eventId == null && asset.takenAt in startAt..endAt
    }
    val shown = preview.mapNotNull { asset -> effect.on(asset)?.takeIf { it === asset || inside(it) } }
    val result = if (event != null) copy(event = event.with(effect), preview = shown) else copy(count = count + effect.gain(inside), preview = shown)
    return result.takeIf { (it.event?.count ?: it.count) > 0 }
}

internal fun List<Flashback>.reduceFlashbacks(change: Change): List<Flashback> {
    val effect = change.effect()
    return map { flashback ->
        val title = if (change.kind == PhotoChanges.EVENT_UPDATE && flashback.eventId == change.pathValue("events")) change.body?.string("title") else null
        flashback.copy(
            title = title ?: flashback.title,
            assets = if (effect == null) flashback.assets else flashback.assets.mapNotNull { asset -> effect.on(asset)?.takeIf { it.deletedAt == null } },
        )
    }
}

internal fun List<MonthCount>.reduceMonths(change: Change): List<MonthCount> {
    val effect = change.effect()?.takeIf { it.before.isNotEmpty() } ?: return this
    val months = (map { it.month } + effect.before.mapNotNull { effect.on(it)?.month }).distinct()
    return months.map { month ->
        MonthCount(month, (firstOrNull { it.month == month }?.count ?: 0) + effect.gain { it.month == month && it.deletedAt == null })
    }.filter { it.count > 0 }.sortedByDescending { it.month }
}

internal fun List<YearCount>.reduceYears(change: Change): List<YearCount> {
    val effect = change.effect() ?: return this
    return map { year ->
        year.copy(count = year.count + effect.gain { it.takenAt.startsWith(year.year) && it.deletedAt == null }, cover = year.cover?.let(effect::on))
    }.filter { it.count > 0 }
}

internal fun List<Place>.reducePlaces(change: Change): List<Place> {
    val id = change.pathValue("places")
    return when (change.kind) {
        PhotoChanges.PLACE_CREATE -> change.arg<Place>("place")?.takeIf { place -> place.custom && none { it.id == place.id } }?.let { this + it } ?: this
        PhotoChanges.PLACE_UPDATE -> map {
            if (it.id != id) it
            else it.copy(name = change.body?.string("name") ?: it.name, lat = change.body?.double("lat"), lon = change.body?.double("lon"))
        }
        PhotoChanges.PLACE_DELETE -> filter { it.id != id }
        else -> {
            val effect = change.effect() ?: return this
            map { place ->
                val inside: (Asset) -> Boolean = { it.place?.id == place.id && it.deletedAt == null }
                val cover = place.cover?.let(effect::on)?.takeIf(inside) ?: effect.before.mapNotNull(effect::on).firstOrNull(inside)
                place.copy(count = maxOf(0, place.count + effect.gain(inside)), cover = cover)
            }.filter { it.custom || it.count > 0 }
        }
    }
}

internal fun List<Person>.reducePeople(change: Change): List<Person> {
    val id = change.pathValue("people")
    return when (change.kind) {
        PhotoChanges.PERSON_UPDATE -> map {
            if (it.id != id) it else it.copy(
                name = change.body?.string("name") ?: it.name, hidden = change.body?.bool("hidden") ?: it.hidden,
                faceId = change.body?.string("coverFaceId") ?: it.faceId,
            )
        }
        PhotoChanges.PERSON_MERGE -> {
            val other = firstOrNull { it.id == change.body?.string("otherId") } ?: return this
            filter { it.id != other.id }.map { if (it.id != id) it else it.copy(name = it.name ?: other.name, count = it.count + other.count) }
        }
        PhotoChanges.FACE_ANSWER -> if (change.body?.bool("same") != true) this else map {
            if (it.id == change.body?.string("personId")) it.copy(count = it.count + 1) else it
        }
        else -> this
    }
}

internal fun Reviews.reduce(change: Change): Reviews {
    val left = when (change.kind) {
        PhotoChanges.FACE_ANSWER -> questions.filterNot { it.face.id == change.pathValue("faces") && it.person.id == change.body?.string("personId") }
        PhotoChanges.FACE_PERSON -> questions.filterNot { it.face.id == change.pathValue("faces") }
        PhotoChanges.PERSON_MERGE -> questions.filterNot { it.person.id == change.body?.string("otherId") }
        else -> return this
    }
    return Reviews(left, maxOf(left.size, remaining - (questions.size - left.size)))
}

internal fun Detail.reduce(change: Change): Detail {
    fun face(person: PersonRef?) = copy(
        faces = faces.map { box ->
            when {
                box.id == change.pathValue("faces") -> box.copy(person = person, confirmed = person != null)
                // One person is on a photo once.
                person != null && person.id.isNotEmpty() && box.person?.id == person.id -> box.copy(person = null, confirmed = false)
                else -> box
            }
        },
    )
    return when (change.kind) {
        PhotoChanges.FACE_PERSON -> if (faces.any { it.id == change.pathValue("faces") }) face(change.arg("person")) else this
        PhotoChanges.FACE_ANSWER -> if (change.body?.bool("same") == true && faces.any { it.id == change.pathValue("faces") }) face(change.arg("person")) else this
        PhotoChanges.PERSON_UPDATE -> change.body?.string("name")?.let { name ->
            copy(faces = faces.map { if (it.person?.id == change.pathValue("people")) it.copy(person = it.person!!.copy(name = name)) else it })
        } ?: this
        PhotoChanges.EVENT_UPDATE -> if (event?.id == change.pathValue("events")) copy(event = event?.copy(title = change.body?.string("title") ?: event.title)) else this
        else -> {
            val asset = asset
            val after = change.effect()?.on(asset) ?: return this
            if (after === asset) return this
            val newEvent = when {
                after.eventId == eventId -> event
                after.eventId == null -> null
                else -> EventRef(after.eventId, (change.arg<Event>("event") ?: change.arg<Event>("made") ?: change.arg<Event>("merged"))?.title.orEmpty())
            }
            with(after).copy(event = newEvent)
        }
    }
}
