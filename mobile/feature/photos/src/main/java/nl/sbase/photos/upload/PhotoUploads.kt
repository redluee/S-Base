package nl.sbase.photos.upload

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.sbase.core.app.Core
import nl.sbase.photos.PHOTOS

data class UploadSummary(val total: Int, val open: Int, val done: Int, val duplicates: Int, val failed: Int, val fraction: Float, val sent: Long = 0, val size: Long = 0) {
    val percent get() = (fraction * 100).toInt().coerceIn(0, 100)

    companion object {
        fun of(items: List<UploadItem>): UploadSummary {
            fun count(vararg states: UploadState) = items.count { it.state in states }
            val bytes = items.sumOf { maxOf(1, it.size) }
            val sent = items.sumOf { if (it.state.isOpen) it.sent.coerceIn(0, maxOf(1, it.size)) else maxOf(1, it.size) }
            return UploadSummary(
                items.size, items.count { it.state.isOpen }, count(UploadState.Done), count(UploadState.Duplicate, UploadState.Deleted),
                count(UploadState.Error, UploadState.Unsupported), if (bytes == 0L) 1f else (sent.toDouble() / bytes).toFloat(), sent, bytes,
            )
        }
    }
}

/** Uploading photos from this phone. One per app; everything else in this package is reached through it. */
class PhotoUploads private constructor(private val core: Core) {
    private val context: Context = core.context.applicationContext
    val queue = UploadQueue(context, core.scope)
    private val files = PhoneFiles(context, queue)
    private val sending = Mutex()

    /** What the current user picked; another user of this phone has an own list. */
    val items: Flow<List<UploadItem>> = combine(queue.items, core.session.credentials.map { }) { all, _ -> all.filter { it.owner == core.session.owner } }

    /**
     * Takes files from the photo picker, the file browser or the share sheet. It returns when they are safe: from then
     * on the upload survives a restart of the app or the phone. Gives how many could not be taken.
     */
    suspend fun take(uris: List<Uri>, eventId: String? = null, shared: Boolean = false): Int {
        val owner = core.session.owner ?: return uris.size
        var taken = 0
        for (part in uris.distinct().chunked(20)) {
            val found = part.mapNotNull { files.item(it, owner, eventId, shared) }
            taken += found.size
            queue.add(found)
            start()
        }
        return uris.distinct().size - taken
    }

    fun start() {
        runCatching { WorkManager.getInstance(context) }.getOrNull()?.enqueueUniqueWork(
            WORK, ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build(),
        )
    }

    /** Sends everything that is waiting. Gives true when something is left to try later. */
    suspend fun sendAll(onStep: suspend () -> Unit = {}): Boolean = sending.withLock {
        queue.ready()
        val owner = core.session.owner
        val uploader = Uploader(core.api, queue, files, eventId = { core.store.realKey(it).first() })
        val tried = HashSet<String>()
        var later = false
        while (true) {
            val item = queue.items.value.firstOrNull { it.owner == owner && it.state.isOpen && it.id !in tried } ?: break
            tried += item.id
            onStep()
            when (uploader.send(item.id)) {
                Uploader.Outcome.Finished -> queue.find(item.id)?.let { now ->
                    if (!now.state.isOpen && now.state != UploadState.Error) files.release(now)
                    if (now.state == UploadState.Done || now.state == UploadState.Duplicate) core.store.invalidate(PHOTOS)
                }
                Uploader.Outcome.Later -> {
                    later = true
                    // Without a connection the other files fail the same way.
                    if (!core.online.isOnline.value) break
                }
                Uploader.Outcome.Blocked -> return@withLock true
            }
        }
        later
    }

    fun retryFailed() = work {
        queue.items.value.filter { it.owner == core.session.owner && it.state == UploadState.Error }.forEach { item ->
            queue.change(item.id) { it.copy(state = UploadState.Queued, error = null) }
        }
        start()
    }

    fun cancel(id: String) = work { drop { it.id == id } }
    fun cancelAll() = work { drop { it.owner == core.session.owner && it.state.isOpen } }
    fun clearFinished() = work { drop { it.owner == core.session.owner && !it.state.isOpen } }

    private suspend fun drop(test: (UploadItem) -> Boolean) {
        val gone = queue.items.value.filter(test)
        queue.remove(test)
        for (item in gone) {
            files.release(item)
            if (item.state.isOpen && item.uploadId != null) runCatching { core.api.request("DELETE", "/photos/uploads/${item.uploadId}") }
        }
    }

    private fun work(action: suspend () -> Unit) {
        core.scope.launch { action() }
    }

    companion object {
        const val WORK = "photo-uploads"
        private var instance: PhotoUploads? = null

        @Synchronized
        fun of(core: Core): PhotoUploads = instance?.takeIf { it.core === core } ?: PhotoUploads(core).also { instance = it }
    }
}
