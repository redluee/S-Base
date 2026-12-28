package nl.sbase.momenten.upload

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import nl.sbase.momenten.core.MediaTypes
import nl.sbase.momenten.data.UploadEntity
import nl.sbase.momenten.data.UploadState
import nl.sbase.momenten.net.ApiException
import nl.sbase.momenten.net.PhotosApi
import nl.sbase.momenten.net.StartRequest
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.time.Instant

interface UploadStore {
    suspend fun queue(includeVideos: Boolean, limit: Int): List<UploadEntity>
    suspend fun save(item: UploadEntity)
    suspend fun remove(mediaId: Long)
}

fun interface FileSource {
    fun open(item: UploadEntity, offset: Long): InputStream
}

enum class StopReason { NETWORK, SERVER, AUTH, ACCESS, INSECURE, STORAGE_FULL, STORAGE_UNAVAILABLE, PERMISSION, PAUSED }

private val SERVER_DOWN = setOf(429, 502, 503, 504)

private fun storageReason(e: ApiException.Http): StopReason? = when {
    e.code == 507 -> StopReason.STORAGE_FULL
    e.code == 503 && e.key == Uploader.STORAGE_UNAVAILABLE -> StopReason.STORAGE_UNAVAILABLE
    else -> null
}

/** Problems with the server or its disk end the run; anything else is a refusal of one file. */
fun endsRun(e: ApiException.Http): Boolean = storageReason(e) != null || e.code in SERVER_DOWN

/** Runs [block] and names what ended it, or null when it ran to the end. */
suspend fun stoppedBy(block: suspend () -> Unit): StopReason? = try {
    block()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: ApiException.Unauthorized) {
    StopReason.AUTH
} catch (e: ApiException.AccessLogin) {
    StopReason.ACCESS
} catch (e: ApiException.Insecure) {
    StopReason.INSECURE
} catch (e: ApiException.Http) {
    storageReason(e) ?: StopReason.SERVER
} catch (e: Paused) {
    StopReason.PAUSED
} catch (e: SecurityException) {
    StopReason.PERMISSION
} catch (e: IOException) {
    StopReason.NETWORK
}

data class RunResult(val uploaded: Int, val failed: Int, val stopped: StopReason?)

data class Progress(
    val done: Int,
    val total: Int,
    val name: String = "",
    val uri: String = "",
    val sent: Long = 0,
    val size: Long = 0,
)

/** Works through the queue, newest first: hash, ask the server what it has, send the rest. */
class BackupEngine(
    private val api: PhotosApi,
    private val store: UploadStore,
    private val files: FileSource,
    private val folders: Map<Long, String>,
    private val uploader: Uploader = Uploader(api),
    private val includeVideos: () -> Boolean = { true },
    private val allowed: (video: Boolean) -> Boolean = { true },
    private val onProgress: (done: Int, total: Int, item: UploadEntity, sent: Long) -> Unit = { _, _, _, _ -> },
    private val now: () -> Long = System::currentTimeMillis,
    private val batchSize: Int = 25,
    /** Runs before each file, so hand-picked files do not wait for a long backup. */
    private val between: suspend () -> Unit = {},
) {
    private var uploaded = 0
    private var failed = 0
    private var handled = 0

    suspend fun run(total: Int): RunResult {
        uploaded = 0
        failed = 0
        handled = 0
        val stopped = stoppedBy {
            between()
            drain(total)
        }
        return RunResult(uploaded, failed, stopped)
    }

    private suspend fun drain(total: Int) {
        while (true) {
            val videos = includeVideos()
            val batch = store.queue(videos, batchSize)
            if (batch.isEmpty()) return
            val allowedItems = batch.filter { allowed(it.video) }
            if (allowedItems.isEmpty()) throw Paused()
            val hashed = allowedItems.mapNotNull { hash(it, total) }
            if (hashed.isEmpty()) continue
            val known = uploader.retrying { api.check(hashed.map { it.sha256!! }.distinct()) }
            for (item in hashed) {
                currentCoroutineContext().ensureActive()
                between()
                if (item.sha256 in known) finish(item, UploadState.DUPLICATE) else send(item, total)
            }
        }
    }

    private suspend fun hash(item: UploadEntity, total: Int): UploadEntity? {
        if (item.sha256 != null) return item
        val context = currentCoroutineContext()
        context.ensureActive()
        report(item, total, 0)
        return try {
            val digest = files.open(item, 0).use { input -> sha256(input) { context.ensureActive() } }
            item.copy(sha256 = digest.sha256, hashedSize = digest.size).also { store.save(it) }
        } catch (e: FileNotFoundException) {
            vanished(item)
            null
        } catch (e: IOException) {
            fail(item, "file")
            null
        }
    }

    private suspend fun send(item: UploadEntity, total: Int) {
        if (!allowed(item.video)) throw Paused()
        val request = StartRequest(
            name = MediaTypes.uploadName(item.name, item.mime),
            size = item.hashedSize,
            sha256 = item.sha256,
            modifiedAt = item.dateModified.takeIf { it > 0 }?.let { Instant.ofEpochSecond(it).toString() },
            folder = folders[item.bucketId],
        )
        try {
            val outcome = uploader.upload(
                request,
                open = { files.open(item, it) },
                allowed = { allowed(item.video) },
                onProgress = { sent, _ -> report(item, total, sent) },
            )
            when (outcome) {
                Outcome.Created -> {
                    uploaded++
                    finish(item, UploadState.DONE)
                }
                Outcome.Duplicate -> finish(item, UploadState.DUPLICATE)
                Outcome.Deleted -> finish(item, UploadState.DELETED_ON_SERVER)
            }
        } catch (e: FileNotFoundException) {
            vanished(item)
        } catch (e: FileChanged) {
            // Forget the hash so the next attempt reads the file again.
            fail(item.copy(sha256 = null), "changed")
        } catch (e: ApiException.Http) {
            // Problems with the server or its disk end the run; a refusal of this file only skips the file.
            if (endsRun(e)) throw e
            fail(item, e.key ?: "http${e.code}")
        }
    }

    private suspend fun finish(item: UploadEntity, state: UploadState) {
        handled++
        store.save(item.copy(state = state, error = null, attempts = 0, doneAt = now()))
    }

    private suspend fun fail(item: UploadEntity, error: String) {
        handled++
        failed++
        store.save(item.copy(state = UploadState.FAILED, error = error, attempts = item.attempts + 1))
    }

    private suspend fun vanished(item: UploadEntity) {
        handled++
        store.remove(item.mediaId)
    }

    private fun report(item: UploadEntity, total: Int, sent: Long) {
        onProgress(handled, maxOf(total, handled + 1), item, sent)
    }
}
