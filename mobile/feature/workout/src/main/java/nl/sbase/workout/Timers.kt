package nl.sbase.workout

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import nl.sbase.core.app.Core
import nl.sbase.core.net.AppJson

/** The pause after a set. [exercise] is its key within the workout, [next] the number of the set that follows. */
@Serializable
data class Rest(
    val sessionId: Long,
    val exercise: String,
    val name: String,
    val set: Int,
    val next: Int?,
    val total: Int,
    val endsAt: Long = System.currentTimeMillis() + total * 1000L,
) {
    fun left(now: Long = System.currentTimeMillis()) = max(0L, endsAt - now)
}

/** A set that is held for a time. Without [target] it only counts up. */
@Serializable
data class Hold(
    val sessionId: Long,
    val exercise: String,
    val name: String,
    val set: Int,
    val number: Int,
    val target: Int?,
    val perSide: Boolean = false,
    val side: Int = 1,
    val sidesDone: Int = 0,
    val gatheredMs: Long = 0,
    val runningSince: Long? = System.currentTimeMillis(),
    val rang: Boolean = false,
) {
    val isRunning get() = runningSince != null
    fun elapsed(now: Long = System.currentTimeMillis()) = gatheredMs + (runningSince?.let { max(0L, now - it) } ?: 0)
    fun endsAt(): Long? = if (target == null || runningSince == null || rang) null else runningSince + target * 1000L - gatheredMs

    fun paused(now: Long = System.currentTimeMillis()) = copy(gatheredMs = elapsed(now), runningSince = null)
    fun toggled(now: Long = System.currentTimeMillis()) = if (isRunning) paused(now) else copy(runningSince = now)
    fun reset() = copy(gatheredMs = 0, runningSince = null, rang = false)

    fun adjusted(seconds: Int, now: Long = System.currentTimeMillis()): Hold =
        if (target != null) copy(target = max(5, target + seconds), rang = rang && elapsed(now) >= max(5, target + seconds) * 1000L)
        else copy(gatheredMs = max(0L, elapsed(now) + seconds * 1000L), runningSince = runningSince?.let { now })

    fun onSide(next: Int, done: Int = sidesDone, now: Long = System.currentTimeMillis()) =
        copy(side = next, sidesDone = done, gatheredMs = 0, runningSince = now, rang = false)
}

/** What has to happen outside the process as well: wake the phone, make a sound. Replaced in tests. */
interface Ringer {
    fun wakeAt(kind: String, at: Long?)
    fun restOver(rest: Rest)
    fun holdOver(hold: Hold)
}

/**
 * The timers of a workout. They are times on the clock, stored on the phone: when the process ends they go on, and the
 * alarm of Android brings them back in time.
 */
class Timers internal constructor(
    private val store: SharedPreferences,
    private val scope: CoroutineScope,
    private val ringer: Ringer,
    /** The real id of a workout, when it has one by now. */
    private val current: (Long) -> Long = { it },
) {
    val rest = RestTimer()
    val hold = HoldTimer()

    fun same(one: Long, other: Long) = current(one) == current(other)

    fun stopFor(sessionId: Long) {
        if (rest.state.value?.let { same(it.sessionId, sessionId) } == true) rest.stop()
        if (hold.state.value?.let { same(it.sessionId, sessionId) } == true) hold.set(null)
    }

    /** Called by the alarm and after a start: rings for what is over by now. */
    fun check() {
        rest.ringWhenDue()
        hold.ringWhenDue()
    }

    private fun <T> read(name: String, serializer: kotlinx.serialization.KSerializer<T>): T? =
        store.getString(name, null)?.let { runCatching { AppJson.decodeFromString(serializer, it) }.getOrNull() }

    private fun <T : Any> write(name: String, serializer: kotlinx.serialization.KSerializer<T>, value: T?) = store.edit {
        if (value == null) remove(name) else putString(name, AppJson.encodeToString(serializer, value))
    }

    inner class RestTimer {
        private val now = MutableStateFlow(read("rest", Rest.serializer()))
        private val ended = MutableSharedFlow<Rest>(extraBufferCapacity = 1)
        private var waiting: Job? = null

        val state: StateFlow<Rest?> = now

        /** A rest that just ended by itself. */
        val over: SharedFlow<Rest> = ended

        init {
            if (now.value != null) schedule()
        }

        fun isFor(sessionId: Long, exercise: String, set: Int? = null) =
            now.value?.let { same(it.sessionId, sessionId) && it.exercise == exercise && (set == null || it.set == set) } == true

        fun start(rest: Rest) = set(rest)
        fun stop() = set(null)

        fun move(set: Int, next: Int) {
            now.value?.let { set(it.copy(set = set, next = next)) }
        }

        fun adjust(seconds: Int) {
            val rest = now.value ?: return
            val next = rest.copy(endsAt = rest.endsAt + seconds * 1000L, total = max(1, rest.total + seconds))
            set(next.takeIf { it.left() > 0 })
        }

        @Synchronized
        private fun set(rest: Rest?) {
            now.value = rest
            write("rest", Rest.serializer(), rest)
            schedule()
        }

        private fun schedule() {
            waiting?.cancel()
            val rest = now.value
            ringer.wakeAt("rest", rest?.endsAt)
            if (rest != null) waiting = scope.launch {
                delay(rest.left())
                ringWhenDue()
            }
        }

        @Synchronized
        fun ringWhenDue() {
            val rest = now.value ?: return
            if (rest.left() > 0) return
            val late = System.currentTimeMillis() - rest.endsAt
            set(null)
            ended.tryEmit(rest)
            if (late < TOO_LATE_MS) ringer.restOver(rest)
        }
    }

    inner class HoldTimer {
        private val now = MutableStateFlow(read("hold", Hold.serializer()))
        private var waiting: Job? = null

        val state: StateFlow<Hold?> = now

        init {
            if (now.value != null) schedule()
        }

        @Synchronized
        fun set(hold: Hold?) {
            now.value = hold
            write("hold", Hold.serializer(), hold)
            schedule()
        }

        fun change(block: (Hold) -> Hold) {
            now.value?.let { set(block(it)) }
        }

        private fun schedule() {
            waiting?.cancel()
            val end = now.value?.endsAt()
            ringer.wakeAt("hold", end)
            if (end != null) waiting = scope.launch {
                delay(max(0L, end - System.currentTimeMillis()))
                ringWhenDue()
            }
        }

        @Synchronized
        fun ringWhenDue() {
            val hold = now.value ?: return
            val end = hold.endsAt() ?: return
            val late = System.currentTimeMillis() - end
            if (late < 0) return
            set(hold.copy(rang = true))
            if (late < TOO_LATE_MS) ringer.holdOver(hold)
        }
    }

    companion object {
        /** Later than this nobody is waiting for the sound any more. */
        private const val TOO_LATE_MS = 20_000L

        internal fun of(core: Core, ringer: Ringer) =
            Timers(core.context.getSharedPreferences("workout-timers", Context.MODE_PRIVATE), core.scope, ringer, core.store::currentId)
    }
}
