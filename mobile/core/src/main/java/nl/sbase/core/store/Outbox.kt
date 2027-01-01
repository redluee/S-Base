package nl.sbase.core.store

import android.util.Log
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import nl.sbase.core.net.Api
import nl.sbase.core.net.ApiException

/** Sends unsent changes: in order within a module, modules next to each other. */
class Outbox(private val api: Api, private val store: Store) {
    enum class Result { Done, Later, Blocked }

    private val flushing = Mutex()

    /** Sends until nothing is left or the server cannot be reached. */
    suspend fun flush(): Result = flushing.withLock {
        var worst = Result.Done
        while (true) {
            val modules = store.modulesWithWork()
            if (modules.isEmpty()) return worst
            val results = coroutineScope { modules.map { async { flush(it) } }.awaitAll() }
            worst = results.maxOf { it }
            if (worst != Result.Done) return worst
        }
        @Suppress("UNREACHABLE_CODE") worst
    }

    private suspend fun flush(module: String): Result {
        var sent = false
        try {
            while (true) {
                val item = store.takeNext(module) ?: return Result.Done
                when (val result = deliver(item)) {
                    null -> sent = true
                    else -> return result
                }
            }
        } finally {
            if (sent) store.refreshWatched(module)
        }
    }

    /** Null when the change is dealt with: accepted, or refused for good. */
    private suspend fun deliver(item: Pending): Result? {
        val answer = try {
            request(item.change)
        } catch (error: ApiException) {
            return withContext(NonCancellable) { failed(item, error) }
        } catch (error: CancellationException) {
            withContext(NonCancellable) { store.putBack(item, attempted = true) }
            throw error
        } catch (error: Exception) {
            Log.e("Outbox", "Could not send ${item.change.kind}", error)
            withContext(NonCancellable) { store.refuse(item, ApiException("common.serverError", 400)) }
            return null
        }
        withContext(NonCancellable) {
            store.settle(item, answer)
            item.change.file?.let { keepForViewing(it) }
        }
        return null
    }

    private suspend fun failed(item: Pending, error: ApiException): Result? {
        val change = item.change
        val settled = error.key in change.settledBy || (change.method == "DELETE" && error.status == 404)
        return when {
            settled -> null.also { store.settle(item, JsonNull) }
            error.isGate || error.key == ApiException.USER_CHANGED -> Result.Blocked.also { store.putBack(item, attempted = false) }
            error.status == 500 && item.row.attempts >= MAX_SERVER_ERRORS -> null.also { store.refuse(item, error) }
            error.mayPassLater -> Result.Later.also { store.putBack(item, attempted = !error.neverSent) }
            else -> null.also { store.refuse(item, error) }
        }
    }

    private suspend fun request(change: Change): JsonElement {
        // The server remembers this key, so a change whose answer got lost is not carried out twice.
        val headers = mapOf("Idempotency-Key" to change.key)
        val file = change.file ?: return api.request(change.method, change.path, change.body, headers, 60)
        val source = File(store.uploads, file.token)
        if (!source.isFile) throw ApiException("app.fileGone", 400)
        return api.upload(change.path, source, file.name, file.mime, file.field, file.fields, headers)
    }

    /** The phone already has the picture; it stays a while so it does not have to be downloaded at once. */
    private fun keepForViewing(file: LocalFile) {
        File(store.uploads, file.token).setLastModified(System.currentTimeMillis())
    }

    private companion object {
        const val MAX_SERVER_ERRORS = 6
    }
}
