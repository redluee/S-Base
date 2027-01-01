package nl.sbase.lists

import kotlinx.serialization.Serializable

/** Mirrors `backend/src/types/lists.ts`. Kinds and statuses stay text, so a newer server cannot break decoding. */
@Serializable
data class SList(
    override val id: String,
    val kind: String,
    val style: String? = null,
    val name: String,
    val color: String = "blue",
    val icon: String = "folder",
    override val position: Double = 0.0,
) : Positioned

@Serializable
data class ListGroup(
    override val id: String,
    val listId: String,
    val name: String,
    val schedule: String = Schedule.ALWAYS,
    override val position: Double = 0.0,
) : Positioned

@Serializable
data class ListOption(
    override val id: String,
    val itemId: String,
    val title: String,
    val note: String = "",
    val url: String? = null,
    val priceCents: Long? = null,
    val verdict: String = Verdict.OPEN,
    override val position: Double = 0.0,
    val imageUrl: String? = null,
) : Positioned

@Serializable
data class ListItem(
    override val id: String,
    val listId: String,
    val groupId: String? = null,
    val title: String,
    val note: String = "",
    val author: String? = null,
    val url: String? = null,
    val priceCents: Long? = null,
    val priceMaxCents: Long? = null,
    val page: Int? = null,
    val status: String = Status.OPEN,
    override val position: Double = 0.0,
    val doneAt: String? = null,
    val createdAt: String = "",
    val imageUrl: String? = null,
    val options: List<ListOption> = emptyList(),
) : Positioned {
    val isDone get() = status == Status.DONE
}

@Serializable
data class ListCheck(val itemId: String, val day: String)

@Serializable
data class SnapshotItem(val title: String, val checked: Boolean)

@Serializable
data class SnapshotGroup(val name: String? = null, val items: List<SnapshotItem> = emptyList())

@Serializable
data class ListRun(
    val id: String,
    val listId: String,
    val title: String? = null,
    val note: String = "",
    val startedAt: String = "",
    val finishedAt: String? = null,
    val checks: List<ListCheck> = emptyList(),
    val snapshot: List<SnapshotGroup>? = null,
)

@Serializable
data class ListsSnapshot(
    val lists: List<SList> = emptyList(),
    val groups: List<ListGroup> = emptyList(),
    val items: List<ListItem> = emptyList(),
    val runs: List<ListRun> = emptyList(),
)

/** What a delete takes away, kept with the change that brings it back. */
@Serializable
data class Bundle(
    val lists: List<SList> = emptyList(),
    val groups: List<ListGroup> = emptyList(),
    val items: List<ListItem> = emptyList(),
    val options: List<ListOption> = emptyList(),
    val runs: List<ListRun> = emptyList(),
)

object Kind {
    const val WISHLIST = "wishlist"
    const val CHECKLIST = "checklist"
    const val COLLECTION = "collection"
    val all = listOf(WISHLIST, CHECKLIST, COLLECTION)
}

object Style {
    const val PLAIN = "plain"
    const val QUOTES = "quotes"
    const val STAGES = "stages"
    const val LINKS = "links"
    val all = listOf(PLAIN, QUOTES, STAGES, LINKS)
}

object Status {
    const val OPEN = "open"
    const val BUSY = "busy"
    const val DONE = "done"
    val all = listOf(OPEN, BUSY, DONE)
}

object Verdict {
    const val OPEN = "open"
    const val CHOSEN = "chosen"
    const val REJECTED = "rejected"
}

object Schedule {
    const val ALWAYS = "always"
    const val DAILY = "daily"
    val weekdays = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    val all = listOf(ALWAYS, DAILY) + weekdays
}

/** The parts of a list that can be written, as they are called in the paths of the server. */
object Entity {
    const val LISTS = "lists"
    const val GROUPS = "groups"
    const val ITEMS = "items"
    const val OPTIONS = "options"
    const val RUNS = "runs"
}
