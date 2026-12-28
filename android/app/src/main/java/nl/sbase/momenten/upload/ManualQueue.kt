package nl.sbase.momenten.upload

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import nl.sbase.momenten.core.MediaTypes
import nl.sbase.momenten.data.ManualEntity
import nl.sbase.momenten.data.ManualState
import nl.sbase.momenten.net.ApiException
import nl.sbase.momenten.net.StartRequest
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.time.Instant

interface ManualStore {
    suspend fun pending(): List<ManualEntity>
    suspend fun save(item: ManualEntity)

    /** Remember that this MediaStore item is on the server, so backup and picker know it. */
    suspend fun markSafe(mediaId: Long, sha256: String, size: Long, at: Long)
}

interface ManualFiles {
    fun open(item: ManualEntity, offset: Long): InputStream

    /** Removes the app's own copy of a shared file. Never touches the phone's media. */
    fun discard(item: ManualEntity)
}

/**
 * Uploads what the owner picked or shared. The server is always asked with `manual: true` and its answer counts:
 * /uploads/check also reports deleted files, and picking one by hand means it should come back.
 * The same content is sent at most once per run, and the server answers "duplicate" for anything it still has.
 */
class ManualQueue(
    private val store: ManualStore,
    private val files: ManualFiles,
    private val uploader: Uploader,
    private val allowed: (ManualEntity) -> Boolean,
    private val onProgress: (item: ManualEntity, sent: Long) -> Unit = { _, _ -> },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val sentHashes = HashSet<String>()
    private val waiting = HashSet<String>()

    suspend fun drain() {
        while (true) {
            currentCoroutineContext().ensureActive()
            val item = store.pending().firstOrNull { it.key !in waiting && allowed(it) } ?: return
            send(item)
        }
    }

    private suspend fun send(queued: ManualEntity) {
        var item = queued
        onProgress(item, 0)
        try {
            if (item.sha256 == null) {
                val context = currentCoroutineContext()
                val digest = files.open(item, 0).use { input -> sha256(input) { context.ensureActive() } }
                item = item.copy(sha256 = digest.sha256, hashedSize = digest.size)
                store.save(item)
            }
            val hash = item.sha256!!
            if (hash in sentHashes) return succeed(item, ManualState.EXISTED)
            val request = StartRequest(
                name = MediaTypes.uploadName(item.name, item.mime),
                size = item.hashedSize,
                sha256 = hash,
                modifiedAt = item.dateModified.takeIf { it > 0 }?.let { Instant.ofEpochSecond(it).toString() },
                folder = item.folder,
                manual = true,
            )
            val context = currentCoroutineContext()
            val outcome = uploader.upload(
                request,
                open = { files.open(item, it) },
                allowed = { allowed(item) },
                onProgress = { done, _ ->
                    context.ensureActive()
                    onProgress(item, done)
                },
            )
            when (outcome) {
                Outcome.Created -> succeed(item, ManualState.SENT)
                Outcome.Duplicate -> succeed(item, ManualState.EXISTED)
                Outcome.Deleted -> fail(item, "deleted")
            }
        } catch (e: Paused) {
            waiting += item.key
        } catch (e: FileNotFoundException) {
            fail(item, "file")
        } catch (e: FileChanged) {
            fail(item.copy(sha256 = null), "changed")
        } catch (e: ApiException.Http) {
            if (endsRun(e)) throw e
            fail(item, e.key ?: "http${e.code}")
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            // Reading the file failed, or the network: only the latter is worth stopping for.
            if (item.sha256 == null) fail(item, "file") else throw e
        }
    }

    private suspend fun succeed(item: ManualEntity, state: ManualState) {
        val hash = item.sha256!!
        sentHashes += hash
        store.save(item.copy(state = state, error = null))
        item.mediaId?.let { store.markSafe(it, hash, item.hashedSize, now()) }
        files.discard(item)
    }

    private suspend fun fail(item: ManualEntity, error: String) {
        store.save(item.copy(state = ManualState.FAILED, error = error))
    }
}
