package nl.sbase.workout

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import nl.sbase.core.net.Omit
import nl.sbase.core.net.body
import nl.sbase.core.text.t

// Sharing templates and workouts as JSON. Ports of `templates/template-json.ts` and `(main)/history/session-export.ts`.

private val Pretty = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

private fun JsonObject.pretty() = Pretty.encodeToString(JsonElement.serializer(), this)

private fun orOmit(value: Any?): Any = value ?: Omit
private fun Double?.whole(): Number? = this?.let { if (it == it.toLong().toDouble()) it.toLong() else it }

fun Template.toJsonText(): String = body(
    "name" to name,
    "description" to orOmit(description?.ifBlank { null }),
    "targetMuscleGroups" to orOmit(targetMuscleGroups?.ifBlank { null }),
    "estimatedTime" to orOmit(estimatedTime),
    "icon" to orOmit(icon),
    "exercises" to exercises.map { exercise ->
        body(
            "exerciseName" to exercise.exerciseName,
            "category" to orOmit(exercise.category),
            "sets" to exercise.defaultSets,
            "reps" to orOmit(exercise.defaultReps),
            "weight" to orOmit(exercise.defaultWeight.whole()),
            "distance" to orOmit(exercise.defaultDistance?.takeIf { it > 0 }.whole()),
            "duration" to orOmit(exercise.defaultDuration?.takeIf { it > 0 }),
            "defaultRestTime" to orOmit(exercise.defaultRestTime?.takeIf { it > 0 }),
            "equipment" to orOmit(exercise.equipment),
            "perSide" to orOmit(exercise.perSide.takeIf { it != 0 }),
            "isAssisted" to orOmit(exercise.isAssisted.takeIf { it != 0 }),
            "rpe" to orOmit(exercise.defaultRpe.whole()),
            "heartRate" to orOmit(exercise.defaultHeartRate),
        )
    },
).pretty()

fun Session.toJsonText(): String = body(
    "name" to (name?.ifBlank { null } ?: "Workout Session"),
    "notes" to orOmit(notes?.ifBlank { null }),
    "exercises" to exercises.map { exercise ->
        body(
            "exerciseName" to exercise.exerciseName,
            "category" to orOmit(exercise.category),
            "equipment" to orOmit(exercise.equipment),
            "perSide" to orOmit(exercise.perSide?.takeIf { it != 0 }),
            "sets" to exercise.sets.map { set ->
                body(
                    "setNumber" to set.setNumber,
                    "reps" to orOmit(set.reps),
                    "weight" to orOmit(set.weight?.takeIf { it != 0.0 }.whole()),
                    "distance" to orOmit(set.distance?.takeIf { it > 0 }.whole()),
                    "duration" to orOmit(set.duration?.takeIf { it > 0 }),
                )
            },
        )
    },
).pretty()

/** Reads a template from here or from elsewhere. Gives the template, or what is wrong with the text. */
fun parseTemplateJson(text: String): Pair<Template?, String?> {
    val root = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null to t("Invalid JSON format")
    val name = root.text("name", "title") ?: return null to t("Template name is required in JSON")
    val rows = (root["exercises"] as? JsonArray).orEmpty()
    if (rows.isEmpty()) return null to t("At least one exercise is required in JSON")
    val exercises = rows.mapIndexed { index, row ->
        val item = row as? JsonObject
        val title = item?.text("exerciseName", "name") ?: return null to "${t("Exercise")} #${index + 1}: ${t("Exercise name is required.")}"
        exerciseFrom(item, title)
    }
    return Template(
        0, name, root.text("description", "notes"), root.text("targetMuscleGroups"), root.figure("estimatedTime")?.roundToInt(),
        root.text("icon")?.takeIf { it in WORKOUT_ICONS }, exercises,
    ) to null
}

private fun exerciseFrom(item: JsonObject, name: String): TemplateExercise {
    val listed = item["sets"] as? JsonArray
    val first = listed?.firstOrNull() as? JsonObject ?: JsonObject(emptyMap())
    val distance = item.figure("defaultDistance", "distance") ?: first.figure("distance")
    val duration = item.figure("defaultDuration", "duration") ?: first.figure("duration")
    val reps = item.figure("defaultReps", "reps") ?: first.figure("reps") ?: if ((distance ?: 0.0) > 0 || (duration ?: 0.0) > 0) 0.0 else DEFAULT_REPS.toDouble()
    val sets = item.figure("defaultSets") ?: listed?.size?.toDouble() ?: item.figure("sets") ?: 1.0
    val weight = item.figure("defaultWeight", "weight") ?: first.figure("weight")
    val assisted = if (item.containsKey("isAssisted")) item.flag("isAssisted") else weight != null && weight < 0
    return TemplateExercise(
        exerciseName = name,
        category = item.text("category")?.let(::normalizeCategory) ?: DEFAULT_CATEGORY,
        defaultSets = sets.roundToInt().coerceIn(1, MAX_SETS),
        defaultReps = max(0, reps.roundToInt()),
        defaultWeight = weight?.let { if (assisted) -abs(it) else abs(it) },
        defaultDistance = distance, defaultDuration = duration?.roundToInt(),
        defaultRpe = item.figure("defaultRpe", "rpe"), defaultHeartRate = item.figure("defaultHeartRate", "heartRate")?.roundToInt(),
        defaultRestTime = item.figure("defaultRestTime", "restTime")?.roundToInt(),
        equipment = normalizeEquipment(item.text("equipment")),
        perSide = if (item.flag("perSide")) 1 else 0, isAssisted = if (assisted) 1 else 0,
    )
}

private fun JsonObject.text(vararg names: String): String? =
    names.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.contentOrNull }?.trim()?.ifEmpty { null }

private fun JsonObject.flag(name: String): Boolean {
    val value = this[name] as? JsonPrimitive ?: return false
    return value.booleanOrNull ?: ((value.contentOrNull?.toDoubleOrNull() ?: 0.0) != 0.0)
}

private val FIRST_NUMBER = Regex("^\\s*-?\\d+(\\.\\d+)?")

/** Files made elsewhere also hold "8", "22,5" or "8-12": the first number counts. */
private fun JsonObject.figure(vararg names: String): Double? = names.firstNotNullOfOrNull { name ->
    (this[name] as? JsonPrimitive)?.contentOrNull?.replace(',', '.')?.let { FIRST_NUMBER.find(it)?.value?.trim()?.toDoubleOrNull() }
}

// A template out of a finished workout, from `templates/session-to-template.ts`.

fun Session.toTemplate(): Template = Template(
    0, name.orEmpty().trim(),
    estimatedTime = completedAt?.let { (activeSeconds() / 60.0).roundToInt() }?.takeIf { it > 0 },
    exercises = exercises.sortedBy { it.sortOrder }.filter { it.exerciseName.isNotBlank() }.map { exercise ->
        val done = exercise.sets.filter { it.done }
        val reference = done.ifEmpty { exercise.sets }.maxByOrNull { abs(it.weight ?: 0.0) }
        val other = (reference?.duration ?: 0) > 0 || (reference?.distance ?: 0.0) > 0
        TemplateExercise(
            exerciseName = exercise.exerciseName, category = exercise.category, equipment = exercise.equipment,
            defaultSets = max(1, if (done.isNotEmpty()) done.size else exercise.sets.size),
            defaultReps = reference?.reps ?: if (other) 0 else null,
            defaultWeight = reference?.weight?.takeIf { it != 0.0 },
            defaultDistance = reference?.distance?.takeIf { it > 0 }, defaultDuration = reference?.duration?.takeIf { it > 0 },
            defaultRpe = reference?.rpe, defaultHeartRate = reference?.heartRate, defaultRestTime = exercise.restTime ?: DEFAULT_REST_SECONDS,
            perSide = if (exercise.bothSides) 1 else 0, isAssisted = if (exercise.assisted) 1 else 0,
        )
    },
)
