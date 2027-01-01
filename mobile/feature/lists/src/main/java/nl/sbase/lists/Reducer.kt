package nl.sbase.lists

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.bool
import nl.sbase.core.store.double
import nl.sbase.core.store.int
import nl.sbase.core.store.long
import nl.sbase.core.store.string
import nl.sbase.core.ui.Dates

/** Shows a change that the server does not know yet, the way `backend/src/modules/lists/` will carry it out. */
fun reduceLists(data: ListsSnapshot?, change: Change): ListsSnapshot? {
    if (data == null || change.module != ListsDocs.MODULE) return data
    val parts = change.path.split('/')
    val entity = parts.getOrNull(2) ?: return data
    val id = parts.getOrNull(3) ?: return data
    val action = change.kind.substringAfter('.')
    val shown = when (action) {
        "put" -> data.put(entity, id, change)
        "delete" -> data.delete(entity, id)
        "restore" -> data.restore(change.args?.get("bundle")?.let { AppJson.decodeFromJsonElement(Bundle.serializer(), it) } ?: Bundle())
        "check" -> data.check(id, change.body ?: return data)
        "image" -> data.withImage(entity, id, change.file?.url)
        "imageRemove" -> data.withImage(entity, id, null)
        else -> data
    }
    val row = (change.answer as? JsonObject)?.takeIf { it.string("id") == id } ?: return shown
    return shown.withRow(entity, id, row)
}

private fun <T> List<T>.with(id: String, idOf: (T) -> String, row: T): List<T> =
    if (any { idOf(it) == id }) map { if (idOf(it) == id) row else it } else this + row

/** The full row as the server has it. */
private fun ListsSnapshot.withRow(entity: String, id: String, row: JsonObject): ListsSnapshot = when (entity) {
    Entity.LISTS -> copy(lists = lists.with(id, { it.id }, AppJson.decodeFromJsonElement(SList.serializer(), row)))
    Entity.GROUPS -> copy(groups = groups.with(id, { it.id }, AppJson.decodeFromJsonElement(ListGroup.serializer(), row)))
    Entity.ITEMS -> copy(items = items.with(id, { it.id }, AppJson.decodeFromJsonElement(ListItem.serializer(), row)))
    Entity.RUNS -> copy(runs = runs.with(id, { it.id }, AppJson.decodeFromJsonElement(ListRun.serializer(), row)))
    Entity.OPTIONS -> AppJson.decodeFromJsonElement(ListOption.serializer(), row).let { option ->
        onItem(option.itemId) { it.copy(options = it.options.with(id, ListOption::id, option)) }
    }
    else -> this
}

private fun ListsSnapshot.onItem(id: String?, edit: (ListItem) -> ListItem) =
    copy(items = items.map { if (it.id == id) edit(it) else it })

private fun List<Positioned>.after() = (maxOfOrNull { it.position } ?: -1.0) + 1

private fun ListsSnapshot.put(entity: String, id: String, change: Change): ListsSnapshot {
    val body = change.body ?: return this
    val now = change.args?.string("now") ?: Dates.nowIso()
    return when (entity) {
        Entity.LISTS -> putList(id, body)
        Entity.GROUPS -> putGroup(id, body)
        Entity.ITEMS -> putItem(id, body, now)
        Entity.OPTIONS -> putOption(id, body)
        Entity.RUNS -> putRun(id, body, now)
        else -> this
    }
}

/** The new value of a field that may be cleared; the old one when the change does not name it. */
private fun <T> JsonObject.or(field: String, old: T?, read: JsonObject.(String) -> T?): T? = when (this[field]) {
    null -> old
    JsonNull -> null
    else -> read(field)
}

private fun ListsSnapshot.putList(id: String, body: JsonObject): ListsSnapshot {
    val old = lists.firstOrNull { it.id == id }
    val kind = old?.kind ?: body.string("kind") ?: return this
    val name = body.string("name") ?: old?.name ?: return this
    val row = SList(
        id, kind, body.or("style", old?.style, JsonObject::string), name,
        body.string("color") ?: old?.color ?: "blue", body.string("icon") ?: old?.icon ?: "folder",
        body.double("position") ?: old?.position ?: lists.after(),
    )
    return copy(lists = lists.with(id, { it.id }, row))
}

private fun ListsSnapshot.putGroup(id: String, body: JsonObject): ListsSnapshot {
    val old = groups.firstOrNull { it.id == id }
    val listId = old?.listId ?: body.string("listId") ?: return this
    val name = body.string("name") ?: old?.name ?: return this
    val row = ListGroup(
        id, listId, name, body.string("schedule") ?: old?.schedule ?: Schedule.ALWAYS,
        body.double("position") ?: old?.position ?: groups.filter { it.listId == listId }.after(),
    )
    return copy(groups = groups.with(id, { it.id }, row))
}

private fun ListsSnapshot.putItem(id: String, body: JsonObject, now: String): ListsSnapshot {
    val old = items.firstOrNull { it.id == id }
    val listId = old?.listId ?: body.string("listId") ?: return this
    val title = body.string("title") ?: old?.title ?: return this
    val status = body.string("status") ?: old?.status ?: Status.OPEN
    val price = body.or("priceCents", old?.priceCents, JsonObject::long)
    val row = ListItem(
        id, listId, body.or("groupId", old?.groupId, JsonObject::string), title,
        body.string("note") ?: old?.note.orEmpty(),
        body.or("author", old?.author, JsonObject::string), body.or("url", old?.url, JsonObject::string),
        price, if (price == null) null else body.or("priceMaxCents", old?.priceMaxCents, JsonObject::long),
        body.or("page", old?.page, JsonObject::int), status,
        body.double("position") ?: old?.position ?: items.filter { it.listId == listId }.after(),
        if (status != Status.DONE) null else old?.doneAt ?: now,
        old?.createdAt ?: now, old?.imageUrl, old?.options.orEmpty(),
    )
    return copy(items = items.with(id, { it.id }, row))
}

private fun ListsSnapshot.putOption(id: String, body: JsonObject): ListsSnapshot {
    val owner = items.firstOrNull { item -> item.options.any { it.id == id } } ?: items.firstOrNull { it.id == body.string("itemId") }
    val old = owner?.options?.firstOrNull { it.id == id }
    val title = body.string("title") ?: old?.title
    if (owner == null || title == null) return this
    val row = ListOption(
        id, owner.id, title, body.string("note") ?: old?.note.orEmpty(), body.or("url", old?.url, JsonObject::string),
        body.or("priceCents", old?.priceCents, JsonObject::long), body.string("verdict") ?: old?.verdict ?: Verdict.OPEN,
        body.double("position") ?: old?.position ?: owner.options.after(), old?.imageUrl,
    )
    val chosen = body.string("verdict") == Verdict.CHOSEN
    return onItem(owner.id) { item ->
        item.copy(
            options = item.options.with(id, { it.id }, row).map {
                if (chosen && it.id != id && it.verdict == Verdict.CHOSEN) it.copy(verdict = Verdict.OPEN) else it
            },
        )
    }
}

private fun ListsSnapshot.putRun(id: String, body: JsonObject, now: String): ListsSnapshot {
    val old = runs.firstOrNull { it.id == id }
    val listId = old?.listId ?: body.string("listId") ?: return this
    val base = (old ?: ListRun(id, listId, startedAt = now)).let {
        it.copy(title = body.or("title", it.title, JsonObject::string), note = body.string("note") ?: it.note)
    }
    val row = when (body.bool("finished")) {
        true -> if (base.finishedAt != null) base else base.copy(
            finishedAt = now,
            snapshot = buildRunSnapshot(
                groups.filter { it.listId == listId }, items.filter { it.listId == listId }, base.checks,
                Dates.moment(now) ?: java.time.Instant.now(),
            ),
        )
        false -> base.copy(finishedAt = null, snapshot = null)
        null -> base
    }
    return copy(runs = runs.with(id, { it.id }, row))
}

private fun ListsSnapshot.delete(entity: String, id: String): ListsSnapshot = when (entity) {
    Entity.LISTS -> ListsSnapshot(
        lists.filter { it.id != id }, groups.filter { it.listId != id }, items.filter { it.listId != id }, runs.filter { it.listId != id },
    )
    Entity.GROUPS -> copy(
        groups = groups.filter { it.id != id },
        items = items.map { if (it.groupId == id) it.copy(groupId = null) else it },
    )
    Entity.ITEMS -> copy(items = items.filter { it.id != id })
    Entity.OPTIONS -> copy(items = items.map { item -> if (item.options.any { it.id == id }) item.copy(options = item.options.filter { it.id != id }) else item })
    Entity.RUNS -> copy(runs = runs.filter { it.id != id })
    else -> this
}

private fun <T> List<T>.plusMissing(extra: List<T>, idOf: (T) -> String): List<T> {
    val have = mapTo(HashSet(), idOf)
    return this + extra.filter { idOf(it) !in have }
}

private fun ListsSnapshot.restore(bundle: Bundle): ListsSnapshot {
    val allLists = lists.plusMissing(bundle.lists) { it.id }
    val live = allLists.mapTo(HashSet()) { it.id }
    val allGroups = groups.plusMissing(bundle.groups.filter { it.listId in live }) { it.id }
    val liveGroups = allGroups.mapTo(HashSet()) { it.id }
    val back = bundle.items.filter { it.listId in live }.map { if (it.groupId in liveGroups) it else it.copy(groupId = null) }
    return ListsSnapshot(
        allLists, allGroups,
        items.plusMissing(back) { it.id }.map { item ->
            val extra = bundle.options.filter { it.itemId == item.id }
            if (extra.isEmpty()) item else item.copy(options = item.options.plusMissing(extra) { it.id })
        },
        runs.plusMissing(bundle.runs.filter { it.listId in live }) { it.id },
    )
}

private fun ListsSnapshot.check(runId: String, body: JsonObject): ListsSnapshot {
    val check = ListCheck(body.string("itemId") ?: return this, body.string("day").orEmpty())
    return copy(
        runs = runs.map { run ->
            if (run.id != runId || run.finishedAt != null) run
            else run.copy(checks = run.checks - check + if (body.bool("checked") == true) listOf(check) else emptyList())
        },
    )
}

private fun ListsSnapshot.withImage(entity: String, id: String, url: String?): ListsSnapshot = copy(
    items = items.map { item ->
        when {
            entity == Entity.ITEMS && item.id == id -> item.copy(imageUrl = url)
            entity == Entity.OPTIONS && item.options.any { it.id == id } ->
                item.copy(options = item.options.map { if (it.id == id) it.copy(imageUrl = url) else it })
            else -> item
        }
    },
)
