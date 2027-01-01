package nl.sbase.workout

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import nl.sbase.core.app.Core
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.testCore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A whole workout without a connection: everything is on the phone at once and waits in the outbox. */
@RunWith(RobolectricTestRunner::class)
class EditorTest {
    private val server = FakeServer().apply { answer = { json("{}", 503) } }
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private suspend fun offline(): Core = testCore(server).also { core ->
        core.store.open(core.session.owner)
        core.store.put(WorkoutDocs.sessions, emptyList())
        core.store.put(WorkoutDocs.activity, ActivityHistory())
        core.store.put(WorkoutDocs.template(4), Template(4, "Benen", exercises = listOf(
            TemplateExercise("Squat", "Free Weights", 3, 8, 60.0, defaultRestTime = 90, equipment = "Barbell"),
            TemplateExercise("Plank", "Functional", 2, 0, defaultDuration = 45, defaultRestTime = 0),
        )))
        core.store.put(WorkoutDocs.progress("Squat"), ExerciseProgress("Squat", sessions = listOf(
            ProgressSession(1, "2026-01-01T10:00:00Z", sets = listOf(SessionSet(1, 8, 65.0, completed = 1))),
        )))
    }

    @Test fun fromStartToFinish() = runBlocking {
        val core = offline()
        val workouts = Workouts.of(core)
        assertNull(workouts.start(99))
        val id = workouts.start(4)!!
        val editor = workouts.editor(id)
        withTimeout(5000) { editor.state.first { it.data != null } }
        withTimeout(5000) { editor.history.first { it.isNotEmpty() } }
        assertEquals(listOf(65.0, 65.0, 65.0), editor.session!!.exercises[0].sets.map { it.weight })
        assertEquals(id, workouts.running()?.sessionId)

        editor.edit(later = true) { it.withValue(0, 0, SetField.Weight, 70.0) }
        editor.toggleSet(0, 0)
        assertEquals(listOf(70.0, 70.0, 70.0), editor.session!!.exercises[0].sets.map { it.weight })
        val rest = workouts.timers.rest.state.value!!
        assertEquals(listOf<Any?>("squat", 0, 2, 90), listOf(rest.exercise, rest.set, rest.next, rest.total))
        editor.removeSet(0, 0)
        assertNull(workouts.timers.rest.state.value)
        editor.finishTimedSet(1, 0, 50)
        editor.edit { it.addExercise(SessionExercise("Lunge", sets = listOf(SessionSet(1, 10)))) }
        editor.togglePause()
        assertNotNull(editor.session!!.pausedAt)
        editor.flush()
        delay(300)
        assertEquals(editor.session, core.store.peek(WorkoutDocs.session(id)))

        editor.finish("Benen", "Ging goed", 1800)
        delay(300)
        val done = core.store.peek(WorkoutDocs.session(id))!!
        assertEquals(1800, done.activeSeconds())
        assertEquals(listOf("Squat", "Plank", "Lunge"), done.exercises.map { it.exerciseName })
        assertEquals(1, core.store.peek(WorkoutDocs.activity)!!.workouts.size)
        assertNull(workouts.running())
        val waiting = core.store.pending.value.map { it.change }
        assertEquals("session.start", waiting.first().kind)
        assertTrue(waiting.drop(1).all { it.kind == "session.save" })
    }

    private class Bell : Ringer {
        val rang = mutableListOf<String>()
        val alarms = mutableMapOf<String, Long?>()
        override fun wakeAt(kind: String, at: Long?) { alarms[kind] = at }
        override fun restOver(rest: Rest) { rang += "rest ${rest.next}" }
        override fun holdOver(hold: Hold) { rang += "hold ${hold.number}" }
    }

    @Test fun timersSurviveTheProcess() = runBlocking {
        val store = context.getSharedPreferences("timers-test", 0)
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val first = Timers(store, scope, Bell())
        first.rest.start(Rest(1, "squat", "Squat", 0, 2, 60))
        first.hold.set(Hold(1, "plank", "Plank", 0, 1, 30))
        scope.cancel()

        val bell = Bell()
        val later = CoroutineScope(Dispatchers.Default + SupervisorJob())
        val second = Timers(store, later, bell)
        assertEquals(2, second.rest.state.value?.next)
        assertNotNull(bell.alarms["rest"])
        assertEquals("Plank", second.hold.state.value?.name)
        second.rest.adjust(15)
        assertEquals(75, second.rest.state.value?.total)
        second.rest.start(Rest(1, "squat", "Squat", 0, 2, 1, System.currentTimeMillis() + 150))
        withTimeout(3000) { while (bell.rang.isEmpty()) delay(20) }
        assertEquals(listOf("rest 2"), bell.rang)
        assertNull(second.rest.state.value)
        assertNull(bell.alarms["rest"])
        later.cancel()
    }
}
