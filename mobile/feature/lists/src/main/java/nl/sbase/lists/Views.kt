package nl.sbase.lists

import java.time.LocalDate
import kotlin.random.Random
import nl.sbase.core.ui.Dates

// What the pages of a wishlist, checklist and collection show. Port of `wishlist/`, `checklist/` and `collection/`.

data class CheckRow(val item: ListItem, val checked: Boolean)

data class CheckSection(val group: ListGroup?, val rows: List<CheckRow>, val due: Boolean) {
    val id get() = group?.id ?: LOOSE
    val done get() = rows.count { it.checked }
    val isComplete get() = rows.isNotEmpty() && rows.all { it.checked }

    companion object {
        const val LOOSE = "loose"
    }
}

data class Checklist(val due: List<CheckSection>, val later: List<CheckSection>, val progress: Progress)

/** In how many days a weekday section is due. */
fun laterRank(schedule: String, day: LocalDate): Int {
    val target = Schedule.weekdays.indexOf(schedule)
    return if (target < 0) 0 else (target - (day.dayOfWeek.value - 1) + 7) % 7
}

fun buildChecklist(groups: List<ListGroup>, items: List<ListItem>, checks: List<ListCheck>, day: LocalDate, showEmpty: Boolean = false): Checklist {
    val checked = checks.toSet()
    val known = groups.mapTo(HashSet()) { it.id }
    val byGroup = items.sortedWith(byPosition).groupBy { item -> item.groupId.takeIf { it in known } }
    fun section(group: ListGroup?): CheckSection {
        val schedule = group?.schedule ?: Schedule.ALWAYS
        val on = checkDay(schedule, day)
        return CheckSection(group, byGroup[group?.id].orEmpty().map { CheckRow(it, ListCheck(it.id, on) in checked) }, isDueOn(schedule, day))
    }
    val all = (listOf(section(null)) + groups.sortedWith(byPosition).map(::section)).filter { showEmpty || it.rows.isNotEmpty() }
    val due = all.filter { it.due }
    return Checklist(
        due, all.filter { !it.due }.sortedBy { laterRank(it.group?.schedule.orEmpty(), day) },
        Progress(due.sumOf { it.done }, due.sumOf { it.rows.size }),
    )
}

fun scoreOf(snapshot: List<SnapshotGroup>?): Progress {
    val items = snapshot.orEmpty().flatMap { it.items }
    return Progress(items.count { it.checked }, items.size)
}

fun runDate(run: ListRun): String = Dates.day(run.finishedAt)?.let { "${Dates.weekday(it)} ${it.year}" }.orEmpty()

fun runAsText(run: ListRun, untitled: String, score: String, notes: String): String = buildList {
    add("${run.title?.trim().orEmpty().ifEmpty { untitled }} (${runDate(run)})")
    add(score)
    for (group in run.snapshot.orEmpty()) {
        add("")
        group.name?.let(::add)
        for (item in group.items) add("${if (item.checked) "[x]" else "[ ]"} ${item.title}")
    }
    if (run.note.isNotBlank()) addAll(listOf("", notes, run.note.trim()))
}.joinToString("\n")

/** Whose wishes are shown: everyone's, those of nobody, or of one person. */
object WishFilter {
    const val ALL = "all"
    const val NONE = "none"

    /** The filter that still makes sense when a person was removed. */
    fun effective(filter: String, groups: List<ListGroup>): String = when {
        filter == ALL || (filter == NONE && groups.isNotEmpty()) || groups.any { it.id == filter } -> filter
        else -> ALL
    }

    fun matches(item: ListItem, filter: String) = when (filter) {
        ALL -> true
        NONE -> item.groupId == null
        else -> item.groupId == filter
    }
}

fun doneFirstNewest(items: List<ListItem>) = items.filter { it.isDone }.sortedByDescending { it.doneAt.orEmpty() }

private val RANK = mapOf(Verdict.CHOSEN to 0, Verdict.OPEN to 1, Verdict.REJECTED to 2)

/** The chosen one first, rejected ones at the end. */
fun orderOptions(options: List<ListOption>): List<ListOption> = options.sortedBy { RANK[it.verdict] ?: 1 }

enum class OptionLook { Chosen, Dimmed, Rejected, Plain }

fun optionLook(option: ListOption, all: List<ListOption>) = when {
    option.verdict == Verdict.CHOSEN -> OptionLook.Chosen
    option.verdict == Verdict.REJECTED -> OptionLook.Rejected
    all.any { it.verdict == Verdict.CHOSEN } -> OptionLook.Dimmed
    else -> OptionLook.Plain
}

fun nextStage(status: String) = when (status) {
    Status.OPEN -> Status.BUSY
    Status.BUSY -> Status.DONE
    else -> Status.OPEN
}

fun parsePage(text: String): Int? {
    val digits = text.filter { it in '0'..'9' }.trimStart('0')
    return if (digits.isEmpty()) null else if (digits.length > 5) Limits.PAGE else digits.toInt()
}

/** The page only counts while someone is reading. */
val ListItem.shownPage get() = page.takeIf { status == Status.BUSY }

data class AuthorCount(val key: String, val name: String, val count: Int)

fun authorKey(author: String?) = author.orEmpty().trim().lowercase(Dates.dutch)

fun authorsOf(items: List<ListItem>): List<AuthorCount> =
    items.filter { authorKey(it.author).isNotEmpty() }.groupBy { authorKey(it.author) }
        .map { (key, rows) -> AuthorCount(key, rows.first().author!!.trim(), rows.size) }
        .sortedWith(compareByDescending<AuthorCount> { it.count }.thenBy { it.name.lowercase(Dates.dutch) })

/** 0 for a one-liner up to 4 for a page full of text. */
fun quoteTier(length: Int): Int = listOf(60, 140, 280, 520).indexOfFirst { length <= it }.let { if (it < 0) 4 else it }

fun quoteText(quote: ListItem): String {
    val author = quote.author?.trim().orEmpty()
    return "“${quote.title}”" + if (author.isEmpty()) "" else " — $author"
}

/** Another order that starts with the quote that is being read. */
fun shuffledFrom(ids: List<String>, current: String?, random: Random = Random): List<String> =
    listOfNotNull(current) + ids.filter { it != current }.shuffled(random)
