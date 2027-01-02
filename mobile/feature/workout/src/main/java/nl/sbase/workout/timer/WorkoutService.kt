package nl.sbase.workout.timer

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.app.core
import nl.sbase.core.text.t
import nl.sbase.workout.Hold
import nl.sbase.workout.R
import nl.sbase.workout.Rest
import nl.sbase.workout.Session
import nl.sbase.workout.SessionEditor
import nl.sbase.workout.Workouts
import nl.sbase.workout.activeSeconds
import nl.sbase.workout.clock
import nl.sbase.workout.describe
import nl.sbase.workout.nextSet
import nl.sbase.core.ui.Look
import androidx.compose.ui.graphics.toArgb

/** Keeps the running workout in the notifications, with the clock, the rest and the next set, until it is finished. */
class WorkoutService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val workouts by lazy { Workouts.of(core) }
    private var awake: PowerManager.WakeLock? = null

    /** What the notification shows. */
    private data class Scene(val editor: SessionEditor, val session: Session?, val gone: Boolean, val rest: Rest?, val hold: Hold?)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Alerts.channels(this)
        if (!show(base().setContentTitle(t("workout.app.running")).build())) return
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sbase:rest").apply { setReferenceCounted(false) }
        scope.launch {
            core.ready()
            scenes().distinctUntilChanged().collectLatest { scene ->
                val session = scene?.session
                when {
                    scene == null || scene.gone || session?.completedAt != null -> end()
                    session != null -> {
                        keepAwake(listOfNotNull(scene.rest?.endsAt, scene.hold?.endsAt()).minOrNull())
                        show(notification(scene.editor, session, scene.rest, scene.hold))
                    }
                }
            }
        }
    }

    private fun scenes(): Flow<Scene?> = workouts.following.flatMapLatest { id ->
        if (id == null) return@flatMapLatest flowOf(null)
        val editor = workouts.editor(id)
        val timers = workouts.timers
        val sessions = core.store.watch(nl.sbase.workout.WorkoutDocs.sessions).map { state ->
            // Deleted here or somewhere else: it is no longer in the list.
            state.data?.none { timers.same(it.sessionId, id) } == true
        }
        combine(editor.state, sessions, timers.rest.state, timers.hold.state) { state, gone, rest, hold ->
            Scene(editor, state.data, gone && state.data == null || state.error?.status == 404, rest?.takeIf { timers.same(it.sessionId, id) }, hold?.takeIf { timers.same(it.sessionId, id) })
        }
    }

    private fun end() {
        workouts.follow(null)
        stop()
    }

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** The processor sleeps with the screen off; a rest of a minute has to end on the second. */
    private fun keepAwake(until: Long?) {
        val lock = awake ?: return
        val left = until?.let { it - System.currentTimeMillis() + 2_000 } ?: 0
        if (left > 0) lock.acquire(left.coerceAtMost(LONGEST_MS)) else if (lock.isHeld) lock.release()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_STICKY
        scope.launch {
            core.ready()
            val timers = workouts.timers
            val editor = workouts.following.value?.let(workouts::editor)
            when (action) {
                MORE_REST -> timers.rest.adjust(15)
                SKIP_REST -> timers.rest.stop()
                RESUME -> if (editor?.session?.pausedAt != null) editor.togglePause()
                PAUSE -> if (editor?.session?.pausedAt == null) editor?.togglePause()
                SET_DONE -> editor?.session?.nextSet()?.let { (exercise, set) ->
                    workouts.alerts.clear()
                    editor.toggleSet(exercise, set)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun show(notification: Notification): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        true
    } catch (error: RuntimeException) {
        // Android does not allow it now; the workout itself goes on without the notification.
        Log.w("WorkoutService", "No foreground service", error)
        stopSelf()
        false
    }

    private fun base() = NotificationCompat.Builder(this, Alerts.CHANNEL_RUNNING)
        .setSmallIcon(R.drawable.ic_workout)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setColor(Look.identity("workout", light = false).toArgb())
        .setCategory(NotificationCompat.CATEGORY_WORKOUT)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })

    private fun notification(editor: SessionEditor, session: Session, rest: Rest?, hold: Hold?): Notification {
        val now = System.currentTimeMillis()
        val builder = base().setContentIntent(Alerts.openSession(this, editor.id))
        val next = session.nextSet()
        val upcoming = next?.let { (index, set) ->
            val exercise = session.exercises[index]
            "${exercise.exerciseName} · ${t("workout.app.setOf", "set" to set + 1, "count" to exercise.sets.size)}"
        }
        fun clockFrom(time: Long, down: Boolean = false) =
            builder.setWhen(time).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(down)
        when {
            session.pausedAt != null -> builder.setShowWhen(false).setContentTitle(session.name)
                .setContentText("${t("Paused")} · ${clock(session.activeSeconds())}")
                .addAction(0, t("Resume"), action(RESUME))
            hold != null && hold.isRunning -> {
                if (hold.endsAt() != null) clockFrom(hold.endsAt()!!, down = true) else clockFrom(now - hold.elapsed(now))
                builder.setContentTitle(hold.name).setContentText("${t("Set")} ${hold.number}")
            }
            rest != null -> clockFrom(rest.endsAt, down = true).setContentTitle(t("Rest time")).setContentText(upcoming)
                .addAction(0, t("workout.app.moreRest"), action(MORE_REST))
                .addAction(0, t("Skip"), action(SKIP_REST))
            else -> {
                clockFrom(now - session.activeSeconds() * 1000).setContentTitle(session.name)
                if (next == null) {
                    builder.setContentText(t(if (session.exercises.isEmpty()) "workout.app.noExercisesYet" else "workout.app.allDone"))
                        .addAction(0, t("Finish"), Alerts.openSession(this, editor.id, finish = true))
                } else {
                    val exercise = session.exercises[next.first]
                    val target = exercise.describe(exercise.sets[next.second]).first
                    builder.setContentText(listOfNotNull(upcoming, target.takeIf { it != "—" }).joinToString(" · "))
                        .addAction(0, t("workout.app.setDone"), action(SET_DONE))
                }
                builder.addAction(0, t("Pause"), action(PAUSE))
            }
        }
        return builder.build()
    }

    private fun action(name: String): PendingIntent = PendingIntent.getService(
        this, name.hashCode(), Intent(this, WorkoutService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val NOTIFICATION_ID = 7101
        private const val LONGEST_MS = 30L * 60 * 1000
        private const val MORE_REST = "moreRest"
        private const val SKIP_REST = "skipRest"
        private const val SET_DONE = "setDone"
        private const val PAUSE = "pause"
        private const val RESUME = "resume"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, WorkoutService::class.java))
            } catch (error: RuntimeException) {
                Log.w("WorkoutService", "Not started", error)
            }
        }
    }
}
