package nl.sbase.finance

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.app.Core
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t

@Immutable
sealed interface ImportStage {
    data object Idle : ImportStage
    data class Checking(val name: String) : ImportStage
    /** Picked without a connection. The server has to read the file, so it waits here. */
    data class Waiting(val name: String) : ImportStage
    data class Failed(val name: String, val message: String, val isCsv: Boolean) : ImportStage
    data class Ready(
        val name: String,
        val preview: ImportPreview,
        val choices: Map<String, ImportChoice>,
        val isCsv: Boolean,
        val message: String? = null,
        val checking: Boolean = false,
    ) : ImportStage
    data class Saving(val name: String) : ImportStage
    data class Done(val name: String, val count: Int, val result: ImportResult) : ImportStage
}

/**
 * One import of a bank statement: pick, check by the server, choose, import. Lives apart from the screen, so leaving it
 * does not stop anything. A file picked offline is kept in the app and checked once there is a connection.
 */
class ImportSession(private val core: Core, private val ledger: Ledger) {
    private val current = MutableStateFlow<ImportStage>(ImportStage.Idle)
    val stage: StateFlow<ImportStage> = current
    val ascending = MutableStateFlow(false)
    /** Closing balances that someone typed for accounts without balances in the file. */
    val anchors = MutableStateFlow<Map<String, String>>(emptyMap())
    private var confirmed: JsonObject? = null
    private var statement: Statement? = null
    private var requestKey = ""
    private var job: Job? = null

    private val folder get() = File(core.context.filesDir, "finance-import").apply { mkdirs() }
    private val notes get() = core.context.getSharedPreferences("finance_import", Context.MODE_PRIVATE)

    fun pick(uri: Uri) = start {
        val (name, mime, bytes) = withContext(Dispatchers.IO) {
            val resolver = core.context.contentResolver
            val name = core.files.nameOf(uri) ?: t("finance.import.file")
            current.value = ImportStage.Checking(name)
            // One byte over the limit is enough to know that it is too large; a ZIP is smaller than what is in it.
            val bytes = try {
                resolver.openInputStream(uri)!!.use { input -> input.readNBytesCompat(IMPORT_MAX_BYTES + 1) }
            } catch (_: Exception) {
                throw ApiException("app.fileUnreadable", 400)
            }
            Triple(name, resolver.getType(uri).orEmpty(), bytes)
        }
        load(withContext(Dispatchers.Default) { readStatement(name, mime, bytes) })
    }

    suspend fun load(read: Statement) {
        statement = read
        ascending.value = false
        anchors.value = emptyMap()
        confirmed = null
        keep(read)
        check(keepPreview = false)
    }

    /** Goes on with a file that was picked without a connection. */
    fun resume() {
        if (current.value is ImportStage.Waiting && statement != null) {
            start { check(keepPreview = false) }
        } else if (current.value == ImportStage.Idle && statement == null) {
            val name = notes.getString(core.session.owner.orEmpty(), null) ?: return
            start {
                val content = withContext(Dispatchers.IO) { runCatching { kept().readText() }.getOrNull() } ?: return@start forget()
                load(Statement(name, content))
            }
        }
    }

    fun setAscending(value: Boolean) {
        ascending.value = value
        start { check(keepPreview = false) }
    }

    fun recheck() = start { check(keepPreview = true) }

    fun choose(sourceKey: String, choice: ImportChoice) = current.update {
        if (it is ImportStage.Ready) it.copy(choices = it.choices + (sourceKey to choice), message = null) else it
    }

    fun reset() {
        job?.cancel()
        job = null
        statement = null
        confirmed = null
        anchors.value = emptyMap()
        ascending.value = false
        current.value = ImportStage.Idle
        core.scope.launch(Dispatchers.IO) { forget() }
    }

    private fun start(block: suspend () -> Unit) {
        job?.cancel()
        job = core.scope.launch {
            try {
                block()
            } catch (error: ApiException) {
                current.value = ImportStage.Failed(nameNow(), error.userMessage(), statement?.let { importFormat(it.content) == FORMAT_CSV } == true)
            } catch (error: IllegalArgumentException) {
                current.value = ImportStage.Failed(nameNow(), t("common.serverError"), false)
            }
        }
    }

    private fun nameNow() = statement?.name ?: (current.value as? ImportStage.Checking)?.name.orEmpty()

    private fun request(file: Statement, entered: JsonObject, selections: Any? = nl.sbase.core.net.Omit) = body(
        "content" to file.content,
        "order" to if (ascending.value) "ascending" else "descending",
        "anchors" to entered,
        "selections" to selections,
    )

    private suspend fun check(keepPreview: Boolean) {
        val file = statement ?: return
        val before = current.value as? ImportStage.Ready
        current.value = if (keepPreview && before != null) before.copy(checking = true, message = null) else ImportStage.Checking(file.name)
        try {
            val entered = JsonObject(
                anchors.value.filterValues { it.isNotBlank() }.mapValues { (_, text) ->
                    kotlinx.serialization.json.JsonPrimitive(Money.parse(text) ?: throw ApiException("finance.invalidMoney", 400))
                },
            )
            val preview = core.api.call<ImportPreview>("POST", "/finance/import/preview", request(file, entered), readTimeoutSeconds = TIMEOUT)
            val data = latestData()
            confirmed = entered
            requestKey = UUID.randomUUID().toString()
            current.value = ImportStage.Ready(
                file.name, preview,
                initialChoices(preview.sources, data) { t("finance.import.defaultName", "suffix" to it.label) },
                preview.format == FORMAT_CSV,
            )
            forget()
        } catch (error: ApiException) {
            when {
                error.isOffline || error.isGate -> current.value = ImportStage.Waiting(file.name)
                keepPreview && before != null -> current.value = before.copy(checking = false, message = error.userMessage())
                else -> throw error
            }
        }
    }

    /** The comparison with balances that are already there must not be made with old data. */
    private suspend fun latestData(): FinanceData {
        core.store.refresh(FinanceDocs.data)?.let { throw it }
        return core.store.peek(FinanceDocs.data) ?: FinanceData()
    }

    /** Sends the import. A lost answer is safe: the server knows [requestKey] and does not import twice. */
    fun save(onDone: (Int) -> Unit = {}) {
        val ready = current.value as? ImportStage.Ready ?: return
        val file = statement ?: return
        start {
            val data = core.store.peek(FinanceDocs.data) ?: FinanceData()
            val review = withContext(Dispatchers.Default) { reviewImport(ready.preview.sources, ready.choices, data) }
            if (!review.isReady) return@start
            current.value = ImportStage.Saving(file.name)
            try {
                val answer = core.api.request(
                    "POST", "/finance/import", request(file, confirmed ?: JsonObject(emptyMap()), review.selections),
                    mapOf("Idempotency-Key" to requestKey), TIMEOUT,
                )
                statement = null
                current.value = ImportStage.Done(file.name, review.count, core.api.decode<ImportResult>(answer))
                onDone(review.count)
                refreshAll(core, ledger)
            } catch (error: ApiException) {
                if (!error.mayPassLater) requestKey = UUID.randomUUID().toString()
                current.value = ready.copy(message = if (error.isOffline) t("finance.import.offlineSave") else error.userMessage())
            }
        }
    }

    private fun kept() = File(folder, UUID.nameUUIDFromBytes(core.session.owner.orEmpty().toByteArray()).toString())

    private suspend fun keep(file: Statement) = withContext(Dispatchers.IO) {
        kept().writeText(file.content)
        notes.edit().putString(core.session.owner.orEmpty(), file.name).apply()
    }

    private fun forget() {
        kept().delete()
        notes.edit().remove(core.session.owner.orEmpty()).apply()
    }

    private companion object {
        const val TIMEOUT = 130
    }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (out.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (read < 0) break
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

/** After something that changes everything: an import or a wipe. */
suspend fun refreshAll(core: Core, ledger: Ledger) {
    core.store.invalidate("finance")
    core.store.invalidate(LEDGER)
    core.store.refresh(FinanceDocs.data)
    core.store.refresh(FinanceDocs.subscriptions)
    ledger.sync(force = true)
}
