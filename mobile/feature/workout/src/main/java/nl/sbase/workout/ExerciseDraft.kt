package nl.sbase.workout

import kotlin.math.abs
import kotlinx.serialization.Serializable

/** One exercise as it is typed, in a template and in a workout. Ports of `tracking-fields.ts` and `session/edit-exercise.ts`. */
@Serializable
data class ExerciseDraft(
    val id: String = "",
    val name: String = "",
    val category: String = DEFAULT_CATEGORY,
    val equipment: String = "",
    val sets: String = DEFAULT_SETS.toString(),
    val reps: String = DEFAULT_REPS.toString(),
    val weight: String = "",
    val distance: String = "",
    val inMeters: Boolean = false,
    val duration: String = "",
    val rest: String = clockInput(DEFAULT_REST_SECONDS),
    val rpe: String = "",
    val heartRate: String = "",
    val perSide: Boolean = false,
    val assisted: Boolean = false,
    val tracksReps: Boolean = true,
    val tracksTime: Boolean = false,
    val tracksWeight: Boolean = true,
    val tracksDistance: Boolean = false,
) {
    val setCount get() = (sets.toIntOrNull() ?: DEFAULT_SETS).coerceIn(1, MAX_SETS)
    val restSeconds get() = parseClock(rest) ?: DEFAULT_REST_SECONDS
    val kilometres get() = parseDecimal(distance)?.let { if (inMeters) it / 1000 else it }

    fun toggle(field: SetField) = when (field) {
        SetField.Reps -> copy(tracksReps = !tracksReps, tracksTime = if (!tracksReps) false else tracksTime)
        SetField.Duration -> copy(tracksTime = !tracksTime, tracksReps = if (!tracksTime) false else tracksReps)
        SetField.Weight -> copy(tracksWeight = !tracksWeight)
        SetField.Distance -> copy(tracksDistance = !tracksDistance)
        SetField.HeartRate -> this
    }

    /** Another kind of exercise brings its own things to keep track of, unless the user chose those already. */
    fun withCategory(next: String): ExerciseDraft {
        val cardio = next == "Cardio"
        val wasDefault = tracksReps == (category != "Cardio") && tracksTime == (category == "Cardio") && tracksDistance == (category == "Cardio")
        val base = copy(category = next, assisted = assisted && next == "Bodyweight")
        if (!wasDefault || cardio == (category == "Cardio")) return base
        return base.copy(tracksReps = !cardio, tracksTime = cardio, tracksWeight = !cardio, tracksDistance = cardio)
    }
}

private data class Targets(val reps: Int?, val weight: Double?, val distance: Double?, val duration: Int?)

private fun ExerciseDraft.targets() = Targets(
    reps = if (tracksReps) reps.toIntOrNull() ?: DEFAULT_REPS else null,
    weight = if (tracksWeight) (parseDecimal(weight) ?: 0.0).let { if (assisted) -abs(it) else abs(it) } else null,
    distance = if (tracksDistance) kilometres else null,
    duration = if (tracksTime) parseClock(duration) else null,
)

private const val EDITED_FIELDS = "reps,weight,distance,duration"

private fun newSet(number: Int, targets: Targets) = SessionSet(
    number, targets.reps, targets.weight, targets.distance, targets.duration, editedFields = EDITED_FIELDS,
)

fun ExerciseDraft.toSets(): List<SessionSet> = targets().let { targets -> List(setCount) { newSet(it + 1, targets) } }

fun ExerciseDraft.toSessionExercise(order: Int) = SessionExercise(
    exerciseName = name.trim(), sortOrder = order, category = normalizeCategory(category), equipment = normalizeEquipment(equipment),
    perSide = if (perSide) 1 else 0, isAssisted = if (assisted) 1 else 0, restTime = restSeconds, sets = toSets(),
)

fun SessionExercise.toDraft(): ExerciseDraft {
    val first = sets.firstOrNull()
    val target = templateExercise
    val cardio = normalizeCategory(category) == "Cardio"
    val empty = sets.isEmpty()
    return ExerciseDraft(
        name = exerciseName,
        category = normalizeCategory(category),
        equipment = normalizeEquipment(equipment).orEmpty(),
        sets = sets.size.takeIf { it > 0 }?.toString() ?: DEFAULT_SETS.toString(),
        reps = (first?.reps ?: target?.defaultReps ?: DEFAULT_REPS).toString(),
        weight = inputText((first?.weight ?: target?.defaultWeight)?.let(::abs)),
        distance = inputText(first?.distance ?: target?.defaultDistance),
        duration = clockInput(first?.duration ?: target?.defaultDuration),
        rest = clockInput(rest),
        perSide = bothSides,
        assisted = assisted,
        tracksReps = if (empty) !cardio else sets.any { (it.reps ?: 0) > 0 },
        tracksTime = if (empty) cardio else sets.any { (it.duration ?: 0) > 0 },
        tracksWeight = empty || sets.any { it.weight != null },
        tracksDistance = if (empty) cardio else sets.any { (it.distance ?: 0.0) > 0 },
    )
}

/**
 * The form shows one value per field, taken from the first set. Only a value that was changed goes to the other sets,
 * and never to a set that is already done.
 */
private fun editedSets(exercise: SessionExercise, draft: ExerciseDraft): List<SessionSet> {
    val wanted = draft.targets()
    val shown = exercise.toDraft().targets()
    fun <N : Number> value(tracked: Boolean, now: N?, want: N?, was: N?, done: Boolean): N? = when {
        !tracked -> null
        !done && abs(want?.toDouble() ?: 0.0) != abs(was?.toDouble() ?: 0.0) -> want
        else -> now ?: want
    }
    return List(draft.setCount) { index ->
        val current = exercise.sets.getOrNull(index)
        val source = current ?: exercise.sets.lastOrNull()
        val done = current?.done == true
        val targets = Targets(
            value(draft.tracksReps, source?.reps, wanted.reps, shown.reps, done),
            value(draft.tracksWeight, source?.weight, wanted.weight, shown.weight, done),
            value(draft.tracksDistance, source?.distance, wanted.distance, shown.distance, done),
            value(draft.tracksTime, source?.duration, wanted.duration, shown.duration, done),
        )
        current?.copy(
            setNumber = index + 1, reps = targets.reps, weight = targets.weight, distance = targets.distance,
            duration = targets.duration, editedFields = EDITED_FIELDS,
        ) ?: newSet(index + 1, targets)
    }
}

fun SessionExercise.withAssist(assisted: Boolean) = copy(
    isAssisted = if (assisted) 1 else 0,
    sets = sets.map { set -> set.copy(weight = set.weight?.let { if (assisted) -abs(it) else abs(it) }) },
)

/** Puts the form over an exercise. With [replace] it becomes another exercise, with sets that still have to be done. */
fun SessionExercise.withDraft(draft: ExerciseDraft, replace: Boolean): SessionExercise {
    val targets = draft.targets()
    return copy(
        exerciseName = draft.name.trim(),
        category = normalizeCategory(draft.category),
        equipment = normalizeEquipment(draft.equipment),
        perSide = if (draft.perSide) 1 else 0,
        restTime = draft.restSeconds,
        sets = if (replace) draft.toSets() else editedSets(this, draft),
        templateExercise = (templateExercise ?: SetTarget()).copy(
            defaultReps = targets.reps, defaultDuration = targets.duration, defaultWeight = targets.weight,
            defaultDistance = targets.distance, defaultRestTime = draft.restSeconds,
            perSide = if (draft.perSide) 1 else 0, isAssisted = if (draft.assisted) 1 else 0,
        ),
    ).withAssist(draft.assisted)
}

fun TemplateExercise.toDraft(id: String): ExerciseDraft {
    val kind = normalizeCategory(category)
    val cardio = kind == "Cardio"
    return ExerciseDraft(
        id = id, name = exerciseName, category = kind, equipment = normalizeEquipment(equipment).orEmpty(),
        sets = defaultSets.toString(), reps = (defaultReps ?: DEFAULT_REPS).toString(),
        weight = inputText(defaultWeight?.let(::abs)), distance = inputText(defaultDistance), duration = clockInput(defaultDuration),
        rest = clockInput(defaultRestTime ?: DEFAULT_REST_SECONDS), rpe = inputText(defaultRpe), heartRate = defaultHeartRate?.toString().orEmpty(),
        perSide = perSide != 0, assisted = isAssisted != 0,
        tracksReps = defaultReps?.let { it > 0 } ?: !cardio,
        tracksTime = (defaultDuration ?: 0) > 0 || cardio,
        tracksWeight = defaultWeight != null || !cardio,
        tracksDistance = (defaultDistance ?: 0.0) > 0 || cardio,
    )
}

fun ExerciseDraft.toTemplateExercise() = TemplateExercise(
    exerciseName = name.trim(), category = normalizeCategory(category), defaultSets = setCount,
    defaultReps = if (tracksReps) reps.toIntOrNull() ?: DEFAULT_REPS else 0,
    defaultWeight = if (tracksWeight) parseDecimal(weight)?.let { if (assisted) -abs(it) else abs(it) } else null,
    defaultDistance = if (tracksDistance) kilometres?.takeIf { it > 0 } else null,
    defaultDuration = if (tracksTime) parseClock(duration)?.takeIf { it > 0 } else null,
    defaultRpe = parseDecimal(rpe), defaultHeartRate = heartRate.toIntOrNull(), defaultRestTime = restSeconds,
    equipment = normalizeEquipment(equipment), perSide = if (perSide) 1 else 0, isAssisted = if (assisted) 1 else 0,
)
