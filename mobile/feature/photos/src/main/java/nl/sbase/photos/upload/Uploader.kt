package nl.sbase.photos.upload

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import nl.sbase.core.net.Api
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.long
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
internal data class Begun(val status: String, val uploadId: String? = null, val offset: Long = 0, val chunkBytes: Int = 8 * 1024 * 1024, val assetId: String? = null)

@Serializable
private data class Offset(val offset: Long)

/** The file is not what it was when it was picked, or can no longer be read. */
class UnreadableFile : IOException("app.photos.fileGone")

/** Reads the bytes of an item from [offset]. */
fun interface UploadSource {
    fun open(item: UploadItem, offset: Long): InputStream
}

/**
 * Sends one file with the resumable protocol of `/api/photos/uploads`: begin with the hash, send parts, finish.
 * The server knows how far an upload is, so it continues there after anything that broke it off.
 */
class Uploader(
    private val api: Api,
    private val queue: UploadQueue,
    private val source: UploadSource,
    /** The real id of an event that was made without a connection. */
    private val eventId: suspend (String) -> String = { it },
    private val pause: suspend (Int) -> Unit = { attempt -> delay(1_000L shl attempt) },
) {
    enum class Outcome { Finished, Later, Blocked }

    suspend fun send(id: String): Outcome {
        repeat(RESTARTS) {
            val item = queue.find(id) ?: return Outcome.Finished
            try {
                attempt(item)
                return Outcome.Finished
            } catch (error: CancellationException) {
                throw error
            } catch (error: ApiException) {
                when {
                    queue.find(id) == null -> return Outcome.Finished
                    // The moment is gone; the photo still deserves a place in the library.
                    error.key == "photos.eventNotFound" -> queue.change(id) { it.copy(eventId = null) }
                    // The upload is gone or the file arrived differently: begin again, from a fresh hash.
                    error.status == 404 || error.key == "photos.hashMismatch" ->
                        queue.change(id) { it.copy(uploadId = null, sha256 = null, finishing = false, sent = 0) }
                    error.isGate || error.status == 401 || error.key == ApiException.USER_CHANGED -> {
                        queue.change(id) { it.copy(state = UploadState.Waiting) }
                        return Outcome.Blocked
                    }
                    isTransient(error) -> {
                        queue.change(id) { it.copy(state = UploadState.Waiting) }
                        return Outcome.Later
                    }
                    else -> return fail(id, error.key)
                }
            } catch (_: IOException) {
                return fail(id, UnreadableFile().message!!)
            } catch (_: SecurityException) {
                return fail(id, UnreadableFile().message!!)
            }
        }
        return fail(id, "photos.hashMismatch")
    }

    private suspend fun fail(id: String, key: String): Outcome {
        queue.change(id) { it.copy(state = UploadState.Error, error = key) }
        return Outcome.Finished
    }

    private suspend fun attempt(first: UploadItem) {
        var item = first
        val event = item.eventId?.let { eventId(it) }
        if (event != null && nl.sbase.photos.PhotoChanges.isTemporary(event)) throw ApiException(ApiException.OFFLINE, 0)
        suspend fun update(edit: (UploadItem) -> UploadItem) {
            queue.change(item.id, edit = edit)
            item = queue.find(item.id) ?: throw ApiException("photos.uploadNotFound", 410)
        }
        if (item.sha256 == null) {
            update { it.copy(state = UploadState.Hashing, error = null) }
            val (hash, size) = hash(item)
            update { it.copy(sha256 = hash, size = size) }
        }
        val begun = stubborn {
            api.call<Begun>(
                "POST", "/photos/uploads",
                body(
                    "name" to item.name, "size" to item.size, "sha256" to item.sha256,
                    "modifiedAt" to (item.modifiedAt?.let { Instant.ofEpochMilli(it).toString() } ?: nl.sbase.core.net.Omit),
                    "eventId" to (event ?: nl.sbase.core.net.Omit), "manual" to true,
                ),
            )
        }
        when (begun.status) {
            "duplicate" -> return done(item, if (item.finishing) UploadState.Done else UploadState.Duplicate)
            "deleted" -> return done(item, UploadState.Deleted)
        }
        val uploadId = begun.uploadId ?: throw ApiException(ApiException.UNREACHABLE, 502)
        update { it.copy(uploadId = uploadId, state = UploadState.Uploading, sent = begun.offset) }
        var offset = begun.offset
        var conflicts = 0
        while (true) {
            offset = sendFrom(item, uploadId, offset, begun.chunkBytes)
            update { it.copy(finishing = true) }
            try {
                stubborn { api.request("POST", "/photos/uploads/$uploadId/finish", body(), readTimeoutSeconds = 180) }
                return done(item, UploadState.Done)
            } catch (error: ApiException) {
                offset = offsetOf(error).takeIf { error.key == "photos.uploadIncomplete" && ++conflicts <= CONFLICTS } ?: throw error
            }
        }
    }

    private suspend fun sendFrom(item: UploadItem, uploadId: String, start: Long, chunkBytes: Int): Long {
        var offset = start
        var conflicts = 0
        val buffer = ByteArray(chunkBytes.coerceIn(64 * 1024, 8 * 1024 * 1024))
        var stream = open(item, offset)
        try {
            while (offset < item.size) {
                val length = withContext(Dispatchers.IO) { stream.readFully(buffer, minOf(buffer.size.toLong(), item.size - offset).toInt()) }
                if (length <= 0) throw UnreadableFile()
                try {
                    val part = buffer.toRequestBody(binary, 0, length)
                    val at = offset
                    offset = stubborn {
                        val response = api.send("PUT", "/photos/uploads/$uploadId?offset=$at", part, readTimeoutSeconds = 120)
                        val text = try {
                            response.use { withContext(Dispatchers.IO) { it.body.string() } }
                        } catch (_: IOException) {
                            throw ApiException(ApiException.OFFLINE, 0)
                        }
                        AppJson.decodeFromString<Offset>(text).offset
                    }
                } catch (error: ApiException) {
                    offset = offsetOf(error).takeIf { error.key == "photos.wrongOffset" && ++conflicts <= CONFLICTS } ?: throw error
                    withContext(Dispatchers.IO) { stream.close() }
                    stream = open(item, offset)
                }
                coroutineContext.ensureActive()
                if (queue.find(item.id) == null) throw ApiException("photos.uploadNotFound", 410)
                queue.change(item.id, keep = false) { it.copy(sent = offset) }
            }
        } finally {
            runCatching { stream.close() }
        }
        return offset
    }

    private suspend fun open(item: UploadItem, offset: Long) = withContext(Dispatchers.IO) { source.open(item, offset) }

    private suspend fun hash(item: UploadItem): Pair<String, Long> = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(256 * 1024)
        var size = 0L
        source.open(item, 0).use { stream ->
            while (true) {
                val length = stream.read(buffer)
                if (length < 0) break
                digest.update(buffer, 0, length)
                size += length
                coroutineContext.ensureActive()
            }
        }
        if (size == 0L) throw UnreadableFile()
        digest.digest().joinToString("") { "%02x".format(it) } to size
    }

    private suspend fun done(item: UploadItem, state: UploadState) {
        queue.change(item.id) { it.copy(state = state, sent = it.size, error = null, uploadId = null) }
        if (queue.isCopy(item.source)) withContext(Dispatchers.IO) { File(item.source).delete() }
    }

    /** Tries again after a hiccup; a lost connection is left to the system, which knows when there is one again. */
    private suspend fun <T> stubborn(call: suspend () -> T): T {
        for (attempt in 0 until RETRIES) {
            try {
                return call()
            } catch (error: ApiException) {
                if (!isTransient(error) || error.neverSent) throw error
                pause(attempt)
            }
        }
        return call()
    }

    private fun offsetOf(error: ApiException): Long? = error.data?.long("offset")

    private companion object {
        const val RESTARTS = 3
        const val RETRIES = 3
        const val CONFLICTS = 5
        val binary = "application/octet-stream".toMediaType()

        fun isTransient(error: ApiException) =
            error.key != "photos.storageFull" && error.key != "photos.storageUnavailable" && (error.isOffline || error.status in setOf(408, 429) || error.status >= 500)

        fun InputStream.readFully(buffer: ByteArray, wanted: Int): Int {
            var total = 0
            while (total < wanted) {
                val length = read(buffer, total, wanted - total)
                if (length < 0) break
                total += length
            }
            return total
        }
    }
}
