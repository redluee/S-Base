package nl.sbase.lists

import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.app.Core
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.Change
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Notices

/**
 * Everything the user can do with lists. Actions run one after the other, each on what the one before it left behind,
 * so two quick ticks cannot both start a round.
 */
class ListsActions(private val core: Core, private val notices: Notices) {
    private val reading = MutableStateFlow<Set<String>>(emptySet())

    /** Items and options whose page is being read on request. */
    val busy: StateFlow<Set<String>> = reading

    private fun act(after: Long = 0, work: suspend Scope.() -> Unit) {
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (after > 0) delay(after)
            line.withLock { Scope(ListsIndex(core.store.peek(ListsDocs.snapshot) ?: ListsSnapshot())).work() }
        }
    }

    private inner class Scope(val index: ListsIndex) {
        suspend fun send(change: Change) = core.store.submit(change)

        suspend fun put(entity: String, id: String, vararg fields: Pair<String, Any?>, label: String = "") =
            send(ListsChanges.put(entity, id, body(*fields), label))

        /** Takes the change back when it was not sent yet, else does the opposite. */
        suspend fun sendWithUndo(change: Change, text: String, inverse: suspend Scope.() -> Unit) {
            val saved = send(change)
            notices.undo(text) { if (!core.store.withdraw(saved.key)) act { inverse() } }
        }

        suspend fun createItems(list: SList, groupId: String?, status: String, inputs: List<ItemInput>, label: String) {
            val sectioned = list.kind == Kind.CHECKLIST || (list.kind == Kind.COLLECTION && list.style == Style.PLAIN)
            val start = edgePosition(if (sectioned) index.itemsIn(list.id, groupId) else index.itemsOf(list.id))
            val previews = mutableListOf<String>()
            inputs.forEachIndexed { place, input ->
                val id = ListsChanges.newId()
                val optional = listOf(
                    "url" to input.url, "priceCents" to input.priceCents, "priceMaxCents" to input.priceMaxCents,
                    "author" to input.author, "note" to input.note.ifEmpty { null },
                    "status" to status.takeIf { it != Status.OPEN }, "groupId" to groupId,
                ).filter { it.second != null }
                put(
                    Entity.ITEMS, id, "listId" to list.id, "title" to input.title, "position" to start + place, *optional.toTypedArray(),
                    label = input.title,
                )
                if (needsPreview(list, input)) previews += id
            }
            for (id in previews) send(ListsChanges.preview(Entity.ITEMS, id, label))
        }
    }

    fun createList(id: String, name: String, kind: String, style: String?, color: String, icon: String) = act {
        val fields = body(
            "name" to normalizeLine(name), "kind" to kind, "color" to color, "icon" to icon, "position" to edgePosition(index.lists),
        ) + if (kind == Kind.COLLECTION) body("style" to (style ?: Style.PLAIN)) else emptyMap<String, JsonElement>()
        send(ListsChanges.put(Entity.LISTS, id, JsonObject(fields), name))
    }

    fun createGroup(listId: String, name: String, schedule: String = Schedule.ALWAYS) = act {
        put(
            Entity.GROUPS, ListsChanges.newId(), "listId" to listId, "name" to normalizeLine(name), "schedule" to schedule,
            "position" to edgePosition(index.groupsOf(listId)), label = name,
        )
    }

    fun createItems(listId: String, inputs: List<ItemInput>, groupId: String? = null, status: String = Status.OPEN) = act {
        val list = index.list(listId) ?: return@act
        createItems(list, groupId.takeIf { index.group(it) != null }, status, inputs, list.name)
    }

    fun createOption(itemId: String, input: ItemInput) = act {
        val id = ListsChanges.newId()
        put(
            Entity.OPTIONS, id, "itemId" to itemId, "title" to input.title, "url" to input.url, "priceCents" to input.priceCents,
            "position" to edgePosition(index.optionsOf(itemId)), label = input.title,
        )
        if (input.url != null && (input.title == input.url || input.priceCents == null)) send(ListsChanges.preview(Entity.OPTIONS, id, input.title))
    }

    fun patch(entity: String, id: String, vararg fields: Pair<String, Any?>) = act { put(entity, id, *fields, label = nameOf(entity, id)) }

    private fun Scope.nameOf(entity: String, id: String): String = when (entity) {
        Entity.LISTS -> index.list(id)?.name
        Entity.GROUPS -> index.group(id)?.name
        Entity.ITEMS -> index.item(id)?.shownTitle
        Entity.OPTIONS -> index.optionOwner(id)?.shownTitle
        else -> index.run(id)?.let { index.list(it.listId)?.name }
    }.orEmpty()

    /** Takes a row away, with an offer to bring it back together with everything in it. */
    fun remove(entity: String, id: String) = act {
        val name = nameOf(entity, id)
        val bundle = bundleOf(index.data, entity, id)
        if (bundle == Bundle()) return@act
        val members = if (entity == Entity.GROUPS) index.data.items.filter { it.groupId == id } else emptyList()
        sendWithUndo(ListsChanges.remove(entity, id, name), t("lists.app.removed", "name" to name)) {
            send(ListsChanges.restore(entity, id, bundle, name))
            for (item in members) if (index.item(item.id)?.groupId == null) put(Entity.ITEMS, item.id, "groupId" to id, label = item.title)
        }
    }

    /** [after] leaves time for the row to show that it is done. */
    fun setStatus(itemId: String, status: String, after: Long = 0) = act(after) {
        val item = index.item(itemId)?.takeIf { it.status != status } ?: return@act
        sendWithUndo(
            ListsChanges.put(Entity.ITEMS, itemId, body("status" to status), item.shownTitle, alone = true),
            t("lists.app.stage", "title" to item.shownTitle, "status" to t("lists.status.$status")),
        ) {
            put(Entity.ITEMS, itemId, "status" to item.status, label = item.shownTitle)
        }
    }

    fun reopen(itemId: String) = act { put(Entity.ITEMS, itemId, "status" to Status.OPEN, label = nameOf(Entity.ITEMS, itemId)) }

    /** Puts a list, group or option between two others. */
    fun move(entity: String, id: String, afterId: String?, beforeId: String?) = act {
        val siblings = when (entity) {
            Entity.LISTS -> index.lists
            Entity.GROUPS -> index.group(id)?.let { index.groupsOf(it.listId) }
            else -> index.optionOwner(id)?.let { index.optionsOf(it.id) }
        }.orEmpty()
        for (place in planMove(siblings, id, afterId, beforeId)) put(entity, place.id, "position" to place.position, label = nameOf(entity, place.id))
    }

    /** Puts an item between two others of its list. With [sectioned] the order is one per group, and [groupId] may be another one. */
    fun moveItem(id: String, groupId: String?, sectioned: Boolean, afterId: String?, beforeId: String?) = act {
        val item = index.item(id) ?: return@act
        val changesGroup = sectioned && groupId != item.groupId
        val rows = if (sectioned) index.itemsIn(item.listId, groupId) else index.itemsOf(item.listId)
        val placed = if (changesGroup) rows + item.copy(position = Double.MAX_VALUE) else rows
        val plan = planMove(placed, id, afterId, beforeId).associate { it.id to it.position }.toMutableMap()
        if (changesGroup && id !in plan) plan[id] = edgePosition(rows)
        for ((row, position) in plan) {
            val fields = if (row == id && changesGroup) arrayOf("groupId" to groupId, "position" to position) else arrayOf("position" to position)
            put(Entity.ITEMS, row, *fields, label = nameOf(Entity.ITEMS, row))
        }
    }

    /** To the end of another group. */
    fun setGroup(itemId: String, groupId: String?) = act {
        val item = index.item(itemId)?.takeIf { it.groupId != groupId } ?: return@act
        val list = index.list(item.listId)
        val position = if (list?.kind == Kind.WISHLIST) item.position else edgePosition(index.itemsIn(item.listId, groupId))
        put(Entity.ITEMS, itemId, "groupId" to groupId, "position" to position, label = item.shownTitle)
    }

    /** Ticks or unticks for today. The first tick starts a round. */
    fun check(listId: String, itemId: String, checked: Boolean, day: LocalDate = Dates.today()) = act {
        val item = index.item(itemId) ?: return@act
        val on = checkDay(index.group(item.groupId)?.schedule ?: Schedule.ALWAYS, day)
        val run = index.openRun(listId)
        if (run == null && !checked) return@act
        val runId = run?.id ?: ListsChanges.newId().also { put(Entity.RUNS, it, "listId" to listId, label = nameOf(Entity.LISTS, listId)) }
        send(ListsChanges.check(runId, itemId, on, checked, item.title))
    }

    fun startRun(listId: String, title: String?) = act {
        if (index.openRun(listId) != null) return@act
        val name = title?.let(::normalizeLine)?.ifEmpty { null }
        put(Entity.RUNS, ListsChanges.newId(), "listId" to listId, "title" to name, label = name ?: nameOf(Entity.LISTS, listId))
    }

    fun finishRun(runId: String) = act {
        val run = index.run(runId)?.takeIf { it.finishedAt == null } ?: return@act
        val name = run.title ?: nameOf(Entity.LISTS, run.listId)
        sendWithUndo(ListsChanges.put(Entity.RUNS, runId, body("finished" to true), name, alone = true), t("lists.app.round", "name" to name)) {
            // Another round may have been started since; then this one stays finished.
            if (index.openRun(run.listId) == null) put(Entity.RUNS, runId, "finished" to false, label = name)
        }
    }

    /** Finishes the current round and starts a clean one. */
    fun newRun(listId: String) = act {
        val name = nameOf(Entity.LISTS, listId)
        index.openRun(listId)?.let { send(ListsChanges.put(Entity.RUNS, it.id, body("finished" to true), it.title ?: name, alone = true)) }
        put(Entity.RUNS, ListsChanges.newId(), "listId" to listId, label = name)
    }

    fun setImage(entity: String, id: String, file: LocalFile) = act { send(ListsChanges.image(entity, id, file, nameOf(entity, id))) }
    fun removeImage(entity: String, id: String) = act { send(ListsChanges.removeImage(entity, id, nameOf(entity, id))) }

    /** Reads the page of a link now, and says so when that fails. The server needs the link first. */
    fun preview(entity: String, id: String) {
        if (id in reading.value) return
        reading.update { it + id }
        core.scope.launch {
            try {
                if (!core.online.isOnline.value) throw ApiException(ApiException.OFFLINE, 0)
                withTimeoutOrNull(10_000) {
                    core.store.pending.first { all -> all.none { it.change.module == ListsDocs.MODULE && !it.isRefused && id in it.change.path } }
                } ?: throw ApiException(ApiException.OFFLINE, 0)
                core.api.request("POST", "/lists/$entity/$id/preview", readTimeoutSeconds = 30)
                core.store.invalidate(ListsDocs.MODULE)
            } catch (error: ApiException) {
                notices.error(if (error.isOffline) t("lists.needsConnection") else error.userMessage())
            } finally {
                reading.update { it - id }
            }
        }
    }

    private companion object {
        /** Shared by every screen, so their actions keep their order too. */
        val line = Mutex()
    }
}
