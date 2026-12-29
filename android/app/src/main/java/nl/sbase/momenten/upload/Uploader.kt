package nl.sbase.momenten.upload

import kotlinx.coroutines.delay
import nl.sbase.momenten.net.ApiException
import nl.sbase.momenten.net.PhotosApi
import nl.sbase.momenten.net.StartRequest
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

const val CHUNK_BYTES = 8 * 1024 * 1024

data class Digest(val sha256: String, val size: Long)

/** Hashes a stream of any size with a small buffer. */
fun sha256(input: InputStream, onRead: () -> Unit = {}): Digest {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(256 * 1024)
    var size = 0L
    while (true) {
        onRead()
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
        size += read
    }
    return Digest(digest.digest().joinToString("") { "%02x".format(it) }, size)
}

sealed interface Outcome {
    data object Created : Outcome
    data object Duplicate : Outcome
    data object Deleted : Outcome
}

/** The file on the phone is not the one that was hashed (gone, shortened or edited). */
class FileChanged : IOException("changed")

/** Thrown when the current network or power state no longer allows uploading this file. */
class Paused : IOException("paused")

/** Sends one file: start or resume, chunks from the offset the server has, finish. */
class Uploader(
    private val api: PhotosApi,
    private val retries: Int = 4,
    private val backoff: suspend (attempt: Int) -> Unit = { delay(1000L shl it) },
    private val maxChunk: Int = CHUNK_BYTES,
) {
    private var buffer = ByteArray(0)

    suspend fun upload(
        request: StartRequest,
        open: (offset: Long) -> InputStream,
        allowed: () -> Boolean = { true },
        onProgress: (sent: Long, total: Long) -> Unit = { _, _ -> },
    ): Outcome {
        var restarted = false
        while (true) {
            try {
                return attempt(request, open, allowed, onProgress)
            } catch (e: ApiException.Http) {
                // The server forgot the unfinished upload (stale after 7 days): begin once more.
                if (e.code != 404 || restarted) throw e
                restarted = true
            }
        }
    }

    private suspend fun attempt(
        request: StartRequest,
        open: (Long) -> InputStream,
        allowed: () -> Boolean,
        onProgress: (Long, Long) -> Unit,
    ): Outcome {
        val start = retrying { api.start(request) }
        when (start.status) {
            "duplicate" -> return Outcome.Duplicate
            "deleted" -> return Outcome.Deleted
        }
        val id = start.uploadId ?: throw ApiException.Http(502, null)
        val chunk = if (start.chunkBytes in 1..maxChunk) start.chunkBytes else maxChunk
        if (buffer.size < chunk) buffer = ByteArray(chunk)
        var offset = start.offset.coerceIn(0, request.size)
        var input: InputStream? = null
        var position = -1L
        var conflicts = 0
        try {
            while (offset < request.size) {
                if (!allowed()) throw Paused()
                if (input == null || position != offset) {
                    input?.close()
                    input = open(offset)
                    position = offset
                }
                val length = minOf(chunk.toLong(), request.size - offset).toInt()
                if (readFully(input, buffer, length) != length) throw FileChanged()
                position += length
                onProgress(offset, request.size)
                offset = try {
                    retrying { api.putChunk(id, offset, buffer, length) }
                } catch (e: ApiException.Http) {
                    val server = e.offset
                    if (e.code != 409 || server == null || ++conflicts > 5) throw e
                    server.coerceIn(0, request.size)
                }
                onProgress(offset, request.size)
            }
        } finally {
            input?.close()
        }
        val done = try {
            retrying { api.finish(id) }
        } catch (e: ApiException.Http) {
            // A hash mismatch drops the upload on the server; the file has to be read again.
            if (e.code == 409) throw FileChanged()
            throw e
        }
        return if (done.status == "duplicate") Outcome.Duplicate else Outcome.Created
    }

    suspend fun <T> retrying(block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: IOException) {
                if (attempt >= retries || !transient(e)) throw e
                backoff(attempt++)
            }
        }
    }

    private fun transient(e: IOException): Boolean = when (e) {
        is ApiException.Http -> e.code == 408 || e.code == 429 || e.code == 500 || e.code == 502 ||
            e.code == 504 || (e.code == 503 && e.key != STORAGE_UNAVAILABLE)
        is ApiException, is FileNotFoundException -> false
        else -> true
    }

    private fun readFully(input: InputStream, into: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val read = input.read(into, total, length - total)
            if (read < 0) break
            total += read
        }
        return total
    }

    companion object {
        const val STORAGE_UNAVAILABLE = "photos.storageUnavailable"
    }
}
