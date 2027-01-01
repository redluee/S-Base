package nl.sbase.photos.upload

import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import nl.sbase.core.net.AppJson

@Serializable
enum class UploadState {
    Queued, Hashing, Uploading, Waiting, Done, Duplicate, Deleted, Unsupported, Error;

    val isOpen get() = this == Queued || this == Hashing || this == Uploading || this == Waiting
    /** The words of the web app: `photos.uploadState.*`. */
    val key get() = name.lowercase()
}

@Serializable
data class UploadItem(
    val id: String,
    /** Only sent for the user and server it was picked for. */
    val owner: String,
    /** A content address that may be read after a restart, or a copy of the app itself. */
    val source: String,
    val name: String,
    val size: Long,
    val modifiedAt: Long? = null,
    val eventId: String? = null,
    val state: UploadState = UploadState.Queued,
    val sha256: String? = null,
    val uploadId: String? = null,
    /** The app asked the server to finish, so a duplicate afterwards is this very upload. */
    val finishing: Boolean = false,
    val sent: Long = 0,
    /** A text key of the server, or the reason itself. */
    val error: String? = null,
)

/** What still has to be uploaded. It is written to the phone, so nothing is lost when the app stops. */
class UploadQueue(private val directory: File, private val scope: CoroutineScope) {
    constructor(context: Context, scope: CoroutineScope) : this(File(context.filesDir, "photo-uploads"), scope)

    private val index get() = File(directory, "queue.json")
    private val writing = Mutex()
    private val state = MutableStateFlow<List<UploadItem>>(emptyList())
    private val reading = scope.launch(Dispatchers.IO) { read() }
    val items: StateFlow<List<UploadItem>> = state

    private fun read() {
        val saved = runCatching { AppJson.decodeFromString<List<UploadItem>>(index.readText()) }.getOrDefault(emptyList())
            .map { if (it.state.isOpen) it.copy(state = UploadState.Queued) else it }
        state.update { now -> saved.filter { old -> now.none { it.id == old.id } } + now }
        val used = state.value.mapTo(HashSet()) { it.source }
        directory.listFiles()?.filter { it.name.startsWith(COPY) && it.path !in used && it.lastModified() < System.currentTimeMillis() - 86_400_000 }
            ?.forEach { it.delete() }
    }

    suspend fun ready() = reading.join()

    fun newCopy(): File = File(directory.apply { mkdirs() }, COPY + UUID.randomUUID())

    fun isCopy(source: String) = File(source).let { it.parentFile == directory && it.name.startsWith(COPY) }

    suspend fun add(items: List<UploadItem>) {
        ready()
        state.update { all ->
            val open = all.filter { it.state.isOpen }.mapTo(HashSet()) { Triple(it.owner, it.source, it.eventId) }
            all + items.filter { Triple(it.owner, it.source, it.eventId) !in open }
        }
        save()
    }

    /** [keep] is false for progress alone, which the server remembers better. */
    suspend fun change(id: String, keep: Boolean = true, edit: (UploadItem) -> UploadItem) {
        state.update { all -> all.map { if (it.id == id) edit(it) else it } }
        if (keep) save()
    }

    fun find(id: String) = state.value.firstOrNull { it.id == id }

    suspend fun remove(test: (UploadItem) -> Boolean) {
        ready()
        val gone = state.value.filter(test)
        state.update { all -> all.filterNot(test) }
        save()
        withContext(Dispatchers.IO) { gone.forEach { if (isCopy(it.source)) File(it.source).delete() } }
    }

    private suspend fun save() = withContext(Dispatchers.IO) {
        writing.withLock {
            directory.mkdirs()
            val next = File(directory, "queue.tmp")
            next.writeText(AppJson.encodeToString(state.value))
            next.renameTo(index)
        }
    }

    private companion object {
        const val COPY = "copy-"
    }
}
