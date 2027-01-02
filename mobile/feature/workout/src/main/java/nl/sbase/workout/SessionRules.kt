package nl.sbase.workout

import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.collections.List
import kotlin.math.max
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import nl.sbase.core.ui.Dates

// Everything that can happen to the exercises of a workout, as plain functions.

/** Names an exercise within a workout, also when the same one is in it twice. Stays the same when the order changes. */
fun Session.keyOf(index: Int): String {
    val key = exerciseKey(exercises[index].exerciseName)
    val before = exercises.take(index).count { exerciseKey(it.exerciseName) == key }
    return if (before == 0) key else "$key#$before"
}

val Session.keys: List<String> get() = exercises.indices.map(::keyOf)

fun Session.change(index: Int, block: (SessionExercise) -> SessionExercise): Session =
    if (index !in exercises.indices) this else copy(exercises = exercises.mapIndexed { i, exercise -> if (i == index) block(exercise) else exercise })

private fun Session.ordered(list: List<SessionExercise>) = copy(exercises = list.mapIndexed { index, exercise -> exercise.copy(sortOrder = index) })

fun Session.addExercise(exercise: SessionExercise) = ordered(exercises + exercise)
fun Session.insertExercise(index: Int, exercise: SessionExercise) =
    ordered(exercises.toMutableList().apply { add(index.coerceIn(0, size), exercise) })
fun Session.removeExercise(index: Int) = ordered(exercises.filterIndexed { i, _ -> i != index })

/** Puts the exercises in the order of [keys]. An exercise that is not in there stays behind them. */
fun Session.inOrder(keys: List<String>): Session {
    val own = this.keys
    return ordered(own.indices.sortedBy { index -> keys.indexOf(own[index]).let { if (it < 0) Int.MAX_VALUE else it } }.map { exercises[it] })
}

fun Session.withValue(exercise: Int, set: Int, field: SetField, value: Double?) =
    change(exercise) { it.copy(sets = applySetValue(it.sets, set, field, value)) }

fun Session.withDone(exercise: Int, set: Int, done: Boolean, previous: List<SessionSet>) = change(exercise) { item ->
    if (set !in item.sets.indices) item
    else {
        val next = if (done) item.filled(set, previous).copy(completed = 1) else item.sets[set].copy(completed = 0)
        item.copy(sets = item.sets.mapIndexed { i, old -> if (i == set) next else old })
    }
}

fun Session.withTimedSet(exercise: Int, set: Int, seconds: Int) = change(exercise) { item ->
    val sets = applySetValue(item.sets, set, SetField.Duration, seconds.toDouble())
    item.copy(sets = sets.mapIndexed { i, old -> if (i == set) old.copy(completed = 1) else old })
}

fun Session.withSetAdded(exercise: Int) = change(exercise) { if (it.sets.size >= MAX_SETS) it else it.copy(sets = it.sets + nextSet(it.sets)) }

fun Session.withSetRemoved(exercise: Int, set: Int) =
    change(exercise) { it.copy(sets = it.sets.filterIndexed { i, _ -> i != set }.numbered()) }

fun Session.withSetRestored(exercise: Int, set: Int, value: SessionSet) =
    change(exercise) { it.copy(sets = it.sets.toMutableList().apply { add(set.coerceIn(0, size), value) }.numbered()) }

fun Session.paused(now: Instant = Instant.now()) = if (pausedAt != null) this else copy(pausedAt = now.truncatedTo(ChronoUnit.MILLIS).toString())

fun Session.resumed(now: Instant = Instant.now()): Session {
    val since = Dates.moment(pausedAt) ?: return copy(pausedAt = null)
    return copy(pausedAt = null, pausedSeconds = pausedSeconds + (max(0, now.toEpochMilli() - since.toEpochMilli()) / 1000).toInt())
}

/** The end that gives a finished workout this length. Pauses are not in the length, so the end is not the clock time. */
fun Session.endAfter(seconds: Long): String = (Dates.moment(startedAt) ?: Instant.now()).plusSeconds(max(0, seconds)).truncatedTo(ChronoUnit.MILLIS).toString()

/** The first set that still has to be done, from the exercise that the user is working on. */
fun Session.nextSet(): Pair<Int, Int>? {
    val last = exercises.indexOfLast { exercise -> exercise.sets.any { it.done } }.coerceAtLeast(0)
    val order = exercises.indices.drop(last) + exercises.indices.take(last)
    val exercise = order.firstOrNull { index -> exercises[index].sets.any { !it.done } } ?: return null
    return exercise to exercises[exercise].sets.indexOfFirst { !it.done }
}

/** The exercise that stands open: the first with something left to do. */
fun Session.activeExercise(): Int? = exercises.indexOfFirst { !it.finished }.takeIf { it >= 0 }

fun Session.withKind(index: Int, category: String, equipment: String, assisted: Boolean) = change(index) { exercise ->
    val next = exercise.copy(category = category, equipment = equipment)
    if (assisted == exercise.assisted) next else next.withAssist(assisted)
}

/** A new workout out of a template, with the weights of last time, just as the server makes it. */
fun Template.toSession(id: Long, startedAt: String, history: (String) -> ExerciseProgress?) = Session(
    sessionId = id, templateId = templateId, name = name, startedAt = startedAt, templateIcon = icon,
    exercises = exercises.mapIndexed { index, exercise ->
        val last = if (exercise.defaultWeight != null) history(exerciseKey(exercise.exerciseName))?.lastSets()?.let(::highestCompletedWeight) else null
        SessionExercise(
            exerciseName = exercise.exerciseName, sortOrder = index, category = exercise.category, equipment = exercise.equipment,
            perSide = exercise.perSide, isAssisted = exercise.isAssisted, restTime = exercise.defaultRestTime,
            sets = List(exercise.defaultSets.coerceIn(1, MAX_SETS)) {
                SessionSet(
                    it + 1, exercise.defaultReps, last ?: exercise.defaultWeight, exercise.defaultDistance, exercise.defaultDuration,
                    exercise.defaultRpe, exercise.defaultHeartRate,
                )
            },
            templateExercise = SetTarget(
                exercise.defaultReps, exercise.defaultWeight, exercise.defaultDistance, exercise.defaultDuration, exercise.defaultRpe,
                exercise.defaultHeartRate, exercise.defaultRestTime, exercise.perSide, exercise.isAssisted,
            ),
        )
    },
)
