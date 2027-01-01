package nl.sbase.workout

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.runBlocking
import nl.sbase.core.app.Core
import nl.sbase.core.app.HasCore
import nl.sbase.testkit.FakeServer
import nl.sbase.testkit.json
import nl.sbase.testkit.testCore
import nl.sbase.workout.timer.Alerts
import nl.sbase.workout.timer.WorkoutService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

class HoldingApp : Application(), HasCore {
    override lateinit var core: Core
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "nl-rNL", application = HoldingApp::class)
class NotificationTest {
    private val app = ApplicationProvider.getApplicationContext<HoldingApp>()
    private lateinit var core: Core
    private val startedAt = Instant.now().minus(10, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS)
    private val session = Session(
        12, name = "Benen", startedAt = startedAt.toString(),
        exercises = listOf(SessionExercise("Squat", restTime = 90, sets = listOf(SessionSet(1, 8, 60.0), SessionSet(2, 8, 60.0)))),
    )

    @Before fun open() = runBlocking {
        core = testCore(FakeServer().apply { answer = { json("{}", 500) } })
        app.core = core
        // WorkManager is not there in a test; the store opens before that.
        runCatching { core.start() }
        core.ready()
        core.store.put(WorkoutDocs.sessions, listOf(session.item()))
        core.store.put(WorkoutDocs.session(12), session)
    }

    private val manager get() = app.getSystemService(NotificationManager::class.java)
    private fun shown(): Notification? = manager.activeNotifications.firstOrNull { it.id == 7101 }?.notification
    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.buttons() = actions.orEmpty().map { it.title.toString() }

    private fun until(what: String, test: () -> Boolean) {
        repeat(100) {
            ShadowLooper.idleMainLooper()
            if (test()) return
            Thread.sleep(50)
        }
        throw AssertionError("$what; now: ${shown()?.title()} ${shown()?.buttons()}")
    }

    @Test fun followsTheWorkoutUntilItIsFinished() {
        val workouts = Workouts.of(core)
        workouts.follow(12)
        val service = Robolectric.buildService(WorkoutService::class.java).create().startCommand(0, 1)
        until("running") { shown()?.title() == "Benen" }
        val running = shown()!!
        assertTrue(running.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(startedAt.toEpochMilli().toDouble(), running.`when`.toDouble(), 2_000.0)
        assertEquals(listOf("Set gedaan", "Pauzeren"), running.buttons())

        val done = shadowOf(running.actions[0].actionIntent).savedIntent
        service.withIntent(done).startCommand(0, 2)
        until("rest") { shown()?.extras?.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) == true }
        assertEquals(1, workouts.editor(12).session!!.exercises[0].sets[0].completed)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val before = alarms.scheduledAlarms.single().triggerAtMs
        assertEquals(System.currentTimeMillis() + 90_000.0, before.toDouble(), 3_000.0)

        service.withIntent(shadowOf(shown()!!.actions[0].actionIntent).savedIntent).startCommand(0, 3)
        until("longer") { alarms.scheduledAlarms.singleOrNull()?.triggerAtMs == before + 15_000 }
        service.withIntent(shadowOf(shown()!!.actions[1].actionIntent).savedIntent).startCommand(0, 4)
        until("skipped") { alarms.scheduledAlarms.isEmpty() }
        until("running again") { shown()?.title() == "Benen" }

        runBlocking { workouts.editor(12).finish("Benen", "", 600) }
        until("finished") { workouts.following.value == null }
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test fun ringsWhenTheRestIsOver() {
        val alerts = Workouts.of(core).alerts
        alerts.restOver(Rest(12, "a", "Squat", 0, 2, 90, System.currentTimeMillis()))
        val message = manager.activeNotifications.single { it.id == Alerts.MESSAGE_ID }.notification
        assertTrue(message.title().contains("2"))
        assertNotNull(message.contentIntent)
        alerts.clear()
        assertNull(manager.activeNotifications.firstOrNull { it.id == Alerts.MESSAGE_ID })
    }
}
