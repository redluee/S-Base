package nl.sbase.workout

import java.net.URLEncoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.core.store.doc
import nl.sbase.core.store.double
import nl.sbase.core.store.long
import nl.sbase.core.store.string
import nl.sbase.core.ui.Dates

/** What the workout module keeps on the phone. Every reducer understands the changes of [WorkoutChanges]. */
object WorkoutDocs {
    const val MODULE = "workout"

    /** In the order of the user. */
    val templates = doc<List<TemplateItem>>("/workouts/templates", MODULE) { list, change -> list?.let { reduceTemplates(it, change) } }

    fun template(id: Long) = doc<Template>("/workouts/templates/$id", MODULE) { value, change -> reduceTemplate(id, value, change) }

    /** Running and finished workouts together, newest first. */
    val sessions = doc<List<SessionItem>>("/workouts/sessions", MODULE) { list, change -> reduceSessions(list, change) }

    fun session(id: Long) = doc<Session>("/workouts/sessions/$id", MODULE) { value, change -> reduceSession(id, value, change) }

    /** Every sport of the user, also the removed ones, and what was done on which day. */
    val activity = doc<ActivityHistory>("/workouts/activity", MODULE) { value, change -> value?.let { reduceActivity(it, change) } }

    val exercises = doc<List<ExerciseItem>>("/workouts/exercises", MODULE) { list, change -> list?.let { reduceExercises(it, change) } }

    /** Every finished workout with this exercise, also used for "last time" and for personal records. */
    fun progress(name: String): Doc<ExerciseProgress> {
        val key = exerciseKey(name)
        val path = URLEncoder.encode(name.trim(), "UTF-8").replace("+", "%20")
        return doc("/workouts/exercises/$path/progress", MODULE) { value, change -> value?.let { reduceProgress(key, it, change) } }
    }

    val records = doc<List<ExerciseRecord>>("/workouts/records", MODULE)

    val measurements = doc<List<Measurement>>("/measurements", MODULE) { list, change -> list?.let { reduceMeasurements(it, change) } }

    val offline: List<Doc<*>> get() = listOf(sessions, templates, activity, exercises, records, measurements)

    /** What the lists leave out and is not on the phone yet: running workouts, templates, every exercise and the latest workouts. */
    suspend fun missing(store: Store): List<Doc<*>> {
        val (running, finished) = store.peek(sessions).orEmpty().partition { it.isActive }
        val wanted = running.map { session(it.sessionId) } + store.peek(templates).orEmpty().map { template(it.templateId) } +
            store.peek(exercises).orEmpty().map { progress(it.name) } + finished.take(LATEST).map { session(it.sessionId) }
        return wanted.filter { store.peek(it) == null }
    }

    private const val LATEST = 25
}

private fun Change.session(): Session? = args?.get("session")?.let { AppJson.decodeFromJsonElement(Session.serializer(), it) }
private fun Change.template(): Template? = args?.get("template")?.let { AppJson.decodeFromJsonElement(Template.serializer(), it) }

private fun <T> List<T>.put(item: T, same: (T) -> Boolean): List<T> = if (any(same)) map { if (same(it)) item else it } else this + item

internal fun reduceTemplates(list: List<TemplateItem>, change: Change): List<TemplateItem> = when (change.kind) {
    "template.create" -> change.template()?.let { new ->
        val id = change.newId ?: new.templateId
        list.put(new.copy(templateId = id).item()) { it.templateId == id }
    } ?: list
    "template.edit" -> change.template()?.let { new -> list.map { if (it.templateId == change.id("templates")) new.copy(templateId = it.templateId).item() else it } } ?: list
    "template.delete" -> list.filterNot { it.templateId == change.id("templates") }
    "template.reorder" -> {
        val order = (change.body?.get("templateIds") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull }
        list.sortedBy { item -> order.indexOf(item.templateId).let { if (it < 0) order.size else it } }
    }
    else -> list
}

internal fun reduceTemplate(id: Long, value: Template?, change: Change): Template? = when (change.kind) {
    "template.create" -> if (change.newId == id) change.template()?.copy(templateId = id) else value
    "template.edit" -> if (change.id("templates") == id) change.template()?.copy(templateId = id) else value
    "exercise.merge" -> value?.copy(exercises = value.exercises.map { if (change.merges(it.exerciseName)) it.copy(exerciseName = change.mergeTarget) else it })
    else -> value
}

private fun Change.merges(name: String) = exerciseKey(name) == exerciseKey(body?.string("sourceName").orEmpty())
private val Change.mergeTarget get() = body?.string("targetName").orEmpty()

internal fun reduceSession(id: Long, value: Session?, change: Change): Session? = when (change.kind) {
    "session.start" -> if (change.newId == id) change.session()?.copy(sessionId = id) else value
    "session.save" -> if (change.id("sessions") == id) change.session()?.let { saved(value, it.copy(sessionId = id), change) } ?: value else value
    "exercise.merge" -> value?.copy(exercises = value.exercises.map { if (change.merges(it.exerciseName)) it.copy(exerciseName = change.mergeTarget) else it })
    else -> value
}

/** Only what the change really sends; the rest may be newer on the server. */
private fun saved(value: Session?, new: Session, change: Change): Session {
    if (value == null) return new
    return value.copy(
        name = if (change.has("name")) new.name else value.name,
        notes = if (change.has("notes")) new.notes else value.notes,
        completedAt = if (change.has("completedAt")) new.completedAt else value.completedAt,
        pausedAt = if (change.has("pausedAt")) new.pausedAt else value.pausedAt,
        pausedSeconds = if (change.has("pausedSeconds")) new.pausedSeconds else value.pausedSeconds,
        exercises = if (change.has("exercises")) new.exercises else value.exercises,
    )
}

internal fun reduceSessions(list: List<SessionItem>?, change: Change): List<SessionItem>? = when (change.kind) {
    "session.start" -> change.session()?.let { new ->
        val item = new.copy(sessionId = change.newId ?: new.sessionId).item()
        (listOf(item) + list.orEmpty().filterNot { it.sessionId == item.sessionId }).sortedByDescending { Dates.moment(it.startedAt) }
    } ?: list
    "session.save" -> change.session()?.let { new ->
        list?.map { item ->
            if (item.sessionId != change.id("sessions")) item
            else {
                val next = new.copy(sessionId = item.sessionId).item()
                if (change.has("exercises")) next
                else next.copy(exerciseCount = item.exerciseCount, completedSetsCount = item.completedSetsCount, totalSetsCount = item.totalSetsCount, volume = item.volume)
            }
        }
    } ?: list
    "session.delete" -> list?.filterNot { it.sessionId == change.id("sessions") }
    else -> list
}

internal fun reduceActivity(value: ActivityHistory, change: Change): ActivityHistory {
    val id = change.id("sports")
    val day = change.pathValue("sport-days")
    return when (change.kind) {
        "session.save" -> {
            val session = change.session() ?: return value
            val sessionId = change.id("sessions") ?: return value
            val date = Dates.day(session.completedAt) ?: return value
            value.copy(workouts = value.workouts.put(WorkoutDay(sessionId, session.name, date.toString())) { it.sessionId == sessionId })
        }
        "session.delete" -> value.copy(workouts = value.workouts.filterNot { it.sessionId == change.id("sessions") })
        "sport.create" -> {
            val sport = Sport(change.newId ?: return value, change.body?.string("name").orEmpty(), change.body?.string("icon") ?: "other")
            value.copy(sports = value.sports.put(sport) { it.sportId == sport.sportId })
        }
        "sport.edit" -> value.copy(
            sports = value.sports.map { if (it.sportId == id) it.copy(name = change.body?.string("name") ?: it.name, icon = change.body?.string("icon") ?: it.icon) else it },
        )
        "sport.remove" -> if (value.sportDays.any { it.sportId == id }) {
            value.copy(sports = value.sports.map { if (it.sportId == id) it.copy(hidden = true) else it })
        } else value.copy(sports = value.sports.filterNot { it.sportId == id })
        "sport.log", "sport.unlog" -> {
            val entry = SportDay(day ?: return value, change.pathValue(day)?.toLongOrNull() ?: return value)
            value.copy(sportDays = if (change.kind == "sport.log") value.sportDays.filterNot { it == entry } + entry else value.sportDays - entry)
        }
        else -> value
    }
}

private fun List<ExerciseItem>.including(all: List<ExerciseItem>): List<ExerciseItem> {
    val known = map { exerciseKey(it.name) }.toSet()
    val new = all.filter { exerciseKey(it.name) !in known }.distinctBy { exerciseKey(it.name) }
    return if (new.isEmpty()) this else (this + new).sortedBy { it.name.lowercase() }
}

internal fun reduceExercises(list: List<ExerciseItem>, change: Change): List<ExerciseItem> = when (change.kind) {
    "template.create", "template.edit" -> list.including(
        change.template()?.exercises.orEmpty().map { ExerciseItem(it.exerciseName, normalizeEquipment(it.equipment), category = it.category) },
    )
    "session.save" -> change.session()?.takeIf { !it.isActive }?.let { session ->
        list.including(session.exercises.map { ExerciseItem(it.exerciseName, normalizeEquipment(it.equipment), category = it.category) })
    } ?: list
    "exercise.merge" -> {
        val source = list.firstOrNull { change.merges(it.name) }
        list.filterNot { change.merges(it.name) }.including(listOf(ExerciseItem(change.mergeTarget, source?.equipment, category = source?.category)))
    }
    else -> list
}

internal fun reduceProgress(key: String, value: ExerciseProgress, change: Change): ExerciseProgress {
    val id = change.id("sessions")
    val others = value.sessions.filterNot { it.sessionId == id }
    return when (change.kind) {
        "session.delete" -> value.copy(sessions = others)
        "session.save" -> {
            val session = change.session()?.takeIf { !it.isActive } ?: return value
            if (id == null || !change.has("exercises")) return value
            val mine = session.exercises.filter { exerciseKey(it.exerciseName) == key }
            val entry = ProgressSession(id, session.startedAt, session.name, normalizeEquipment(mine.firstOrNull()?.equipment), mine.flatMap { it.sets })
            val sessions = if (mine.isEmpty()) others else (others + entry).sortedBy { Dates.moment(it.startedAt) }
            value.copy(sessions = sessions, category = value.category ?: mine.firstOrNull()?.category)
        }
        else -> value
    }
}

internal fun reduceMeasurements(list: List<Measurement>, change: Change): List<Measurement> {
    val id = change.id("measurements")
    return when (change.kind) {
        "measurement.save", "measurement.edit" -> {
            val target = change.newId ?: id ?: return list
            val body = change.body ?: return list
            val date = body.string("date") ?: return list
            val before = list.firstOrNull { it.measurementId == target || it.date == date }
            val next = measurementOf(target, date, before?.photos.orEmpty()) { field -> if (change.has(field.id)) body.double(field.id) else before?.let(field.value) }
            (list.filterNot { it === before } + next).sortedByDescending { it.date }
        }
        "measurement.delete" -> list.filterNot { it.measurementId == id }
        "measurement.photo" -> {
            val answer = (change.answer as? JsonObject)?.let { runCatching { AppJson.decodeFromJsonElement(Measurement.serializer(), it) }.getOrNull() }
            val photo = MeasurementPhoto(change.args?.long("photoId") ?: return list, change.body?.string("filePath").orEmpty())
            list.map { if (it.measurementId != id) it else if (answer != null) it.copy(photos = answer.photos) else it.copy(photos = it.photos + photo) }
        }
        "measurement.photoDelete" -> {
            val photo = change.id("photos")
            list.map { row -> if (row.photos.any { it.photoId == photo }) row.copy(photos = row.photos.filterNot { it.photoId == photo }) else row }
        }
        else -> list
    }
}
