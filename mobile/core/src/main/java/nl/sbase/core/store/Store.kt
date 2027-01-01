package nl.sbase.core.store

import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import nl.sbase.core.net.Api
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.AppJson

/** An unsent change with its place in the queue. */
data class Pending(val row: OutboxRow, val change: Change) {
    val isRefused get() = row.error != null
}

/**
 * All data of the app. Screens [watch] documents and [submit] changes; they never wait for the network.
 * What a screen sees is the last answer of the server with every unsent change applied on top.
 */
class Store(
    private val api: Api,
    private val dao: OutboxDao,
    private val files: DocFiles,
    val uploads: File,
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher = Dispatchers.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Base<T>(
        val value: T?,
        val fetchedAt: Long?,
        val loaded: Boolean,
        /** Changes that are part of [value] but may still be in the queue for a moment. */
        val applied: Set<Long> = emptySet(),
    )

    private class Entry<T : Any>(val owner: String, val doc: Doc<T>) {
        val base = MutableStateFlow(Base<T>(null, null, false))
        val refreshing = MutableStateFlow(false)
        val error = MutableStateFlow<ApiException?>(null)
        val loading = Mutex()
        val fetching = Mutex()
        val watchers = AtomicInteger()
    }

    private val entries = ConcurrentHashMap<String, Entry<*>>()

    /** How to get from a document with a temporary id to the real one. */
    private val makers = ConcurrentHashMap<String, Pair<Long, (Long) -> Doc<*>>>()
    private val queue = MutableStateFlow<List<Pending>>(emptyList())
    private val known = MutableStateFlow<Map<String, String>>(emptyMap())
    private val epochs = ConcurrentHashMap<String, AtomicInteger>()
    private val busy = ConcurrentHashMap<String, AtomicInteger>()
    private val writing = Mutex()
    private var owner: String? = null
    private val opened = MutableStateFlow<String?>(null)
    private val refused = MutableSharedFlow<Pending>(extraBufferCapacity = 16)

    /** Unsent changes of the current user, oldest first. */
    val pending: StateFlow<List<Pending>> = queue

    /** Changes that the server just refused. */
    val refusals: SharedFlow<Pending> = refused

    /** Called after every new change, to wake up whoever sends them. */
    var onSubmit: () -> Unit = {}

    /** Switches to the data of the logged-in user. Runs before anything is shown. */
    suspend fun open(newOwner: String?) = writing.withLock {
        if (newOwner == owner) return@withLock
        owner = newOwner
        entries.clear()
        makers.clear()
        queue.value = if (newOwner == null) emptyList() else withContext(work) { dao.all(newOwner).mapNotNull(::parsed) }
        known.value = if (newOwner == null) emptyMap() else dao.known(newOwner).associate { it.token to it.value }
        dao.forget(now() - KNOWN_FOR_MS)
        opened.value = newOwner
    }

    private fun parsed(row: OutboxRow): Pending? = runCatching {
        Pending(row, AppJson.decodeFromString(Change.serializer(), row.change))
    }.onFailure { Log.e(TAG, "Unreadable change ${row.seq}", it) }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> entry(doc: Doc<T>): Entry<T> =
        entries.getOrPut(doc.path) { Entry(owner.orEmpty(), doc) } as Entry<T>

    private suspend fun <T : Any> Entry<T>.load() {
        if (base.value.loaded) return
        loading.withLock {
            if (base.value.loaded) return
            val stored = withContext(work) {
                files.read(owner, doc.path)?.let { file ->
                    runCatching { file to AppJson.decodeFromString(doc.serializer, file.text) }.getOrNull()
                }
            }
            base.compareAndSet(base.value, Base(stored?.second, stored?.first?.fetchedAt, true))
        }
    }

    /** The resource as the user should see it now, and every later version of it. Refreshes it when it is old. */
    fun <T : Any> watch(doc: Doc<T>): Flow<DocState<T>> =
        // Starts over when another user comes in: a screen can be there before their data is.
        opened.flatMapLatest { watchOpened(doc) }.distinctUntilChanged().flowOn(work)

    private fun <T : Any> watchOpened(doc: Doc<T>): Flow<DocState<T>> = flow {
        val entry = entry(doc)
        entry.watchers.incrementAndGet()
        try {
            entry.load()
            if (!isFresh(entry)) scope.launch { refresh(doc) }
            emitAll(
                combine(entry.base, queue, entry.refreshing, entry.error) { base, changes, refreshing, error ->
                    DocState(shown(doc, base, changes), base.loaded, refreshing, base.fetchedAt, error)
                },
            )
        } finally {
            entry.watchers.decrementAndGet()
        }
    }

    /** Like [watch] for something with a temporary id: moves on to the real one once the server has given it. */
    fun <T : Any> watchById(id: Long, docFor: (Long) -> Doc<T>): Flow<DocState<T>> =
        realId(id).flatMapLatest { now ->
            docFor(now).also { if (Ids.isTemporary(now)) makers[it.path] = now to docFor }.let(::watch)
        }

    fun realId(id: Long): Flow<Long> =
        if (!Ids.isTemporary(id)) kotlinx.coroutines.flow.flowOf(id)
        else known.map { it[id.toString()]?.toLongOrNull() ?: id }.distinctUntilChanged()

    /** Like [realId] for ids that are text. Their temporary value is `Ids.next().toString()`, learned with [Change.learn]. */
    fun realKey(id: String): Flow<String> = known.map { it[id] ?: id }.distinctUntilChanged()

    fun currentId(id: Long): Long = known.value[id.toString()]?.toLongOrNull() ?: id

    private fun <T : Any> shown(doc: Doc<T>, base: Base<T>, changes: List<Pending>): T? =
        changes.fold(base.value) { value, item ->
            if (item.isRefused || item.row.seq in base.applied || !doc.cares(item.change.module)) value else reduced(doc, value, item.change)
        }

    private fun <T : Any> Doc<T>.cares(module: String) = module in modules || ANY in modules

    private fun <T : Any> reduced(doc: Doc<T>, value: T?, change: Change): T? = try {
        doc.reduce(value, change)
    } catch (error: Exception) {
        Log.e(TAG, "Reducer of ${doc.path} failed on ${change.kind}", error)
        value
    }

    private fun isFresh(entry: Entry<*>) =
        entry.error.value == null && entry.base.value.fetchedAt?.let { now() - it < entry.doc.freshForMs } == true

    /** What is on the phone now, including unsent changes, without asking the server. */
    suspend fun <T : Any> peek(doc: Doc<T>): T? {
        val entry = entry(doc)
        entry.load()
        return withContext(work) { shown(doc, entry.base.value, queue.value) }
    }

    /** Asks the server again. Gives the failure, or null when it worked. */
    suspend fun <T : Any> refresh(doc: Doc<T>): ApiException? {
        if (owner == null || isLocalPath(doc.path)) return null
        val entry = entry(doc)
        entry.load()
        if (entry.fetching.isLocked) return entry.fetching.withLock { entry.error.value }
        return entry.fetching.withLock {
            entry.refreshing.value = true
            try {
                fetch(entry)
                entry.error.value = null
                null
            } catch (error: ApiException) {
                entry.error.value = error
                error
            } catch (error: kotlinx.serialization.SerializationException) {
                Log.e(TAG, "Unexpected answer for ${doc.path}", error)
                ApiException("common.serverError", 500).also { entry.error.value = it }
            } catch (error: IllegalArgumentException) {
                Log.e(TAG, "Unexpected answer for ${doc.path}", error)
                ApiException("common.serverError", 500).also { entry.error.value = it }
            } finally {
                entry.refreshing.value = false
            }
        }
    }

    private suspend fun <T : Any> fetch(entry: Entry<T>) {
        repeat(MAX_RACES) { attempt ->
            val before = epoch(entry.doc)
            val answer = api.request("GET", entry.doc.path)
            val value = withContext(work) { AppJson.decodeFromJsonElement(entry.doc.serializer, answer) }
            writing.withLock {
                // An answer from before or during a write may miss it, and would undo it on the screen.
                val raced = before == null || epoch(entry.doc) != before
                if (raced && attempt < MAX_RACES - 1) return@withLock
                if (raced && epoch(entry.doc) == null) return
                if (entry.owner != owner) return
                entry.base.value = Base(value, now(), true)
                withContext(work) { save(entry.owner, entry.doc, answer) }
                return
            }
        }
    }

    private fun save(owner: String, doc: Doc<*>, answer: JsonElement) = files.write(
        owner,
        DocFiles.Stored(doc.path, doc.modules, now(), AppJson.encodeToString(JsonElement.serializer(), answer)),
    )

    /** Changes with every write of the modules; null while one is on its way. */
    private fun epoch(doc: Doc<*>): Int? {
        val modules = if (ANY in doc.modules) epochs.keys + busy.keys else doc.modules
        if (modules.any { (busy[it]?.get() ?: 0) > 0 }) return null
        return modules.sumOf { epochs[it]?.get() ?: 0 }
    }

    /** Refreshes what is on screen now, for example after the app comes back. */
    fun refreshWatched(module: String? = null) {
        for (entry in entries.values) {
            val relevant = module == null || module in entry.doc.modules || ANY in entry.doc.modules
            if (!relevant) continue
            if (entry.watchers.get() > 0) scope.launch { refresh(entry.doc) } else markStale(entry)
        }
    }

    private fun <T : Any> markStale(entry: Entry<T>) = entry.base.update { Base(it.value, 0, it.loaded, it.applied) }

    /** After an action on the live server: what belongs to [module] is asked again. */
    fun invalidate(module: String) {
        epochs.getOrPut(module, ::AtomicInteger).incrementAndGet()
        refreshWatched(module)
    }

    /** Puts an answer that is already here in place, for example of a live action. */
    suspend fun <T : Any> put(doc: Doc<T>, value: T) {
        val entry = entry(doc)
        entry.load()
        writing.withLock {
            entry.base.value = Base(value, now(), true)
            withContext(work) { save(entry.owner, doc, AppJson.encodeToJsonElement(doc.serializer, value)) }
        }
    }

    /** Saves a change on the phone. It is visible when this returns and sent as soon as possible. */
    suspend fun submit(change: Change): Change {
        val owner = checkNotNull(owner) { "Nobody is logged in" }
        val saved = writing.withLock {
            val ready = change.resolved(known.value)
            val last = queue.value.lastOrNull { it.change.module == ready.module }
            val merged = last?.takeIf { it.canTake(ready) }?.let { older ->
                older.change.copy(
                    body = kotlinx.serialization.json.JsonObject(older.change.body.orEmpty() + ready.body.orEmpty()),
                    args = kotlinx.serialization.json.JsonObject(older.change.args.orEmpty() + ready.args.orEmpty()),
                    label = ready.label,
                    key = ready.key,
                )
            }
            if (merged != null) {
                val row = last.row.copy(key = merged.key, change = encoded(merged))
                dao.update(row)
                queue.update { all -> all.map { if (it.row.seq == row.seq) Pending(row, merged) else it } }
                return@withLock merged
            }
            val row = OutboxRow(owner = owner, module = ready.module, key = ready.key, change = encoded(ready), createdAt = now())
            val seq = dao.insert(row)
            queue.update { it + Pending(row.copy(seq = seq), ready) }
            ready
        }
        onSubmit()
        return saved
    }

    private fun Pending.canTake(newer: Change) = newer.merge != null && newer.merge == change.merge && !isRefused &&
        row.seq !in sending && row.attempts == 0 && change.path == newer.path && change.method == newer.method &&
        newer.file == null && change.file == null

    private val sending: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    private fun encoded(change: Change) = AppJson.encodeToString(Change.serializer(), change)

    /** Takes back a change that was not sent yet. False when it is too late; then undo it with a new change. */
    suspend fun withdraw(key: String): Boolean = writing.withLock {
        val item = queue.value.firstOrNull { it.change.key == key } ?: return@withLock false
        if (item.row.seq in sending || item.row.attempts > 0) return@withLock false
        remove(item)
        true
    }

    /** Gives up on a change, and on everything that builds on what it would have made. */
    suspend fun discard(seq: Long) = writing.withLock {
        val item = queue.value.firstOrNull { it.row.seq == seq } ?: return@withLock
        if (seq in sending) return@withLock
        for (other in dependents(item) + item) remove(other)
    }

    private fun dependents(item: Pending): List<Pending> {
        val lost = setOfNotNull(item.change.newId?.toString(), item.change.file?.url).toMutableSet()
        lost += item.change.learn.keys
        val found = mutableListOf<Pending>()
        for (other in queue.value.filter { it.row.seq > item.row.seq }) {
            if (other.change.waitsFor().none { it in lost }) continue
            found += other
            lost += setOfNotNull(other.change.newId?.toString(), other.change.file?.url)
        }
        return found
    }

    private suspend fun remove(item: Pending) {
        dao.delete(item.row.seq)
        queue.update { all -> all.filterNot { it.row.seq == item.row.seq } }
        item.change.file?.let { File(uploads, it.token).delete() }
    }

    /** Tries a refused change again. */
    suspend fun retry(seq: Long) {
        writing.withLock {
            queue.value.firstOrNull { it.row.seq == seq }?.let { replace(it.copy(row = it.row.copy(error = null, attempts = 0))) }
        }
        onSubmit()
    }

    private suspend fun replace(item: Pending) {
        dao.update(item.row)
        queue.update { all -> all.map { if (it.row.seq == item.row.seq) item else it } }
    }

    // The sending side, driven by Outbox.

    internal fun modulesWithWork(): Set<String> = queue.value.filterNot { it.isRefused }.map { it.change.module }.toSet()

    internal suspend fun takeNext(module: String): Pending? = writing.withLock {
        val item = queue.value.firstOrNull { it.change.module == module && !it.isRefused } ?: return@withLock null
        sending += item.row.seq
        busy.getOrPut(module, ::AtomicInteger).incrementAndGet()
        item
    }

    private fun release(item: Pending) {
        sending -= item.row.seq
        epochs.getOrPut(item.change.module, ::AtomicInteger).incrementAndGet()
        busy[item.change.module]?.decrementAndGet()
    }

    internal suspend fun putBack(item: Pending, attempted: Boolean) = writing.withLock {
        if (attempted && item.row.owner == owner) replace(item.copy(row = item.row.copy(attempts = item.row.attempts + 1)))
        release(item)
    }

    internal suspend fun refuse(item: Pending, error: ApiException) {
        writing.withLock {
            val message = error.message.orEmpty()
            if (item.row.owner == owner) {
                for (lost in listOf(item) + dependents(item)) replace(lost.copy(row = lost.row.copy(error = message)))
            }
            release(item)
        }
        refused.tryEmit(item)
        refreshWatched(item.change.module)
    }

    /** The server has it: the change becomes part of the stored answers, with real ids, without a visible step. */
    internal suspend fun settle(item: Pending, answer: JsonElement) {
        writing.withLock {
            val learned = learnedFrom(item.change, answer)
            val rows = learned.map { (token, value) -> KnownValue(item.row.owner, token, value, now()) }
            val current = item.row.owner == owner
            val source = if (current) queue.value else dao.all(item.row.owner).mapNotNull(::parsed)
            val others = if (learned.isEmpty()) emptyList() else source
                .filter { it.row.seq != item.row.seq }
                .map { it to it.change.resolved(learned) }
                .filter { (before, after) -> before.change != after }
                .map { (before, after) -> Pending(before.row.copy(change = encoded(after)), after) }
            if (current) {
                if (learned.isNotEmpty()) for (entry in entries.values) entry.carryOver(item.change.copy(answer = answer), item.row.seq, learned)
                val accepted = item.change.resolved(learned).copy(answer = answer)
                known.update { it + learned }
                for (entry in entries.values) entry.accept(accepted, item.row.seq)
            }
            dao.settle(item.row, rows, others.map { it.row })
            if (current) {
                val changed = others.associateBy { it.row.seq }
                queue.update { all -> all.mapNotNull { if (it.row.seq == item.row.seq) null else changed[it.row.seq] ?: it } }
            }
            release(item)
        }
    }

    private suspend fun <T : Any> Entry<T>.accept(change: Change, seq: Long) {
        if (!doc.cares(change.module) || !base.value.loaded) return
        val before = base.value
        val after = withContext(work) { reduced(doc, before.value, change) }
        base.value = Base(after, before.fetchedAt ?: 0, true, setOf(seq))
        if (after == before.value) return
        if (after != null) withContext(work) { save(owner, doc, AppJson.encodeToJsonElement(doc.serializer, after)) }
    }

    /** What a document with a temporary id showed moves to its real path, so it is there before it is fetched. */
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> Entry<T>.carryOver(change: Change, seq: Long, learned: Map<String, String>) {
        val (id, docFor) = makers[doc.path] ?: return
        val real = docFor(learned[id.toString()]?.toLongOrNull() ?: return) as Doc<T>
        if (entries.containsKey(real.path) || !base.value.loaded) return
        withContext(work) {
            val value = reduced(doc, base.value.value, change) ?: return@withContext
            val answer = resolve(AppJson.encodeToJsonElement(doc.serializer, value), learned)
            val moved = Entry(owner, real)
            moved.base.value = Base(AppJson.decodeFromJsonElement(real.serializer, answer), 0, true, setOf(seq))
            entries[real.path] = moved
            files.write(owner, DocFiles.Stored(real.path, real.modules, 0, AppJson.encodeToString(JsonElement.serializer(), answer)))
        }
    }

    private fun learnedFrom(change: Change, answer: JsonElement): Map<String, String> = buildMap {
        fun learn(token: String, field: String) {
            val value = answer.at(field) as? kotlinx.serialization.json.JsonPrimitive ?: return
            put(token, value.content)
        }
        change.newId?.let { learn(it.toString(), change.idField) }
        change.file?.let { if (it.url !in change.learn) learn(it.url, "filePath") }
        for ((token, field) in change.learn) learn(token, field)
    }

    /** Brings every stored answer up to date, so the app is complete without a connection. */
    suspend fun refreshStored(extra: List<Doc<*>> = emptyList()) {
        val owner = owner ?: return
        for (doc in extra) {
            val failure = refresh(doc)
            if (failure != null && (failure.isOffline || failure.isGate)) return
        }
        val done = extra.map { it.path }.toSet()
        val stored = withContext(work) { files.list(owner) }
        for (old in stored.drop(MAX_STORED)) if (old.path !in done) files.delete(owner, old.path)
        for (old in stored.take(MAX_REFRESHED)) {
            if (old.path in done || now() - old.fetchedAt < STORED_FRESH_MS) continue
            val open = entries[old.path]
            val failure = if (open != null) refresh(open.doc) else refreshFile(owner, old)
            if (failure != null && (failure.isOffline || failure.isGate)) return
            if (failure?.status == 404) files.delete(owner, old.path)
        }
    }

    private suspend fun refreshFile(owner: String, old: DocFiles.Stored): ApiException? = try {
        val answer = api.request("GET", old.path)
        withContext(work) {
            files.write(owner, old.copy(fetchedAt = now(), text = AppJson.encodeToString(JsonElement.serializer(), answer)))
        }
        null
    } catch (error: ApiException) {
        error
    }

    suspend fun clear(owner: String) = withContext(work) {
        entries.clear()
        files.clear(owner)
    }

    /** Files that still have to be sent, for every user of this phone. */
    suspend fun allWaitingFiles(): Set<String> = dao.everyone().mapNotNull { parsed(it)?.change?.file?.token }.toSet()

    suspend fun unsent(owner: String) = dao.count(owner)

    companion object {
        /** A document that every module can change, such as the dashboard. */
        const val ANY = "*"
        private const val TAG = "Store"
        private const val MAX_RACES = 5
        private const val MAX_STORED = 400
        private const val MAX_REFRESHED = 60
        private const val STORED_FRESH_MS = 60L * 60 * 1000
        private const val KNOWN_FOR_MS = 30L * 24 * 60 * 60 * 1000
    }
}
