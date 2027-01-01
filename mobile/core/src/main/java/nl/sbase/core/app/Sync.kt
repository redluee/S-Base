package nl.sbase.core.app

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import nl.sbase.core.net.Gate
import nl.sbase.core.net.Session
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Outbox
import nl.sbase.core.store.Store

/** Decides when unsent changes go out: at once when possible, and through WorkManager when the app is gone. */
class Sync(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: Store,
    private val outbox: Outbox,
    private val session: Session,
    private val online: Online,
    /** What the app needs to be useful without a connection. */
    private val prefetch: () -> List<Doc<*>>,
    /** What follows from that, once it is there. */
    private val prefetchDetails: suspend () -> List<Doc<*>> = { emptyList() },
) {
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val busy = MutableStateFlow(false)
    private var retry: Job? = null
    private var failures = 0
    val isSending: StateFlow<Boolean> = busy

    fun start() {
        store.onSubmit = ::now
        scope.launch {
            for (signal in wake) {
                busy.value = true
                val result = try {
                    outbox.flush()
                } finally {
                    busy.value = false
                }
                retry?.cancel()
                if (result == Outbox.Result.Later) {
                    failures++
                    later(context)
                    retry = scope.launch {
                        delay((2_000L shl failures.coerceAtMost(6)).coerceAtMost(120_000))
                        wake.trySend(Unit)
                    }
                } else {
                    failures = 0
                }
            }
        }
        combine(online.isOnline, session.gate) { connected, gate -> connected && gate == Gate.Open }
            .filter { it }
            .onEach {
                now()
                store.refreshWatched()
            }
            .launchIn(scope)
    }

    fun now() {
        if (!online.isOnline.value) later(context)
        wake.trySend(Unit)
    }

    /** The app came to the front. */
    fun resumed() {
        now()
        store.refreshWatched()
        every(context)
    }

    /** The app leaves the front: what is unsent goes out even when the process ends. */
    fun paused() {
        if (store.pending.value.any { !it.isRefused }) later(context)
    }

    /** Sends what is waiting and brings the stored data up to date. */
    suspend fun run(everything: Boolean): Outbox.Result {
        val result = outbox.flush()
        if (everything && result == Outbox.Result.Done) {
            store.refreshStored(prefetch())
            val details = prefetchDetails()
            if (details.isNotEmpty()) store.refreshStored(details)
        }
        return result
    }

    companion object {
        private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun later(context: Context) {
            val request = OneTimeWorkRequestBuilder<SendWorker>()
                .setConstraints(connected)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork("send", ExistingWorkPolicy.KEEP, request)
            }
        }

        private fun every(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(6, TimeUnit.HOURS).setConstraints(connected).build()
            runCatching {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}

class SendWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val core = applicationContext.core
        core.ready()
        return when (core.sync.run(everything = false)) {
            Outbox.Result.Done -> Result.success()
            Outbox.Result.Later -> Result.retry()
            Outbox.Result.Blocked -> Result.success().also { core.onBlocked() }
        }
    }
}

class RefreshWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val core = applicationContext.core
        core.ready()
        core.sync.run(everything = true)
        return Result.success()
    }
}
