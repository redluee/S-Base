package nl.sbase.lists

import java.text.Normalizer
import java.time.LocalDate

/** The snapshot, sorted and ready to look things up in. Port of `engine/selectors.ts`, `previews.ts` and `search.ts`. */
class ListsIndex(val data: ListsSnapshot) {
    val lists = data.lists.sortedWith(byPosition)
    private val listById = lists.associateBy { it.id }
    private val groupById = data.groups.associateBy { it.id }
    private val itemById = data.items.associateBy { it.id }
    private val runById = data.runs.associateBy { it.id }
    private val groups = data.groups.sortedWith(byPosition).groupBy { it.listId }
    private val items = data.items.sortedWith(byPosition).groupBy { it.listId }
    private val runs = data.runs.groupBy { it.listId }

    fun list(id: String?) = listById[id]
    fun group(id: String?) = groupById[id]
    fun item(id: String?) = itemById[id]
    fun run(id: String?) = runById[id]
    fun groupsOf(listId: String): List<ListGroup> = groups[listId].orEmpty()
    fun itemsOf(listId: String): List<ListItem> = items[listId].orEmpty()

    /** Rows of one group; null gives those without one, also when their group is gone. */
    fun itemsIn(listId: String, groupId: String?): List<ListItem> {
        if (groupId != null) return itemsOf(listId).filter { it.groupId == groupId }
        val live = groupsOf(listId).mapTo(HashSet()) { it.id }
        return itemsOf(listId).filter { it.groupId == null || it.groupId !in live }
    }

    fun optionsOf(itemId: String): List<ListOption> = item(itemId)?.options.orEmpty().sortedWith(byPosition)
    fun optionOwner(optionId: String) = data.items.firstOrNull { item -> item.options.any { it.id == optionId } }
    fun openRun(listId: String) = runs[listId].orEmpty().firstOrNull { it.finishedAt == null }
    fun finishedRuns(listId: String) = runs[listId].orEmpty().filter { it.finishedAt != null }.sortedByDescending { it.finishedAt }
}

fun bundleOf(data: ListsSnapshot, entity: String, id: String): Bundle = when (entity) {
    Entity.LISTS -> Bundle(
        data.lists.filter { it.id == id }, data.groups.filter { it.listId == id },
        data.items.filter { it.listId == id }, runs = data.runs.filter { it.listId == id },
    )
    Entity.GROUPS -> Bundle(groups = data.groups.filter { it.id == id })
    Entity.ITEMS -> Bundle(items = data.items.filter { it.id == id })
    Entity.OPTIONS -> Bundle(options = data.items.flatMap { it.options }.filter { it.id == id })
    else -> Bundle(runs = data.runs.filter { it.id == id })
}

sealed interface TilePreview {
    data class Wishes(val open: Int) : TilePreview
    data class Checks(val progress: Progress, val running: Boolean, val next: ListItem?) : TilePreview
    data class Items(val style: String, val count: Int, val quote: ListItem?, val first: List<ListItem>, val busy: List<ListItem>) : TilePreview
}

fun quoteOfTheDay(items: List<ListItem>, day: LocalDate): ListItem? =
    if (items.isEmpty()) null else items[(day.toEpochDay() % items.size).toInt()]

fun tilePreview(index: ListsIndex, list: SList, day: LocalDate): TilePreview {
    val items = index.itemsOf(list.id)
    return when (list.kind) {
        Kind.WISHLIST -> TilePreview.Wishes(items.count { !it.isDone })
        Kind.CHECKLIST -> {
            val run = index.openRun(list.id)
            val groups = index.groupsOf(list.id)
            val model = buildChecklist(groups, items, run?.checks.orEmpty(), day)
            TilePreview.Checks(model.progress, run != null, model.due.flatMap { it.rows }.firstOrNull { !it.checked }?.item)
        }
        else -> {
            val open = items.filter { !it.isDone }
            val quotes = list.style == Style.QUOTES
            TilePreview.Items(
                list.style ?: Style.PLAIN, if (quotes) items.size else open.size, if (quotes) quoteOfTheDay(items, day) else null,
                open.take(3), items.filter { it.status == Status.BUSY }.take(3),
            )
        }
    }
}

data class SearchHit(val kind: String, val id: String, val listId: String, val itemId: String?, val title: String, val detail: String?)
data class SearchGroup(val list: SList, val hits: List<SearchHit>)

private val MARKS = Regex("[\\u0300-\\u036f]")
fun fold(value: String): String = MARKS.replace(Normalizer.normalize(value, Normalizer.Form.NFD), "").lowercase()

private fun matches(terms: List<String>, vararg fields: String?): Boolean {
    val text = fold(fields.filterNotNull().joinToString(" \n "))
    return terms.all { it in text }
}

fun searchAll(index: ListsIndex, query: String, limit: Int = 60): List<SearchGroup> {
    val terms = fold(query).split(' ').filter { it.isNotBlank() }
    if (terms.isEmpty()) return emptyList()
    var budget = limit
    val found = mutableListOf<SearchGroup>()
    for (list in index.lists) {
        if (budget <= 0) break
        val hits = buildList {
            if (matches(terms, list.name)) add(SearchHit("list", list.id, list.id, null, list.name, null))
            for (group in index.groupsOf(list.id)) {
                if (matches(terms, group.name)) add(SearchHit("group", group.id, list.id, null, group.name, null))
            }
            for (item in index.itemsOf(list.id)) {
                val group = index.group(item.groupId)
                if (matches(terms, item.title, item.note, item.author, item.url, group?.name)) {
                    add(SearchHit("item", item.id, list.id, item.id, item.shownTitle, item.author ?: group?.name))
                }
                for (option in item.options) {
                    if (matches(terms, option.title, option.note, option.url)) {
                        add(SearchHit("option", option.id, list.id, item.id, option.shownTitle, item.shownTitle))
                    }
                }
            }
        }.take(budget)
        if (hits.isEmpty()) continue
        found += SearchGroup(list, hits)
        budget -= hits.size
    }
    return found
}
