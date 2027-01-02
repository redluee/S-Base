package nl.sbase.workout

import java.time.Duration
import kotlin.Int
import kotlin.String
import kotlin.collections.List
import kotlin.collections.mutableListOf
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import nl.sbase.core.text.t

// What the sets of a workout look like and what happens when one is typed in or ticked off. Ports of
// `session/workout-exercise-card-utils.ts`, `session/set-values.ts` and `session/workout-session-helpers.ts`.

enum class SetField(val id: String) { Weight("weight"), Reps("reps"), Distance("distance"), Duration("duration"), HeartRate("heartRate") }

enum class InputKind { Decimal, Integer, Time }

data class SetColumn(val field: SetField, val label: String, val kind: InputKind, val perSide: Boolean = false)

operator fun SessionSet.get(field: SetField): Double? = when (field) {
    SetField.Weight -> weight
    SetField.Reps -> reps?.toDouble()
    SetField.Distance -> distance
    SetField.Duration -> duration?.toDouble()
    SetField.HeartRate -> heartRate?.toDouble()
}

fun SessionSet.with(field: SetField, value: Double?): SessionSet = when (field) {
    SetField.Weight -> copy(weight = value)
    SetField.Reps -> copy(reps = value?.toInt())
    SetField.Distance -> copy(distance = value)
    SetField.Duration -> copy(duration = value?.toInt())
    SetField.HeartRate -> copy(heartRate = value?.toInt())
}

private val SessionSet.typed get() = editedFields.orEmpty().split(',').filter { it.isNotEmpty() }

private val Int?.some get() = this != null && this > 0
private val Double?.some get() = this != null && this > 0

/** The set is held for a time instead of counted. [previous] are the sets of last time. */
fun SessionExercise.isTimed(previous: List<SessionSet> = emptyList()): Boolean {
    val hasReps = sets.any { it.reps.some }
    val hasTime = sets.any { it.duration.some }
    if (hasReps != hasTime) return hasTime
    val target = templateExercise
    if (target?.defaultReps.some && !target?.defaultDuration.some) return false
    if (target?.defaultDuration.some && !target?.defaultReps.some) return true
    if (trackingKind(category) == Tracking.Cardio) return true
    val first = previous.firstOrNull()
    if (first?.reps.some && !first?.duration.some) return false
    if (first?.duration.some) return true
    return trackingKind(category) == Tracking.Isometric && !hasReps && target?.defaultReps == null
}

/** Ticked off without anything in it. */
fun SessionExercise.isEmptySet(set: SessionSet, previous: List<SessionSet> = emptyList()): Boolean {
    if (!set.done) return false
    if (trackingKind(category) == Tracking.Cardio) return !set.duration.some && !set.distance.some
    return if (isTimed(previous)) !set.duration.some else !set.reps.some && !set.duration.some
}

fun SessionExercise.columns(previous: List<SessionSet> = emptyList()): List<SetColumn> {
    val kind = trackingKind(category)
    val last = if (isTimed(previous)) SetColumn(SetField.Duration, t("Time"), InputKind.Time, bothSides)
    else SetColumn(SetField.Reps, t("Reps"), InputKind.Integer, bothSides)
    if (kind == Tracking.Cardio) return listOf(
        SetColumn(SetField.Distance, t("Distance (km)"), InputKind.Decimal),
        SetColumn(SetField.Duration, t("Time"), InputKind.Time, bothSides),
        SetColumn(SetField.HeartRate, t("Avg HR (bpm)"), InputKind.Integer),
    )
    val showWeight = equipmentList(equipment).any { it != "Bodyweight" } || assisted ||
        sets.any { it.weight != null && (it.weight != 0.0 || kind == Tracking.Resistance) } ||
        previous.any { it.weight != null && it.weight != 0.0 }
    if (!showWeight) return listOf(last)
    val label = when {
        assisted -> t("Assisted (kg)")
        kind == Tracking.Resistance -> "kg"
        kind == Tracking.Bodyweight -> t("Added Weight (kg)")
        else -> t("Added weight (kg)")
    }
    return listOf(SetColumn(SetField.Weight, label, InputKind.Decimal), last)
}

/** What a set aims for: last time, or the template, or what is already in it. */
fun SessionExercise.targetOf(index: Int, previous: List<SessionSet>): SessionSet? {
    val last = previous.getOrNull(index) ?: previous.lastOrNull()
    if (last != null && SetField.entries.any { last[it] != null }) return last.copy(weight = highestCompletedWeight(previous))
    val target = templateExercise ?: return sets.getOrNull(index)
    return SessionSet(
        reps = target.defaultReps, weight = target.defaultWeight, distance = target.defaultDistance,
        duration = target.defaultDuration, rpe = target.defaultRpe, heartRate = target.defaultHeartRate,
    )
}

fun shownValue(column: SetColumn, value: Double?): String = when {
    value == null -> ""
    column.kind == InputKind.Time -> clock(value)
    column.kind == InputKind.Integer -> value.toLong().toString()
    else -> inputText(abs(value))
}

/** The value still is the proposal, so it is shown softer until somebody types or ticks it off. */
fun SessionSet.isProposal(field: SetField, target: Double?): Boolean {
    if (done) return false
    if (editedFields != null) return field.id !in typed
    return this[field] != null && this[field] == target
}

/** A typed value also goes to the later sets that were not touched and had the same value. */
fun applySetValue(sets: List<SessionSet>, index: Int, field: SetField, value: Double?): List<SessionSet> {
    val before = sets.getOrNull(index)?.get(field)
    return sets.mapIndexed { i, set ->
        when {
            i == index -> set.with(field, value).copy(editedFields = (set.typed + field.id).distinct().joinToString(","))
            i < index || set.done || field.id in set.typed -> set
            set[field] == null || set[field] == before -> set.with(field, value).copy(editedFields = set.editedFields.orEmpty())
            else -> set
        }
    }
}

/** Fills what was left open with what the set was aiming for. */
fun SessionExercise.filled(index: Int, previous: List<SessionSet>): SessionSet {
    val set = sets[index]
    val last = previous.getOrNull(index) ?: previous.lastOrNull()
    val target = templateExercise
    val weight = if (previous.isNotEmpty()) highestCompletedWeight(previous) else target?.defaultWeight ?: 0.0
    val reps = last?.reps ?: target?.defaultReps ?: DEFAULT_REPS
    val distance = last?.distance ?: target?.defaultDistance ?: 0.0
    val duration = last?.duration ?: target?.defaultDuration ?: 0
    val tracksWeight = sets.any { it.weight != null }
    val tracksReps = sets.any { it.reps != null }
    val tracksTime = sets.any { it.duration != null }
    return when {
        trackingKind(category) == Tracking.Cardio -> set.copy(
            distance = set.distance ?: distance.takeIf { sets.any { other -> other.distance != null } },
            duration = set.duration ?: duration.takeIf { tracksTime },
            heartRate = set.heartRate ?: last?.heartRate ?: target?.defaultHeartRate,
        )
        isTimed(previous) -> set.copy(
            duration = set.duration ?: duration.takeIf { tracksTime && it > 0 },
            weight = set.weight ?: weight.takeIf { tracksWeight },
        )
        else -> set.copy(
            weight = set.weight ?: weight.takeIf { tracksWeight },
            reps = set.reps ?: reps.takeIf { tracksReps },
            rpe = set.rpe ?: last?.rpe ?: target?.defaultRpe,
        )
    }
}

/** One more like the last one. */
fun nextSet(sets: List<SessionSet>): SessionSet =
    (sets.lastOrNull() ?: SessionSet()).copy(setNumber = sets.size + 1, completed = 0, editedFields = "")

fun List<SessionSet>.numbered() = mapIndexed { index, set -> if (set.setNumber == index + 1) set else set.copy(setNumber = index + 1) }

/** Fresh sets after what was done last time. */
fun setsFromHistory(history: List<SessionSet>): List<SessionSet> = history.filter { it.completed != 0 }
    .map { it.copy(weight = highestCompletedWeight(history), editedFields = "", completed = 0) }.numbered()

/** The set that still has to be done after the one that was just finished. */
fun SessionExercise.nextOpenSet(after: Int): SessionSet? = sets.drop(after + 1).firstOrNull { !it.done }

/** The set that the rest belongs to after set [removed] is gone, or null when there is nothing left to rest for. */
fun restSetAfterRemoval(rest: Int, removed: Int, remaining: Int): Int? {
    if (removed == rest) return null
    val next = if (removed < rest) rest - 1 else rest
    return next.takeIf { it < remaining - 1 }
}

/** The last time in short, for example "3 × 10 · 60 kg". */
fun describeSets(sets: List<SessionSet>): String? {
    if (sets.isEmpty()) return null
    val reps = sets.mapNotNull { it.reps }.filter { it > 0 }.maxOrNull()
    val time = sets.mapNotNull { it.duration }.filter { it > 0 }.maxOrNull()
    val distance = sets.mapNotNull { it.distance }.filter { it > 0 }.maxOrNull()
    val weight = sets.mapNotNull { it.weight }.filter { it != 0.0 }.maxOrNull()
    return listOfNotNull(
        (reps?.toString() ?: time?.let { clock(it) })?.let { "${sets.size} × $it" },
        distance?.let { "${number(it)} km" },
        weight?.let { "${number(abs(it))} kg" },
    ).joinToString(" · ").ifEmpty { null }
}

/** Kind, material and help of an exercise, in words. */
fun exerciseTags(category: String?, equipment: String?, assisted: Boolean, perSide: Boolean = false): List<String> = buildList {
    add(t(normalizeCategory(category)))
    addAll(equipmentList(equipment).map { t(it) })
    if (assisted) add(t("Assisted"))
    if (perSide) add(t("Per side"))
}.distinct()

/** The tags in one short label: the material, and how many there are more. From `workout-exercise-card-utils.ts`. */
fun compactTag(tags: List<String>): String = when {
    tags.size <= 1 -> tags.firstOrNull().orEmpty()
    tags.size > 2 -> "${tags[1]} +${tags.size - 2}"
    else -> tags[1]
}

/** One finished or planned set as a figure, with the rest as details. From `history/set-display.ts`. */
fun SessionExercise.describe(set: SessionSet): Pair<String, List<String>> {
    val kind = trackingKind(category)
    val weight = set.weight?.takeIf { it != 0.0 }?.let {
        val plus = if ((kind == Tracking.Bodyweight || kind == Tracking.Isometric) && !assisted && it > 0) "+" else ""
        "$plus${number(abs(it))} kg"
    }
    val time = set.duration?.takeIf { it > 0 }?.let { clock(it) }
    val details = mutableListOf<String>()
    val main = when {
        set.distance.some -> "${number(set.distance!!)} km".also { details += listOfNotNull(time, weight) }
        set.reps.some -> (if (weight != null) "$weight × ${set.reps}" else "${set.reps} ${t("reps")}").also { details += listOfNotNull(time) }
        time != null -> time.also { details += listOfNotNull(weight) }
        else -> weight ?: "—"
    }
    if (set.heartRate.some) details += "${set.heartRate} bpm"
    if (set.rpe.some) details += "RPE ${number(set.rpe!!)}"
    return main to details
}

internal fun positive(value: Double?) = value?.let { max(0.0, it) }
