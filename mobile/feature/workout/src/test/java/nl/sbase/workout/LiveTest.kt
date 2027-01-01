package nl.sbase.workout

import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.core.ui.Dates
import nl.sbase.testkit.liveCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Sends every kind of change to a real backend and compares what the phone showed with what the server made of it. */
@RunWith(RobolectricTestRunner::class)
class LiveTest {
    private val core by lazy { liveCore() }
    private val store get() = core.store
    private val outbox by lazy { Outbox(core.api, store) }

    private suspend fun <T : Any> fresh(doc: Doc<T>): T {
        assertNull("${doc.path}", store.refresh(doc)?.message)
        return store.peek(doc)!!
    }

    private suspend fun send(vararg changes: Change) {
        changes.forEach { store.submit(it) }
        outbox.flush()
        assertEquals(emptyList<String>(), store.pending.value.map { "${it.change.kind}: ${it.row.error}" })
    }

    private fun ProgressSession.figures() = sets.map { it.copy(editedFields = null) }

    @Test fun everyDocument() = runBlocking {
        for (doc in WorkoutDocs.offline) fresh(doc)
        for (doc in WorkoutDocs.missing(store)) fresh(doc)
        assertEquals(emptyList<String>(), WorkoutDocs.missing(store).map { it.path })
        val finished = store.peek(WorkoutDocs.sessions)!!.first { !it.isActive }
        val session = store.peek(WorkoutDocs.session(finished.sessionId))!!
        assertEquals(finished, session.item().copy(startedAt = finished.startedAt, completedAt = finished.completedAt))
    }

    @Test fun aWholeWorkout() = runBlocking {
        for (doc in WorkoutDocs.offline) fresh(doc)
        val templateId = Ids.next()
        val plan = Template(
            templateId, "Test app", "Kort", "Benen, Rug", 40, "trophy",
            listOf(
                TemplateExercise("Testsquat app", "Free Weights", 3, 8, 62.5, defaultRestTime = 90, equipment = "Barbell"),
                TemplateExercise("Testplank app", "Functional", 2, 0, null, defaultDuration = 45, defaultRestTime = 30, equipment = "Bodyweight", perSide = 1),
            ),
        )
        store.submit(WorkoutChanges.createTemplate(plan, templateId))
        val workouts = Workouts.of(core)
        val begun = workouts.start(templateId)!!
        val editor = workouts.editor(begun)
        withTimeout(5000) { editor.state.first { it.data != null } }
        editor.toggleSet(0, 0)
        editor.edit { it.withValue(0, 1, SetField.Weight, 70.0) }
        editor.toggleSet(0, 1)
        editor.edit { it.addExercise(SessionExercise("Testcurl app", category = "Free Weights", equipment = "Dumbbell", perSide = 0, isAssisted = 0, restTime = 60, sets = listOf(SessionSet(1, 10, 12.5, completed = 1, editedFields = "reps")))) }
        editor.flush()
        send()
        val realTemplate = store.currentId(templateId)
        val id = store.currentId(begun)
        try {
            assertTrue(realTemplate > 0 && id > 0)
            fun plain(session: Session) = session.copy(
                sessionId = 0, startedAt = "", pausedSeconds = 0, exercises = session.exercises.map { it.copy(templateExercise = null, perSide = it.perSide ?: 0, isAssisted = it.isAssisted ?: 0) },
            )
            val shown = plain(editor.session!!)
            val server = fresh(WorkoutDocs.session(id))
            assertEquals(shown.copy(templateId = realTemplate), plain(server).copy(name = shown.name))
            assertEquals(listOf(70.0, 70.0), server.exercises[0].sets.drop(1).map { it.weight })
            assertEquals(plan.copy(templateId = realTemplate), fresh(WorkoutDocs.template(realTemplate)).let { got ->
                got.copy(exercises = got.exercises.map { it.copy(defaultReps = it.defaultReps ?: 0) })
            })
            assertEquals(realTemplate, fresh(WorkoutDocs.templates).last().templateId)

            delay(2500)
            editor.togglePause()
            editor.flush()
            send()
            assertEquals(editor.session!!.pausedAt, fresh(WorkoutDocs.session(id)).pausedAt)
            editor.finish("Test app klaar", "Notitie", 1500)
            send()
            val done = store.peek(WorkoutDocs.session(id))!!
            assertEquals(1500, done.activeSeconds())
            val guess = store.peek(WorkoutDocs.sessions)!!.first { it.sessionId == id }
            val progress = store.peek(WorkoutDocs.progress("Testsquat app"))
            val finished = fresh(WorkoutDocs.session(id))
            assertEquals(1500, finished.activeSeconds())
            assertEquals("Test app klaar" to "Notitie", finished.name to finished.notes)
            val row = fresh(WorkoutDocs.sessions).first { it.sessionId == id }
            assertEquals(guess.copy(startedAt = row.startedAt, completedAt = row.completedAt), row)
            val now = fresh(WorkoutDocs.progress("Testsquat app"))
            if (progress != null) assertEquals(progress.sessions.map { it.figures() }, now.sessions.map { it.figures() })
            assertTrue(fresh(WorkoutDocs.exercises).any { it.name == "Testcurl app" })
            assertTrue(fresh(WorkoutDocs.activity).workouts.any { it.sessionId == id })

            store.submit(WorkoutChanges.mergeExercises("Testcurl app", "Testcurl app twee"))
            val merged = store.peek(WorkoutDocs.exercises)!!.map { it.name }
            send()
            assertEquals(merged, fresh(WorkoutDocs.exercises).map { it.name })
            assertEquals("Testcurl app twee", fresh(WorkoutDocs.session(id)).exercises.last().exerciseName)

            val edited = plan.copy(templateId = realTemplate, name = "Test app 2", icon = null, exercises = plan.exercises.reversed())
            send(WorkoutChanges.editTemplate(edited))
            assertEquals(edited, fresh(WorkoutDocs.template(realTemplate)).let { got -> got.copy(exercises = got.exercises.map { it.copy(defaultReps = it.defaultReps ?: 0) }) })
            val before = store.peek(WorkoutDocs.templates)!!.map { it.templateId }
            send(WorkoutChanges.orderTemplates(listOf(realTemplate) + (before - realTemplate)))
            assertEquals(realTemplate, fresh(WorkoutDocs.templates).first().templateId)
            send(WorkoutChanges.orderTemplates(before))
            assertEquals(before, fresh(WorkoutDocs.templates).map { it.templateId })
        } finally {
            send(WorkoutChanges.deleteSession(id, "Test"), WorkoutChanges.deleteTemplate(plan.copy(templateId = realTemplate).item()))
        }
        assertTrue(fresh(WorkoutDocs.sessions).none { it.sessionId == id })
        assertTrue(fresh(WorkoutDocs.templates).none { it.templateId == realTemplate })
    }

    @Test fun sports() = runBlocking {
        fresh(WorkoutDocs.activity)
        val new = Ids.next()
        val today = Dates.today()
        store.submit(WorkoutChanges.createSport("Testroeien app", "kayak", new))
        store.submit(WorkoutChanges.logSport(new, "Testroeien app", today))
        store.submit(WorkoutChanges.logSport(new, "Testroeien app", today.minusDays(1)))
        store.submit(WorkoutChanges.unlogSport(new, "Testroeien app", today.minusDays(1)))
        send()
        val id = store.currentId(new)
        val guess = store.peek(WorkoutDocs.activity)!!
        val real = fresh(WorkoutDocs.activity)
        assertEquals(guess.sportDays.toSet(), real.sportDays.toSet())
        assertEquals(guess.sports.toSet(), real.sports.toSet())
        send(WorkoutChanges.editSport(Sport(id, "Testkano app", "sailing")))
        assertEquals("Testkano app", fresh(WorkoutDocs.activity).sports.first { it.sportId == id }.name)
        send(WorkoutChanges.unlogSport(id, "Testkano app", today), WorkoutChanges.removeSport(Sport(id, "Testkano app", "sailing")))
        val left = store.peek(WorkoutDocs.activity)
        assertEquals(left!!.visibleSports, fresh(WorkoutDocs.activity).visibleSports)
    }

    @Test fun aSportThatComesBack() = runBlocking {
        fresh(WorkoutDocs.activity)
        val today = Dates.today()
        val first = Ids.next()
        store.submit(WorkoutChanges.createSport("Testroeien app terug", "kayak", first))
        send(WorkoutChanges.logSport(first, "Testroeien app terug", today))
        val id = store.currentId(first)
        send(WorkoutChanges.removeSport(Sport(id, "Testroeien app terug", "kayak")))
        val again = Ids.next()
        store.submit(WorkoutChanges.createSport("Testroeien app terug", "sailing", again))
        send(WorkoutChanges.logSport(again, "Testroeien app terug", today.minusDays(1)))
        try {
            assertEquals(id, store.currentId(again))
            val kept = store.peek(WorkoutDocs.activity)!!
            val real = fresh(WorkoutDocs.activity)
            assertEquals(real.sports.sortedBy { it.sportId }, kept.sports.sortedBy { it.sportId })
            assertEquals(real.sportDays.sortedBy { it.toString() }, kept.sportDays.sortedBy { it.toString() })
        } finally {
            send(
                WorkoutChanges.unlogSport(id, "Testroeien app terug", today), WorkoutChanges.unlogSport(id, "Testroeien app terug", today.minusDays(1)),
                WorkoutChanges.removeSport(Sport(id, "Testroeien app terug", "sailing")),
            )
        }
    }

    @Test fun measurements() = runBlocking {
        fresh(WorkoutDocs.measurements)
        val day = LocalDate.of(2020, 2, 29)
        val new = Ids.next()
        val values = mapOf(BodyField.Weight to 80.5, BodyField.Height to 181.0, BodyField.Fat to 15.0, BodyField.FatMass to 12.1, BodyField.Waist to 84.0, BodyField.Neck to null)
        store.submit(WorkoutChanges.saveMeasurement(day, values, new))
        val token = "0a1b2c3d-0000-4000-8000-00000000000b"
        val png = java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==")
        File(store.uploads, token).writeBytes(png)
        WorkoutChanges.addPhoto(new, LocalFile(token, "foto.png", "image/png")).forEach { store.submit(it) }
        val guess = store.peek(WorkoutDocs.measurements)!!.first { it.measurementId == new }
        assertEquals(1, guess.photos.size)
        send()
        val id = store.currentId(new)
        try {
            val kept = store.peek(WorkoutDocs.measurements)
            val all = fresh(WorkoutDocs.measurements)
            assertEquals(kept, all)
            val row = all.first { it.measurementId == id }
            assertEquals(guess.copy(measurementId = id, photos = row.photos), row)
            send(WorkoutChanges.deletePhoto(row.photos.single().photoId))
            store.submit(WorkoutChanges.editMeasurement(id, day, BodyField.entries.associateWith { if (it == BodyField.Weight) 79.0 else null }))
            val edited = store.peek(WorkoutDocs.measurements)
            send()
            assertEquals(edited, fresh(WorkoutDocs.measurements))
        } finally {
            send(WorkoutChanges.deleteMeasurement(Measurement(id, day.toString())))
        }
        assertTrue(fresh(WorkoutDocs.measurements).none { it.measurementId == id })
    }
}
