package nl.sbase.workout

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import nl.sbase.core.app.Core
import nl.sbase.core.store.DocState

/**
 * One workout while it is being changed. The screen and the notification share it, so both see every step at once:
 * an edit is visible immediately, goes into the outbox right after (typing a moment later) and survives the end of the process.
 */
class SessionEditor internal constructor(private val core: Core, private val timers: Timers, val id: Long) {
    private val scope = CoroutineScope(core.scope.coroutineContext + SupervisorJob(core.scope.coroutineContext[Job]))
    private val submitting = Mutex()
    private var unsaved = false

    /** What was submitted last, until the store shows it too. */
    private var echo: Session? = null
    private var stored: Session? = null
    private var newest: DocState<Session>? = null
    private var saving: Job? = null

    private val shown = MutableStateFlow(DocState<Session>())
    val state: StateFlow<DocState<Session>> = shown
    val session: Session? get() = shown.value.data

    /** All earlier workouts with each exercise of this one, by exercise key. */
    val history: StateFlow<Map<String, ExerciseProgress>> = shown
        .map { state -> state.data?.exercises.orEmpty().map { it.exerciseName.trim() }.distinctBy(::exerciseKey) }
        .distinctUntilChanged()
        .flatMapLatest { names ->
            if (names.isEmpty()) flowOf(emptyMap())
            else combine(names.map { name -> core.store.watch(WorkoutDocs.progress(name)).map { exerciseKey(name) to it.data } }) { found ->
                buildMap { for ((key, progress) in found) if (progress != null) put(key, progress) }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    init {
        scope.launch { core.store.watchById(id, WorkoutDocs::session).collect(::receive) }
    }

    fun previous(exercise: SessionExercise): List<SessionSet> = history.value[exerciseKey(exercise.exerciseName)]?.lastSets(session).orEmpty()

    private fun same(one: Session?, other: Session?) = one != null && other != null &&
        one.exercises == other.exercises && one.name == other.name && one.notes == other.notes &&
        one.pausedAt == other.pausedAt && one.pausedSeconds == other.pausedSeconds && one.completedAt == other.completedAt

    @Synchronized
    private fun receive(next: DocState<Session>) {
        newest = next
        val waiting = unsaved || echo?.let { !same(next.data, it) } == true
        // Between the temporary and the real id there can be a moment without an answer.
        if (waiting || (next.data == null && shown.value.data != null)) {
            shown.value = next.copy(data = shown.value.data)
            return
        }
        echo = null
        stored = next.data
        shown.value = next
    }

    /** Changes the workout. With [later] it waits for more, for fields that are being typed in. */
    @Synchronized
    fun edit(later: Boolean = false, change: (Session) -> Session): Boolean {
        val before = shown.value.data ?: return false
        val after = change(before)
        if (after == before) return false
        shown.value = shown.value.copy(data = after)
        unsaved = true
        saving?.cancel()
        saving = scope.launch {
            if (later) delay(TYPING_MS)
            flush()
        }
        return true
    }

    /** Puts what was changed in the outbox now. */
    suspend fun flush() = withContext(NonCancellable) {
        submitting.withLock {
            val (now, before) = takeUnsaved() ?: return@withLock
            core.store.submit(WorkoutChanges.save(now, before))
            scope.launch {
                delay(ECHO_MS)
                giveUpOn(now)
            }
        }
    }

    @Synchronized
    private fun takeUnsaved(): Pair<Session, Session?>? {
        val now = shown.value.data
        if (!unsaved || now == null) return null
        val before = stored
        unsaved = false
        stored = now
        if (same(now, before)) return null
        echo = now
        // A finished workout goes as a whole: the history of its exercises is made from it.
        return now to before.takeIf { now.isActive || before?.isActive == false }
    }

    /** The store shows something else than what was sent, for example because the server refused it. */
    @Synchronized
    private fun giveUpOn(sent: Session) {
        if (echo !== sent) return
        echo = null
        newest?.let(::receive)
    }

    fun close() = scope.cancel()

    // What the user does.

    fun toggleSet(exercise: Int, set: Int) {
        val item = session?.exercises?.getOrNull(exercise) ?: return
        val done = !(item.sets.getOrNull(set) ?: return).done
        val key = session?.keyOf(exercise) ?: return
        if (!edit { it.withDone(exercise, set, done, previous(item)) }) return
        if (done) afterSet(exercise, set) else if (timers.rest.isFor(id, key, set)) timers.rest.stop()
    }

    fun finishTimedSet(exercise: Int, set: Int, seconds: Int) {
        if (edit { it.withTimedSet(exercise, set, seconds) }) afterSet(exercise, set)
    }

    private fun afterSet(index: Int, set: Int) {
        val session = session ?: return
        val exercise = session.exercises.getOrNull(index) ?: return
        val next = exercise.nextOpenSet(set)
        if (next != null && exercise.rest > 0) {
            timers.rest.start(Rest(id, session.keyOf(index), exercise.exerciseName, set, next.setNumber, exercise.rest))
        } else if (timers.rest.isFor(id, session.keyOf(index))) timers.rest.stop()
    }

    fun removeSet(exercise: Int, set: Int) {
        val key = session?.takeIf { exercise in it.exercises.indices }?.keyOf(exercise) ?: return
        if (!edit { it.withSetRemoved(exercise, set) }) return
        val rest = timers.rest.state.value?.takeIf { timers.rest.isFor(id, key) } ?: return
        val left = session?.exercises?.getOrNull(exercise) ?: return
        val place = restSetAfterRemoval(rest.set, set, left.sets.size)
        val next = place?.let(left::nextOpenSet)
        if (next == null) timers.rest.stop() else timers.rest.move(place, next.setNumber)
    }

    fun removeExercise(index: Int) {
        val key = session?.takeIf { index in it.exercises.indices }?.keyOf(index) ?: return
        if (edit { it.removeExercise(index) } && timers.rest.isFor(id, key)) timers.rest.stop()
    }

    fun togglePause() = edit { if (it.pausedAt == null) it.paused() else it.resumed() }

    /** Ends the workout after [seconds] and saves what the summary says. */
    suspend fun finish(name: String, notes: String, seconds: Long) {
        timers.stopFor(id)
        edit {
            it.copy(name = name.ifBlank { it.name }, notes = notes.trim(), completedAt = it.endAfter(seconds), pausedAt = null)
        }
        flush()
    }

    suspend fun discard() {
        timers.stopFor(id)
        saving?.cancel()
        val name = session?.name
        synchronized(this) { unsaved = false }
        core.store.submit(WorkoutChanges.deleteSession(id, name))
    }

    /** The length of the workout now, in seconds. */
    fun elapsed(): Long = session?.activeSeconds() ?: 0

    private companion object {
        const val TYPING_MS = 600L
        const val ECHO_MS = 2_000L
    }
}
