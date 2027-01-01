package nl.sbase.workout

import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import nl.sbase.core.text.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The figures and texts that the web app shows, with the same expectations. */
@RunWith(RobolectricTestRunner::class)
class StatsTest {
    @Before fun texts() = Lang.load(ApplicationProvider.getApplicationContext())

    private fun past(id: Long, at: String, vararg sets: Triple<Int?, Double?, Int>) =
        ProgressSession(id, at, sets = sets.mapIndexed { i, (reps, weight, done) -> SessionSet(i + 1, reps, weight, completed = done) })

    private val a = past(1, "2026-01-01T10:00:00Z", Triple(8, 100.0, 1), Triple(6, 110.0, 1))
    private val b = past(2, "2026-11-10T10:00:00Z", Triple(5, 120.0, 1), Triple(5, 140.0, 0))

    @Test fun progress() {
        val now = Instant.parse("2026-11-20T00:00:00Z")
        assertEquals(listOf(b), listOf(a, b).inRange(ProgressRange.Month, now))
        assertEquals(listOf(a, b), listOf(a, b).inRange(ProgressRange.Year, now))
        val summary = progressSummary(listOf(a, b), Metric.Weight)
        assertEquals(listOf(110.0, 120.0), summary.values)
        assertEquals(10.0, summary.delta, 0.0)
        assertEquals(Peak(1460.0, a.startedAt), summary.peak)
        assertEquals(19, summary.reps)
        assertEquals(110.0, summary.workingWeight!!, 0.0)
        assertEquals(listOf(1460.0, 600.0), progressSummary(listOf(a, b), Metric.Volume).values)
        assertEquals(listOf(14.0, 5.0), progressSummary(listOf(a, b), Metric.Reps).values)
        assertEquals(listOf(Metric.Volume, Metric.Weight, Metric.Reps), availableMetrics(listOf(a, b)))
        assertEquals(listOf(Metric.Time), availableMetrics(listOf(past(4, a.startedAt, Triple(null, null, 1)))))
        assertEquals(listOf(0f, 0.1f, 1f), timePositions(listOf("2026-01-01T10:00:00Z", "2026-01-02T10:00:00Z", "2026-01-11T10:00:00Z")))
        assertEquals(listOf(0f, 1f), timePositions(listOf(a.startedAt, a.startedAt)))
        val best = bestSet(listOf(past(1, "2026-01-01", Triple(5, 80.0, 1)), past(2, "2026-02-01", Triple(8, 80.0, 1), Triple(10, 70.0, 1))), Metric.Weight)
        assertEquals(8 to "2026-02-01", best?.set?.reps to best?.startedAt)
    }

    @Test fun setsInWords() {
        fun show(set: SessionSet, category: String = "Free Weights", assisted: Int = 0) = SessionExercise("X", category = category, isAssisted = assisted).describe(set)
        assertEquals("1.020,5 kg × 8" to listOf("RPE 8,5"), show(SessionSet(weight = 1020.5, reps = 8, rpe = 8.5)))
        assertEquals("+10 kg × 6", show(SessionSet(weight = 10.0, reps = 6), "Bodyweight").first)
        assertEquals("12 herh.", show(SessionSet(weight = 0.0, reps = 12), "Bodyweight").first)
        assertEquals("12,5 kg × 8", show(SessionSet(weight = -12.5, reps = 8), "Bodyweight", 1).first)
        assertEquals("5,2 km" to listOf("28:45", "150 bpm"), show(SessionSet(distance = 5.2, duration = 1725, heartRate = 150), "Cardio"))
        assertEquals("1:30" to listOf("+5 kg"), show(SessionSet(duration = 90, weight = 5.0), "Functional"))
        assertEquals("—" to emptyList<String>(), show(SessionSet()))
        assertEquals("60 kg × 8", formatSet(SessionSet(reps = 8, weight = 60.0)))
        assertEquals("513 kg (was 481 kg)", PersonalRecord("volume", "X", 480.2, 512.5, "kg").shown)
        assertEquals("1:00:00 (was 30:00)", PersonalRecord("session_duration", null, 1800.0, 3600.0, "sec").shown)
        assertEquals("50 kg", PersonalRecord("weight", "X", 0.0, 50.0, "kg").shown)
        assertEquals(Triple("102,5", "kg", "× 5"), ExerciseRecord("Squat", "weight", 102.5, 5).parts())
        assertEquals(Triple("1:30", null, null), ExerciseRecord("Plank", "duration", 90.0).parts())
    }

    @Test fun recordsOfAWorkout() {
        val session = Session(
            9, 1, "Benen", startedAt = "2026-12-01T10:00:00Z", completedAt = "2026-12-01T11:00:00Z",
            exercises = listOf(
                SessionExercise("Squat", sets = listOf(SessionSet(1, 9, 125.0, completed = 1), SessionSet(2, 9, 200.0))),
                SessionExercise("Nieuw", sets = listOf(SessionSet(1, 9, 125.0, completed = 1))),
            ),
        )
        val others = listOf(a, b).map { SessionItem(it.sessionId, 1, startedAt = it.startedAt, completedAt = it.startedAt.replace("T10", "T12"), exerciseCount = 1, volume = it.volume) }
        val found = personalRecords(session, { if (it == "squat") ExerciseProgress("Squat", sessions = listOf(a, b)) else null }, others)
        assertEquals(setOf("weight", "reps", "session_volume", "session_exercises"), found.map { it.type }.toSet())
        assertEquals(120.0 to 125.0, found.first { it.type == "weight" }.let { it.prevValue to it.newValue })
        assertEquals(emptyList<PersonalRecord>(), personalRecords(session, { null }, emptyList()))
    }

    private val template = Template(
        0, "Pull day", "Rustig opbouwen", "Rug", 45, "trophy",
        listOf(
            TemplateExercise("Assisted Pull-up", "Bodyweight", 3, 8, -25.0, defaultRpe = 8.0, defaultHeartRate = 140, defaultRestTime = 90, equipment = "Machine", isAssisted = 1),
            TemplateExercise("Row", "Free Weights", 3, 10, 0.0),
        ),
    )

    private fun first(json: String) = parseTemplateJson("""{"name":"X","exercises":[$json]}""").first!!.exercises[0]

    @Test fun templatesAsJson() {
        assertEquals(template.copy(exercises = template.exercises), parseTemplateJson(template.toJsonText()).first)
        assertEquals(1 to -20.0, first("""{"exerciseName":"Dip","sets":3,"reps":8,"weight":-20}""").let { it.isAssisted to it.defaultWeight })
        assertEquals(0 to 10.0, first("""{"exerciseName":"Curl","weight":-10,"isAssisted":0}""").let { it.isAssisted to it.defaultWeight })
        val loose = first("""{"name":"Squat","sets":"4","reps":"8-12","weight":"22,5","restTime":60}""")
        assertEquals(listOf(4, 8, 22.5, 60), listOf(loose.defaultSets, loose.defaultReps, loose.defaultWeight, loose.defaultRestTime))
        assertEquals(2 to 80.0, first("""{"name":"Squat","sets":[{"reps":5,"weight":80},{"reps":5}]}""").let { it.defaultSets to it.defaultWeight })
        assertEquals(0 to 60, first("""{"name":"Plank","sets":3,"duration":60}""").let { it.defaultReps to it.defaultDuration })
        assertEquals("Ongeldig JSON-formaat", parseTemplateJson("{ name:").second)
        assertNotNull(parseTemplateJson("""{"name":"X","exercises":[]}""").second)
        assertTrue(parseTemplateJson("""{"name":"X","exercises":[{"name":"A"},null]}""").second!!.contains("#2"))
    }

    @Test fun aTemplateOutOfAWorkout() {
        val session = Session(
            7, name = "Vrije training", startedAt = "2026-11-01T10:00:00Z", completedAt = "2026-11-01T10:50:00Z",
            exercises = listOf(
                SessionExercise(
                    "Squat", 1, "Free Weights", "Barbell", restTime = 120,
                    sets = listOf(SessionSet(1, 8, 60.0, completed = 1), SessionSet(2, 6, 80.0, rpe = 8.0, completed = 1), SessionSet(3, 5, 100.0)),
                ),
                SessionExercise("Plank", 0, "Functional", perSide = 1, sets = listOf(SessionSet(1, 0, duration = 45, completed = 1))),
                SessionExercise("  ", 2),
            ),
        )
        val made = session.toTemplate()
        assertEquals(50, made.estimatedTime)
        assertEquals(listOf("Plank", "Squat"), made.exercises.map { it.exerciseName })
        assertEquals(listOf(2, 6, 80.0, 8.0, 120), made.exercises[1].let { listOf(it.defaultSets, it.defaultReps, it.defaultWeight, it.defaultRpe, it.defaultRestTime) })
        assertEquals(listOf(45, 1, 90), made.exercises[0].let { listOf(it.defaultDuration, it.perSide, it.defaultRestTime) })
        assertEquals(true to false, made.exercises[0].toDraft("a").let { it.tracksTime to it.tracksReps })
        assertEquals(made, made.toDraft().toTemplate(0))
    }

    @Test fun lastTimeIsTheLastWorkoutThatWasDone() {
        val progress = ExerciseProgress("Squat", sessions = listOf(a, b))
        assertEquals(1, progress.lastSets().size)
        assertNull(progress.lastSets(Session(2, startedAt = b.startedAt)).firstOrNull { it.weight == 120.0 })
    }
}
