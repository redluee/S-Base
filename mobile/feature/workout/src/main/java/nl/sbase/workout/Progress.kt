package nl.sbase.workout

import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

// Port of `(main)/exercises/progress-stats.ts`.

enum class ProgressRange(val label: String, val days: Long?) { Month("range.1M", 31), Year("range.1Y", 366), All("All time", null) }

enum class Metric(val tab: String, val headline: String) {
    Volume("Volume", "Total volume"), Weight("Weight", "Top set"), Reps("Reps", "Total reps"), Time("Duration", "Max duration"),
}

fun List<ProgressSession>.inRange(range: ProgressRange, now: Instant = Instant.now()): List<ProgressSession> {
    val from = now.minus(range.days ?: return this, ChronoUnit.DAYS)
    return filter { session -> Dates.moment(session.startedAt)?.let { it >= from } == true }
}

/** What counts for this exercise: weight, else repetitions, else time. */
fun mainMetric(sets: List<SessionSet>): Metric = when {
    sets.any { it.weight != null && it.weight != 0.0 } -> Metric.Weight
    sets.any { (it.reps ?: 0) > 0 } -> Metric.Reps
    else -> Metric.Time
}

/** The sets that were done; old workouts without ticks count in full. */
val ProgressSession.doneSets get() = sets.filter { it.done }.ifEmpty { sets }

val ProgressSession.volume get() = doneSets.sumOf { effectiveVolume(it.weight, it.reps) }

fun ProgressSession.top(metric: Metric): Double = when (metric) {
    Metric.Volume -> volume
    Metric.Weight -> doneSets.maxOfOrNull { max(0.0, it.weight ?: 0.0) } ?: 0.0
    Metric.Reps -> doneSets.maxOfOrNull { it.reps ?: 0 }?.toDouble() ?: 0.0
    Metric.Time -> doneSets.maxOfOrNull { it.duration ?: 0 }?.toDouble() ?: 0.0
}

fun ProgressSession.value(metric: Metric): Double =
    if (metric == Metric.Reps) doneSets.sumOf { it.reps ?: 0 }.toDouble() else top(metric)

fun availableMetrics(sessions: List<ProgressSession>): List<Metric> =
    listOf(Metric.Volume, Metric.Weight, Metric.Reps).filter { metric -> sessions.any { it.value(metric) > 0 } }.ifEmpty { listOf(Metric.Time) }

data class Peak(val value: Double, val startedAt: String)

data class ProgressSummary(
    val values: List<Double>,
    val latest: Double,
    val delta: Double,
    val peak: Peak?,
    val reps: Int,
    val duration: Int,
    val workingWeight: Double?,
    val averageReps: Double?,
)

fun progressSummary(sessions: List<ProgressSession>, metric: Metric): ProgressSummary {
    val values = sessions.map { it.value(metric) }
    val completed = sessions.flatMap { session -> session.sets.filter { it.done } }
    val weighted = completed.filter { it.weight != null && it.weight != 0.0 }
    val best = sessions.filter { it.volume > 0 }.maxByOrNull { it.volume }
    return ProgressSummary(
        values, values.lastOrNull() ?: 0.0, if (values.size > 1) values.last() - values.first() else 0.0,
        best?.let { Peak(it.volume, it.startedAt) },
        completed.sumOf { it.reps ?: 0 }, completed.sumOf { it.duration ?: 0 },
        weighted.takeIf { it.isNotEmpty() }?.map { it.weight!! }?.average(),
        weighted.takeIf { it.isNotEmpty() }?.map { it.reps ?: 0 }?.average(),
    )
}

data class BestSet(val set: SessionSet, val startedAt: String)

fun bestSet(sessions: List<ProgressSession>, metric: Metric): BestSet? {
    fun score(set: SessionSet): Pair<Double, Int> = when (metric) {
        Metric.Weight -> (set.weight ?: 0.0) to (set.reps ?: 0)
        Metric.Reps -> (set.reps ?: 0).toDouble() to 0
        else -> (set.duration ?: 0).toDouble() to 0
    }
    return sessions.flatMap { session -> session.doneSets.map { BestSet(it, session.startedAt) } }
        .filter { score(it.set).first > 0 }
        .maxWithOrNull(compareBy({ score(it.set).first }, { score(it.set).second }))
}

fun formatMetric(value: Double, metric: Metric): Pair<String, String> = when (metric) {
    Metric.Volume -> volume(value) to "kg"
    Metric.Weight -> number(value) to "kg"
    Metric.Reps -> value.roundToInt().toString() to t("reps")
    Metric.Time -> minutesSeconds(value) to ""
}

fun Pair<String, String>.joined() = if (second.isEmpty()) first else "$first $second"

fun formatSet(set: SessionSet): String {
    val weight = set.weight?.takeIf { it != 0.0 }?.let { "${number(it)} kg" }
    val time = set.duration?.takeIf { it > 0 }?.let(::minutesSeconds)
    return when {
        (set.distance ?: 0.0) > 0 -> "${number(set.distance!!)} km" + if (time != null) " in $time" else ""
        (set.reps ?: 0) > 0 -> if (weight != null) "$weight × ${set.reps}" else "${set.reps} ${t("reps")}"
        time != null -> if (weight != null) "$time + $weight" else time
        else -> weight ?: "—"
    }
}

/** Places between 0 and 1 on a time axis. */
fun timePositions(moments: List<String>): List<Float> {
    val times = moments.map { Dates.moment(it)?.toEpochMilli() ?: 0 }
    if (times.size == 1) return listOf(0.5f)
    val first = times.firstOrNull() ?: return emptyList()
    val span = times.last() - first
    return times.mapIndexed { index, time -> if (span > 0) (time - first).toFloat() / span else index / (times.size - 1f) }
}

/** The sets of the last time this exercise was finished, before [before]. */
fun ExerciseProgress.lastSets(before: Session? = null): List<SessionSet> = sessions
    .lastOrNull { session ->
        session.sessionId != before?.sessionId && session.sets.any { it.done } &&
            (before?.completedAt == null || session.startedAt < before.startedAt)
    }?.sets?.filter { it.done }.orEmpty()

// Personal records, a port of `sessionPRs` in `backend/src/modules/workout/workout-stats.ts` on what is on the phone.

/**
 * What [session] did better than every earlier workout. [history] gives the progress of an exercise by its key,
 * [others] are the finished workouts.
 */
fun personalRecords(
    session: Session,
    history: (String) -> ExerciseProgress?,
    others: List<SessionItem>,
    durationSeconds: Long = session.activeSeconds(),
): List<PersonalRecord> {
    val finishedAt = Dates.moment(session.completedAt)
    val earlier = others.filter { other ->
        val at = Dates.moment(other.completedAt)
        other.sessionId != session.sessionId && at != null && (finishedAt == null || at < finishedAt)
    }
    val earlierIds = earlier.map { it.sessionId }.toSet()
    val current = session.exercises.groupBy { exerciseKey(it.exerciseName) }
        .mapValues { (_, same) -> same.flatMap { exercise -> exercise.sets.filter { it.done }.map { it to exercise.assisted } } }
        .filterValues { it.isNotEmpty() }
    val records = mutableListOf<PersonalRecord>()
    for ((key, sets) in current) {
        val name = session.exercises.first { exerciseKey(it.exerciseName) == key }.exerciseName.trim()
        val before = history(key)?.sessions.orEmpty().filter { it.sessionId in earlierIds }.map { past -> past.sets.filter { it.done } }.filter { it.isNotEmpty() }
        if (before.isNotEmpty()) records += exerciseRecords(name, sets, before)
    }
    if (earlier.isEmpty()) return records

    fun better(type: String, now: Double, then: Double, unit: String) {
        if (then > 0 && now > then) records += PersonalRecord(type, null, then, now, unit)
    }
    better("session_volume", session.volume, earlier.maxOf { it.volume }, "kg")
    better("session_duration", durationSeconds.toDouble(), earlier.maxOf { it.activeSeconds() }.toDouble(), "sec")
    better("session_exercises", current.size.toDouble(), earlier.maxOf { it.exerciseCount }.toDouble(), "exercises")
    return records
}

private fun exerciseRecords(name: String, sets: List<Pair<SessionSet, Boolean>>, before: List<List<SessionSet>>) = buildList {
    val past = before.flatten()
    val now = sets.map { it.first }
    fun better(type: String, unit: String, value: Double, old: Double, always: Boolean = false) {
        if ((always || old > 0) && value > old) add(PersonalRecord(type, name, old, value, unit))
    }
    val weights = sets.mapNotNull { (set, assisted) -> signedWeight(set.weight, assisted) }
    val pastWeights = past.mapNotNull { it.weight }
    if (weights.isNotEmpty() && pastWeights.isNotEmpty()) {
        val value = weights.max()
        val old = pastWeights.max()
        val helped = sets.filter { it.first.weight != null }.all { it.second } && pastWeights.all { it <= 0 }
        if (value > old && helped) add(PersonalRecord("weight", name, abs(old), abs(value), "kg", assisted = true))
        else if (value > old && value != 0.0) add(PersonalRecord("weight", name, old, value, "kg"))
    }
    better("reps", "reps", now.maxOf { it.reps ?: 0 }.toDouble(), past.maxOf { it.reps ?: 0 }.toDouble())
    better("sets", "sets", now.size.toDouble(), before.maxOf { it.size }.toDouble(), always = true)
    better("volume", "kg", now.sumOf { effectiveVolume(it.weight, it.reps) }, before.maxOf { one -> one.sumOf { effectiveVolume(it.weight, it.reps) } })
    better("distance", "km", now.maxOf { it.distance ?: 0.0 }, past.maxOf { it.distance ?: 0.0 })
    better("duration", "sec", now.maxOf { it.duration ?: 0 }.toDouble(), past.maxOf { it.duration ?: 0 }.toDouble())
}

private val RECORD_LABELS = mapOf(
    "weight" to "Max weight", "reps" to "Max reps", "sets" to "Max sets", "volume" to "Max volume", "distance" to "Max distance",
    "duration" to "Max duration", "session_volume" to "Total workout volume", "session_duration" to "Workout duration",
    "session_exercises" to "Exercises completed",
)

val PersonalRecord.ofSession get() = type.startsWith("session_")
val PersonalRecord.label get() = if (assisted) t("Less assistance") else t(RECORD_LABELS[type] ?: "Record")

val PersonalRecord.shown: String
    get() {
        fun text(value: Double) = when {
            type.endsWith("volume") -> "${volume(value)} $unit"
            unit == "sec" -> clock(value)
            unit == "kg" || unit == "km" -> "${number(abs(value))} $unit"
            else -> number(value)
        }
        return text(newValue) + if (abs(prevValue) > 0) " (${t("was")} ${text(prevValue)})" else ""
    }

/** The value, unit and detail of a record on the start page of the module. From `record-display.ts`. */
fun ExerciseRecord.parts(): Triple<String, String?, String?> = when (type) {
    "weight" -> Triple(number(value), "kg", reps?.let { "× $it" })
    "assistance" -> Triple(number(value), "kg", t("workout.recordAssistance"))
    "distance" -> Triple(number(value), "km", null)
    "duration" -> Triple(clock(value), null, null)
    else -> Triple(number(value), t("reps"), null)
}
