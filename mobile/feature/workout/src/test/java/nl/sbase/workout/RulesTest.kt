package nl.sbase.workout

import androidx.compose.ui.geometry.Offset
import nl.sbase.workout.ui.bend
import nl.sbase.workout.ui.bodyRange
import nl.sbase.workout.ui.confettiCount
import nl.sbase.workout.ui.durationWith
import nl.sbase.workout.ui.popAt
import nl.sbase.workout.ui.scaleInAt
import nl.sbase.workout.ui.templateMeta
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import nl.sbase.core.text.Lang
import androidx.test.core.app.ApplicationProvider

/** The same expectations as the tests of the web app. */
@RunWith(RobolectricTestRunner::class)
class RulesTest {
    @Before fun words() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun sets(vararg weights: Double?) = weights.mapIndexed { index, weight -> SessionSet(index + 1, weight = weight) }
    private fun List<SessionSet>.weights() = map { it.weight }
    private val squat = SessionExercise(
        "Squat", 0, "Free Weights", "Barbell", restTime = 90,
        sets = listOf(SessionSet(1, 10, 60.0, completed = 1), SessionSet(2, 8, 70.0), SessionSet(3, 6, 80.0)),
    )

    @Test fun aTypedValueGoesToTheSetsThatFollowIt() {
        assertEquals(listOf(60.0, 60.0, 60.0), applySetValue(sets(50.0, 50.0, 50.0), 0, SetField.Weight, 60.0).weights())
        assertEquals(listOf(60.0, 55.0, 60.0), applySetValue(sets(50.0, 55.0, 50.0), 0, SetField.Weight, 60.0).weights())
        assertEquals(listOf(12.5, 12.5), applySetValue(sets(null, null), 0, SetField.Weight, 12.5).weights())
        val done = sets(50.0, 50.0, 50.0).mapIndexed { i, set -> if (i == 1) set.copy(completed = 1) else set }
        assertEquals(listOf(70.0, 50.0, 70.0), applySetValue(done, 0, SetField.Weight, 70.0).weights())
        val typed = applySetValue(sets(50.0, 50.0), 1, SetField.Weight, 50.0)
        assertFalse(typed[1].isProposal(SetField.Weight, 50.0))
        assertEquals(50.0, applySetValue(typed, 0, SetField.Weight, 60.0)[1].weight)
    }

    @Test fun proposals() {
        assertTrue(SessionSet(weight = 50.0).isProposal(SetField.Weight, 50.0))
        assertFalse(SessionSet(weight = 55.0).isProposal(SetField.Weight, 50.0))
        assertFalse(SessionSet(weight = 50.0, completed = 1).isProposal(SetField.Weight, 50.0))
        assertFalse(SessionSet().isProposal(SetField.Weight, 50.0))
    }

    @Test fun whatIsNotTrackedStaysEmptyAfterTicking() {
        for (category in EXERCISE_CATEGORIES) for (field in listOf(SetField.Reps, SetField.Weight, SetField.Distance)) {
            val full = SessionSet(reps = 10, weight = 15.0, distance = 1.0, duration = if (field == SetField.Reps) 30 else null)
            val exercise = SessionExercise(
                "X", category = category, sets = List(2) { full.with(field, null).copy(setNumber = it + 1) },
                templateExercise = SetTarget(12, 20.0, 2.0, 60),
            )
            val last = listOf(SessionSet(1, 12, 20.0, 2.0, 60, completed = 1))
            assertNull("$category $field", exercise.filled(0, last)[field])
        }
        val open = SessionExercise("X", category = "Bodyweight", sets = listOf(SessionSet(1, 10, 0.0), SessionSet(2, 10)))
        assertEquals(20.0, open.filled(1, listOf(SessionSet(1, weight = 20.0, completed = 1))).weight)
        assertEquals(SessionSet(2, 0, 0.0, 0.0, 30, 7.0, 120, 0, ""), nextSet(listOf(SessionSet(1, 0, 0.0, 0.0, 30, 7.0, 120, 1))))
    }

    @Test fun theRestMovesWithItsSet() {
        assertEquals(1, restSetAfterRemoval(2, 0, 4))
        assertEquals(1, restSetAfterRemoval(1, 3, 4))
        assertNull(restSetAfterRemoval(1, 1, 3))
        assertNull(restSetAfterRemoval(1, 2, 2))
        assertNull(restSetAfterRemoval(2, 0, 2))
    }

    @Test fun editingAnExerciseKeepsWhatWasDone() {
        fun edit(block: (ExerciseDraft) -> ExerciseDraft) = squat.withDraft(block(squat.toDraft()), replace = false)
        val rest = edit { it.copy(rest = "02:00") }
        assertEquals(120, rest.restTime)
        assertEquals(squat.sets.map { it.weight to it.reps }, rest.sets.map { it.weight to it.reps })
        assertEquals(listOf(60.0, 75.0, 75.0), edit { it.copy(weight = "75", reps = "5") }.sets.weights())
        val longer = edit { it.copy(name = "Back squat", sets = "4") }
        assertEquals(listOf(60.0, 70.0, 80.0, 80.0), longer.sets.weights())
        assertEquals(listOf(1, 0, 0, 0), longer.sets.map { it.completed })
        assertEquals(listOf<Double?>(null, null, null), edit { it.toggle(SetField.Weight) }.sets.weights())
        val other = squat.withDraft(squat.toDraft().copy(name = "Lunge", sets = "2", weight = "20"), replace = true)
        assertEquals(listOf(20.0, 20.0), other.sets.weights())
        assertEquals(listOf(0, 0), other.sets.map { it.completed })
        assertEquals(listOf(-60.0, -70.0, -80.0), squat.withAssist(true).sets.weights())
    }

    @Test fun trackingFields() {
        val none = ExerciseDraft(tracksReps = false, tracksWeight = false)
        val timed = none.toggle(SetField.Duration).toggle(SetField.Distance).toggle(SetField.Weight)
        assertTrue(timed.tracksTime && timed.tracksDistance && timed.tracksWeight && !timed.tracksReps)
        assertTrue(none.toggle(SetField.Reps).toggle(SetField.Duration).let { it.tracksTime && !it.tracksReps })
    }

    @Test fun clocks() {
        for (seconds in listOf(0, 59, 90, 3599, 3600, 3725, 36610)) assertEquals(seconds, parseClock(clockInput(seconds)))
        assertEquals(45, parseClock("45"))
        assertNull(parseClock(" "))
        assertEquals("1:05", clock(65))
        assertEquals("1:02:05", clock(3725))
        assertEquals("-0:30", clock(-30))
        assertEquals("2m 5s", minutesSeconds(125))
        assertEquals("01:30", shiftClockDigits("00:130"))
        assertEquals("1:02:00", shiftClockDigits("10:200"))
        assertEquals("00:13", shiftClockDigits("01:3"))
        assertEquals("00:00", shiftClockDigits(""))
    }

    @Test fun pausesDoNotCount() {
        val start = Instant.parse("2026-01-01T10:00:00Z")
        val session = Session(1, startedAt = start.toString())
        fun at(seconds: Long) = start.plusSeconds(seconds)
        val paused = session.paused(at(100))
        assertEquals(100, paused.activeSeconds(at(500)))
        assertSame(paused, paused.paused(at(120)))
        val resumed = paused.resumed(at(160))
        assertEquals(60, resumed.pausedSeconds)
        assertEquals(140, resumed.activeSeconds(at(200)))
        assertEquals(1800, resumed.copy(completedAt = resumed.endAfter(1800)).activeSeconds(at(99_999)))
    }

    @Test fun activity() {
        val days = ActivityHistory(
            sportDays = listOf(SportDay("2026-03-02", 7), SportDay("2026-03-10", 8), SportDay("2025-11-04", 7)),
            workouts = listOf(WorkoutDay(1, null, "2026-03-02")),
        ).byDay()
        fun day(text: String) = LocalDate.parse(text)
        assertEquals(DayKind.Both, kindOf(days[day("2026-03-02")]))
        assertEquals(DayKind.Workout, kindOf(days[day("2026-03-02")], ActivityFilter.Workouts))
        assertEquals(DayKind.Rest, kindOf(days[day("2026-03-02")], ActivityFilter.One(8)))
        val columns = weekColumns(null, day("2026-03-11"))
        assertEquals(53, columns.size)
        assertEquals(listOf(day("2026-03-09"), day("2026-03-10"), day("2026-03-11"), null, null, null, null), columns.last())
        assertEquals(365, weekColumns(2025, day("2026-03-11")).flatten().filterNotNull().size)
        assertEquals(2 to 2, weekStreaks(days, ActivityFilter.All, day("2026-03-17")))
        assertEquals(0 to 2, weekStreaks(days, ActivityFilter.All, day("2026-03-24")))
        assertEquals(1 to 1, weekStreaks(days, ActivityFilter.One(7), day("2026-03-11")))
        assertEquals(listOf(1, 1), weeklyCounts(columns, days, ActivityFilter.All).takeLast(2))
        assertEquals(listOf(2026, 2025), yearsWith(days, day("2026-03-11")))
    }

    @Test fun bodyFigures() {
        assertEquals(24.7, bmi(80.0, 180.0)!!, 0.0)
        assertNull(bmi(null, 180.0))
        assertEquals(12.0, fatMass(80.0, 15.0)!!, 0.0)
        val all = listOf(Measurement(1, "2026-01-01", height = 180.0), Measurement(2, "2026-02-01", height = 181.0), Measurement(3, "2026-02-10"))
        assertEquals(180.0, knownHeight(LocalDate.parse("2026-01-15"), all))
        assertEquals(181.0, knownHeight(LocalDate.parse("2026-03-15"), all))
    }

    @Test fun startingWhileAnotherRuns() {
        val now = Instant.parse("2026-01-01T12:00:00Z")
        fun running(hours: Long, done: Int) = SessionItem(1, startedAt = now.minusSeconds(hours * 3600).toString(), completedSetsCount = done)
        assertEquals(ConflictResolution.Delete, conflictResolution(running(9, 0), now))
        assertEquals(ConflictResolution.Review, conflictResolution(running(9, 2), now))
        assertEquals(ConflictResolution.Complete, conflictResolution(running(1, 2), now))
    }

    @Test fun orderAndNextSet() {
        val session = Session(1, startedAt = "2026-01-01T10:00:00Z", exercises = listOf(squat, SessionExercise("Row", 1, sets = sets(20.0)), squat.copy(sortOrder = 2)))
        assertEquals(listOf("squat", "row", "squat#1"), session.keys)
        assertEquals(listOf("Row", "Squat", "Squat"), session.inOrder(listOf("row", "squat", "squat#1")).exercises.map { it.exerciseName })
        assertEquals(2 to 1, session.nextSet())
        assertEquals(0 to 1, session.copy(exercises = session.exercises.take(2)).nextSet())
    }

    @Test fun historyDates() {
        val today = LocalDate.of(2026, 8, 20)
        assertEquals("Vandaag", historyDate("2026-08-20T10:00:00Z", today))
        assertEquals("Gisteren", historyDate("2026-08-19T10:00:00Z", today))
        assertEquals("zo 9 aug", historyDate("2026-08-09T10:00:00Z", today))
        assertEquals("za 9 aug 2025", historyDate("2025-08-09T10:00:00Z", today))
    }

    @Test fun templateLines() {
        assertEquals("60 min • Borst & Triceps", templateMeta(TemplateItem(1, "Push", null, "Borst, Triceps", 60, null, 5)))
        assertEquals("5 oefeningen", templateMeta(TemplateItem(1, "Push", null, null, null, null, 5)))
    }

    @Test fun shortTags() {
        assertEquals("", compactTag(emptyList()))
        assertEquals("Cardio", compactTag(listOf("Cardio")))
        assertEquals("Barbell", compactTag(listOf("Vrije gewichten", "Barbell")))
        assertEquals("Barbell +1", compactTag(listOf("Vrije gewichten", "Barbell", "Kabel")))
    }

    @Test fun figuresInMotion() {
        assertEquals(0f, scaleInAt(0f), 0.001f)
        assertEquals(1.1f, scaleInAt(0.7f), 0.001f)
        assertEquals(1f, scaleInAt(1f), 0.001f)
        assertEquals(0.82f, popAt(0f), 0.001f)
        assertEquals(1.08f, popAt(0.6f), 0.001f)
        assertEquals(1f, popAt(1f), 0.001f)
        assertEquals(100f, countUp(100f, 200f, 0f), 0.001f)
        assertEquals(200f, countUp(100f, 200f, 1f), 0.001f)
        assertTrue(countUp(100f, 200f, 0.5f) > 150f)
        assertEquals(45, confettiCount(1))
        assertEquals(0, confettiCount(10))
    }

    @Test fun durationsTypedOver() {
        assertEquals(2 * 3600 + 5 * 60 + 9, durationWith(3600 + 5 * 60 + 9, 0, "2"))
        assertEquals(3600 + 59 * 60 + 9, durationWith(3600 + 5 * 60 + 9, 1, "75"))
        assertEquals(3600 + 5 * 60, durationWith(3600 + 5 * 60 + 9, 2, ""))
    }

    @Test fun chartCorners() {
        val (before, after) = bend(Offset(0f, 0f), Offset(10f, 0f), Offset(10f, 4f), 4f)
        assertEquals(Offset(6f, 0f), before)
        assertEquals(Offset(10f, 2f), after)
        assertEquals(76.0, bodyRange(listOf(80.0, 90.0)).start, 0.001)
        assertEquals(94.5, bodyRange(listOf(80.0, 90.0)).endInclusive, 0.001)
    }

    @Test fun anotherKindOfExercise() {
        val session = Session(1, startedAt = "2026-08-09T10:00:00Z", exercises = listOf(SessionExercise(exerciseName = "Dips", category = "Bodyweight", sets = sets(10.0))))
        val helped = session.withKind(0, "Bodyweight", "Dip Bar", true).exercises[0]
        assertEquals("Dip Bar", helped.equipment)
        assertTrue(helped.assisted)
        assertEquals(listOf(-10.0), helped.sets.weights())
        assertEquals(0, session.activeExercise())
        assertNull(session.withDone(0, 0, true, emptyList()).activeExercise())
    }
}
