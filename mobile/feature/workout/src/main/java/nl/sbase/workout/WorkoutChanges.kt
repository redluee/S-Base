package nl.sbase.workout

import java.time.LocalDate
import kotlin.math.abs
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

/**
 * Everything the user can do in the workout module, as a request for the outbox. Also meant for the dashboard, widgets
 * and shortcuts. To begin a workout use [Workouts.start], which also fills in the sets of last time.
 */
object WorkoutChanges {
    private fun change(
        kind: String, method: String, path: String, label: String, body: JsonObject? = null, args: JsonObject? = null,
        newId: Long? = null, idField: String = "id", merge: String? = null, settledBy: List<String> = emptyList(), file: LocalFile? = null,
    ) = Change(
        WorkoutDocs.MODULE, kind, method, path, body, args, newId, idField, file, merge = merge, settledBy = settledBy, label = label,
    )

    // Workouts.

    /**
     * Begins [session], which has a temporary id and everything in it that the server would fill in. The server makes
     * its own sets from the template, so a [save] always follows to make both sides the same.
     */
    fun start(session: Session) = change(
        "session.start", "POST", "/workouts/sessions", t("workout.app.change.start", "name" to session.name),
        body = body("templateId" to (session.templateId ?: nl.sbase.core.net.Omit), "force" to true, "startedAt" to session.startedAt),
        args = args("session", AppJson.encodeToJsonElement(Session.serializer(), session)),
        newId = session.sessionId, idField = "sessionId",
    )

    /**
     * Sends what is different from [before]; without it everything. The exercises always go as a whole and without their
     * ids, so the request can be repeated and merged, and never refers to a row that was replaced meanwhile.
     */
    fun save(session: Session, before: Session? = null): Change {
        val fields = buildList<Pair<String, Any?>> {
            if (before == null || before.name != session.name) session.name?.trim()?.ifEmpty { null }?.let { add("name" to it) }
            if (before == null || before.notes != session.notes) add("notes" to session.notes)
            if (before == null || before.exercises != session.exercises) add("exercises" to JsonArray(session.exercises.mapIndexed(::exerciseBody)))
            if (before == null || before.pausedAt != session.pausedAt || before.pausedSeconds != session.pausedSeconds) {
                add("pausedAt" to session.pausedAt)
                add("pausedSeconds" to session.pausedSeconds)
            }
            if (session.completedAt != null && before?.completedAt != session.completedAt) add("completedAt" to session.completedAt)
        }
        return change(
            "session.save", "PATCH", "/workouts/sessions/${session.sessionId}", t("workout.app.change.save", "name" to session.name),
            body = body(*fields.toTypedArray()), args = args("session", AppJson.encodeToJsonElement(Session.serializer(), session)),
            merge = "session:${session.sessionId}",
        )
    }

    private fun exerciseBody(index: Int, exercise: SessionExercise): JsonObject = body(
        "exerciseName" to exercise.exerciseName, "sortOrder" to index, "category" to exercise.category, "equipment" to exercise.equipment,
        "perSide" to if (exercise.bothSides) 1 else 0, "isAssisted" to if (exercise.assisted) 1 else 0, "restTime" to exercise.restTime,
        "sets" to exercise.sets.mapIndexed { place, set ->
            body(
                "setNumber" to place + 1, "reps" to set.reps, "weight" to set.weight?.let { if (exercise.assisted) -abs(it) else abs(it) },
                "distance" to set.distance, "duration" to set.duration, "rpe" to set.rpe, "heartRate" to set.heartRate,
                "completed" to set.completed, "editedFields" to set.editedFields,
            )
        },
    )

    fun deleteSession(id: Long, name: String?) =
        change("session.delete", "DELETE", "/workouts/sessions/$id", t("workout.app.change.delete", "name" to (name ?: t("Workout Session"))))

    // Templates.

    fun createTemplate(template: Template, id: Long = Ids.next()) = change(
        "template.create", "POST", "/workouts/templates", t("workout.app.change.template", "name" to template.name),
        body = templateBody(template), args = templateArgs(template.copy(templateId = id)), newId = id, idField = "templateId",
    )

    fun editTemplate(template: Template) = change(
        "template.edit", "PUT", "/workouts/templates/${template.templateId}", t("workout.app.change.template", "name" to template.name),
        body = templateBody(template), args = templateArgs(template),
    )

    fun deleteTemplate(template: TemplateItem) =
        change("template.delete", "DELETE", "/workouts/templates/${template.templateId}", t("workout.app.change.delete", "name" to template.name))

    fun orderTemplates(ids: List<Long>) = change(
        "template.reorder", "PATCH", "/workouts/templates/reorder", t("workout.app.change.order"),
        body = body("templateIds" to ids), merge = "templates.order",
    )

    private fun templateArgs(template: Template) = args("template", AppJson.encodeToJsonElement(Template.serializer(), template))

    private fun templateBody(template: Template): JsonObject = body(
        "name" to template.name, "description" to template.description, "targetMuscleGroups" to template.targetMuscleGroups,
        "estimatedTime" to template.estimatedTime, "icon" to template.icon,
        "exercises" to template.exercises.map { exercise ->
            val assisted = exercise.isAssisted != 0
            body(
                "exerciseName" to exercise.exerciseName, "category" to normalizeCategory(exercise.category), "sets" to exercise.defaultSets,
                "reps" to (exercise.defaultReps ?: 0), "weight" to exercise.defaultWeight?.let { if (assisted) -abs(it) else abs(it) },
                "distance" to exercise.defaultDistance, "duration" to exercise.defaultDuration, "rpe" to exercise.defaultRpe,
                "heartRate" to exercise.defaultHeartRate, "defaultRestTime" to (exercise.defaultRestTime ?: DEFAULT_REST_SECONDS),
                "equipment" to (exercise.equipment ?: "none"), "perSide" to exercise.perSide, "isAssisted" to exercise.isAssisted,
            )
        },
    )

    // Sports.

    fun logSport(sportId: Long, name: String, day: LocalDate = Dates.today()) =
        change("sport.log", "PUT", "/workouts/sport-days/$day/$sportId", "$name · ${Dates.short(day)}")

    fun unlogSport(sportId: Long, name: String, day: LocalDate = Dates.today()) =
        change("sport.unlog", "DELETE", "/workouts/sport-days/$day/$sportId", "$name · ${Dates.short(day)}")

    fun createSport(name: String, icon: String, id: Long = Ids.next()) =
        change("sport.create", "POST", "/workouts/sports", name, body("name" to name, "icon" to icon), newId = id, idField = "sportId")

    fun editSport(sport: Sport) =
        change("sport.edit", "PUT", "/workouts/sports/${sport.sportId}", sport.name, body("name" to sport.name, "icon" to sport.icon))

    fun removeSport(sport: Sport) = change("sport.remove", "DELETE", "/workouts/sports/${sport.sportId}", sport.name)

    // Exercises.

    fun mergeExercises(source: String, target: String) = change(
        "exercise.merge", "POST", "/workouts/exercises/merge", "$source → $target", body("sourceName" to source, "targetName" to target),
    )

    // Body.

    /** A new measurement, or new values for the one of that day. */
    fun saveMeasurement(date: LocalDate, values: Map<BodyField, Double?>, id: Long = Ids.next()) = change(
        "measurement.save", "POST", "/measurements", t("workout.app.change.measurement", "day" to Dates.short(date)),
        measurementBody(date, values), newId = id, idField = "measurementId",
    )

    fun editMeasurement(id: Long, date: LocalDate, values: Map<BodyField, Double?>) = change(
        "measurement.edit", "PUT", "/measurements/$id", t("workout.app.change.measurement", "day" to Dates.short(date)), measurementBody(date, values),
    )

    private fun measurementBody(date: LocalDate, values: Map<BodyField, Double?>) =
        JsonObject(body("date" to date.toString()) + body(*values.map { (field, value) -> field.id to value }.toTypedArray()))

    fun deleteMeasurement(measurement: Measurement) = change(
        "measurement.delete", "DELETE", "/measurements/${measurement.measurementId}", t("workout.app.change.delete", "name" to t("Meting")),
    )

    /** Sends the file and then puts it with the measurement. */
    fun addPhoto(measurementId: Long, file: LocalFile): List<Change> = listOf(
        change("measurement.upload", "POST", "/measurements/upload", t("workout.app.change.photo"), file = file),
        change(
            "measurement.photo", "POST", "/measurements/$measurementId/photos", t("workout.app.change.photo"),
            body("filePath" to file.url), args = body("photoId" to Ids.next()), settledBy = listOf("workout.photoInUse"),
        ),
    )

    fun deletePhoto(photoId: Long) = change("measurement.photoDelete", "DELETE", "/measurements/photos/$photoId", t("Delete photo"))

    private fun args(name: String, value: JsonElement) = JsonObject(mapOf(name to value))
}
