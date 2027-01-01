package nl.sbase.workout

import android.content.Context
import androidx.core.content.edit
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.core.app.Core
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Ids
import nl.sbase.core.ui.Dates
import nl.sbase.workout.timer.Alerts
import nl.sbase.workout.timer.WorkoutService

/**
 * The running workout, the timers and what belongs to them, for as long as the process lives: `Workouts.of(core)`.
 * Also for the dashboard, widgets and tiles.
 */
class Workouts private constructor(private val core: Core) {
    private val settings = core.context.getSharedPreferences("workout", Context.MODE_PRIVATE)
    private val editors = LinkedHashMap<Long, SessionEditor>()

    val alerts = Alerts(core)
    val timers = Timers.of(core, alerts)

    private val loud = MutableStateFlow(settings.getBoolean(SOUND, true))
    val sound: StateFlow<Boolean> = loud

    private val followed = MutableStateFlow(settings.getLong(FOLLOWED, 0).takeIf { it != 0L })

    /** The workout that the notification is about. */
    val following: StateFlow<Long?> = followed

    fun setSound(on: Boolean) {
        loud.value = on
        settings.edit { putBoolean(SOUND, on) }
    }

    /** One editor per workout, also when it is asked for by its temporary and by its real id. */
    @Synchronized
    fun editor(id: Long): SessionEditor {
        val real = core.store.currentId(id)
        editors.values.firstOrNull { core.store.currentId(it.id) == real }?.let { return it }
        while (editors.size >= MAX_EDITORS) {
            val oldest = editors.keys.firstOrNull { it != followed.value } ?: break
            editors.remove(oldest)?.let { old ->
                core.scope.launch {
                    old.flush()
                    old.close()
                }
            }
        }
        return SessionEditor(core, timers, id).also { editors[id] = it }
    }

    @Synchronized
    private fun forgetAll() {
        editors.values.forEach { it.close() }
        editors.clear()
    }

    /** Opens the timer for a set that is held for a time. */
    fun hold(sessionId: Long, key: String, exercise: SessionExercise, set: Int, target: Int?) {
        val seconds = exercise.sets.getOrNull(set)?.duration?.takeIf { it > 0 } ?: target?.takeIf { it > 0 }
        timers.hold.set(Hold(sessionId, key, exercise.exerciseName, set, set + 1, seconds, exercise.bothSides))
    }

    /** Shows a running workout in the notification until it is finished. */
    fun follow(id: Long?) {
        followed.value = id
        settings.edit { if (id == null) remove(FOLLOWED) else putLong(FOLLOWED, id) }
        if (id != null) WorkoutService.start(core.context)
    }

    /** The running workout that began last, or null. */
    suspend fun running(): SessionItem? = core.store.peek(WorkoutDocs.sessions)?.firstOrNull { it.isActive }

    /**
     * Begins a workout, with or without a connection, and gives its id for the route `/workouts/session/<id>`. Null when
     * the template is not on the phone and cannot be fetched either. Look at [running] first: the user has to choose
     * what happens to a workout that is still open. On a screen `rememberWorkoutStarter()` does all of that.
     */
    suspend fun start(templateId: Long?): Long? {
        val id = Ids.next()
        val startedAt = Dates.nowIso()
        val template = templateId?.let { here(WorkoutDocs.template(it)) ?: return null }
        val history = template?.exercises.orEmpty().map { it.exerciseName }.distinctBy(::exerciseKey)
            .associate { exerciseKey(it) to core.store.peek(WorkoutDocs.progress(it)) }
        val session = template?.toSession(id, startedAt) { history[it] } ?: Session(id, name = QUICK_START_NAME, startedAt = startedAt)
        core.store.submit(WorkoutChanges.start(session))
        core.store.submit(WorkoutChanges.save(session))
        return id
    }

    /** Ends a running workout as it is now, or deletes it when nothing was done. */
    suspend fun close(item: SessionItem) {
        timers.stopFor(item.sessionId)
        val session = here(WorkoutDocs.session(item.sessionId))
        if (item.completedSetsCount == 0 || session == null) core.store.submit(WorkoutChanges.deleteSession(item.sessionId, item.name))
        else {
            val ended = session.copy(sessionId = item.sessionId, completedAt = session.endAfter(session.activeSeconds()), pausedAt = null)
            core.store.submit(WorkoutChanges.save(ended))
        }
    }

    private suspend fun <T : Any> here(doc: Doc<T>): T? = core.store.peek(doc) ?: run {
        core.store.refresh(doc)
        core.store.peek(doc)
    }

    /**
     * The contents of a new exercise in a workout: the sets of last time, else what a template says about it. Null when
     * nobody did it before, so the user has to set it up.
     */
    suspend fun suggestion(name: String, session: Session?): SessionExercise? {
        val doc = WorkoutDocs.progress(name)
        val progress = core.store.peek(doc) ?: run {
            if (core.online.isOnline.value) withTimeoutOrNull(PATIENCE_MS) { core.store.refresh(doc) }
            core.store.peek(doc)
        }
        val item = core.store.peek(WorkoutDocs.exercises)?.firstOrNull { exerciseKey(it.name) == exerciseKey(name) }
        val planned = core.store.peek(WorkoutDocs.templates).orEmpty().firstNotNullOfOrNull { template ->
            core.store.peek(WorkoutDocs.template(template.templateId))?.exercises?.firstOrNull { exerciseKey(it.exerciseName) == exerciseKey(name) }
        }
        val last = progress?.lastSets(session).orEmpty()
        if (last.isEmpty()) return planned?.toDraft("")?.toSessionExercise(0)
        return SessionExercise(
            exerciseName = item?.name ?: name.trim(), category = progress?.category ?: item?.category,
            equipment = normalizeEquipment(progress?.sessions?.lastOrNull { it.equipment != null }?.equipment ?: item?.equipment),
            perSide = planned?.perSide ?: 0, isAssisted = if (last.any { (it.weight ?: 0.0) < 0 }) 1 else 0,
            restTime = planned?.defaultRestTime, sets = setsFromHistory(last),
        )
    }

    private fun watchOver() {
        core.scope.launch {
            core.ready()
            timers.check()
            core.session.credentials.map { core.session.owner }.distinctUntilChanged().drop(1).collect {
                forgetAll()
                timers.rest.stop()
                timers.hold.set(null)
                follow(null)
            }
        }
    }

    companion object {
        private const val SOUND = "sound"
        private const val FOLLOWED = "following"
        private const val MAX_EDITORS = 4
        private const val PATIENCE_MS = 2_500L
        private val all = ConcurrentHashMap<Core, Workouts>()

        fun of(core: Core): Workouts = all[core] ?: synchronized(all) { all.getOrPut(core) { Workouts(core) } }

        /** Starts the work in the background. Once per process, by the feature itself. */
        internal fun attach(core: Core) {
            if (attached.add(System.identityHashCode(core))) of(core).watchOver()
        }

        private val attached = Collections.synchronizedSet(HashSet<Int>())
    }
}
