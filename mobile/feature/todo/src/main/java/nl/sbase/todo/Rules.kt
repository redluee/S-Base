package nl.sbase.todo

import nl.sbase.core.ui.hex
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.Accents
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

// Mirrors `backend/src/shared/todo.ts` and `frontend/src/app/todo/` (todo-state, chip-state, due-label, history-helpers).

const val DEFAULT_COLOR = "slate"
const val DEFAULT_ICON = "folder"
const val TITLE_MAX = 200
const val NAME_MAX = 60
const val NOTES_MAX = 20_000
const val SUBTASK_MAX = 500
private const val SUBTASK_COUNTER_FROM = 450
internal const val RECENT_COMPLETED = 3

val TodoPalette = linkedMapOf(
    "coral" to Color(0xFFFF6B6B),
    "orange" to Color(0xFFFF9F43),
    "amber" to Color(0xFFFFD166),
    "lime" to Color(0xFFA3E635),
    "teal" to Color(0xFF2DD4BF),
    "sky" to Color(0xFF38BDF8),
    "blue" to Color(0xFF6C8CFF),
    "violet" to Color(0xFFA78BFA),
    "pink" to Color(0xFFF472B6),
    "slate" to Color(0xFF94A3B8),
)

private val Uncategorised = Color(0xFF00E3A4)

private val onLight by lazy { (TodoPalette.values + Uncategorised).associateWith { hex(Accents.readable("#%06x".format(it.toArgb() and 0xFFFFFF), true)) } }

/** The stored colour, darkened in the light theme so that it can be read as text, as `readableColor` of the web. */
fun todoColor(name: String?): Color {
    val stored = TodoPalette[name] ?: Uncategorised
    return if (Look.isLight) onLight.getValue(stored) else stored
}

fun taskColor(task: TodoTask, categories: List<TodoCategory>): Color =
    todoColor(categories.firstOrNull { it.id == task.categoryId }?.color)

fun normalizeTitle(value: String): String = value.replace(Regex("\\s+"), " ").trim()

fun cleanName(value: String): String? = normalizeTitle(value).takeIf { it.isNotEmpty() && it.length <= NAME_MAX }

fun subtaskCounter(length: Int): String? = if (length >= SUBTASK_COUNTER_FROM) "$length/$SUBTASK_MAX" else null

fun daysToDue(dueDate: String, today: LocalDate = Dates.today()): Int? =
    Dates.day(dueDate)?.let { ChronoUnit.DAYS.between(today, it).toInt() }

/** Tasks that nobody touched for a while fade. */
fun agingOpacity(task: TodoTask, today: LocalDate = Dates.today()): Float {
    if (task.link != null) return 1f
    if (task.dueDate != null && (daysToDue(task.dueDate, today) ?: 0) > 0) return 1f
    val edited = Dates.day(task.lastEditedAt) ?: return 1f
    val idle = ChronoUnit.DAYS.between(edited, today)
    return if (idle >= 60) 0.5f else if (idle >= 30) 0.7f else 1f
}

private const val MIN_GAP = 1e-9

internal fun positionBetween(before: Double?, after: Double?): Double? = when {
    before == null -> if (after == null) 0.0 else after - 1
    after == null -> before + 1
    after - before < MIN_GAP * 2 -> null
    else -> before + (after - before) / 2
}

internal fun topPosition(tasks: List<TodoTask>): Double = positionBetween(null, tasks.minOfOrNull { it.position }) ?: 0.0

/** Moves one row in a list that is ordered by position; null when the row it should go next to is gone. */
internal fun <T> moved(items: List<T>, id: Long, move: TodoMove, idOf: (T) -> Long, positionOf: (T) -> Double, place: (T, Double) -> T): List<T>? {
    val order = compareBy(positionOf).thenBy(idOf)
    val moving = items.firstOrNull { idOf(it) == id } ?: return null
    val others = items.filter { idOf(it) != id }.sortedWith(order)
    val anchor = move.afterId ?: move.beforeId
    val index = if (anchor == null) 0 else others.indexOfFirst { idOf(it) == anchor }.takeIf { it >= 0 } ?: return null
    val at = if (move.afterId != null) index + 1 else index
    val position = positionBetween(others.getOrNull(at - 1)?.let(positionOf), others.getOrNull(at)?.let(positionOf))
    if (position != null) return (others + place(moving, position)).sortedWith(order)
    return (others.take(at) + moving + others.drop(at)).mapIndexed { slot, item -> place(item, slot.toDouble()) }
}

/** What moving the row at its new place means for the server. */
internal fun moveOf(ids: List<Long>, id: Long): TodoMove? {
    val at = ids.indexOf(id)
    if (at < 0) return null
    return if (at > 0) TodoMove(ids[at - 1], null) else TodoMove(null, ids.getOrNull(1))
}

enum class DueTone { Overdue, Today, Soon, Later }

data class DueBadge(val label: String, val tone: DueTone)

private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Dates.dutch)
private val shortDayYear = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Dates.dutch)

private fun capital(text: String) = text.replaceFirstChar { it.uppercase() }

internal fun dayLabel(day: LocalDate, withYear: Boolean): String =
    (if (withYear) shortDayYear else shortDay).format(day).replace(".", "")

fun dueBadge(dueDate: String?, today: LocalDate = Dates.today()): DueBadge? {
    val day = Dates.day(dueDate) ?: return null
    val days = ChronoUnit.DAYS.between(today, day).toInt()
    return when {
        days == -1 -> DueBadge(t("todo.due.yesterday"), DueTone.Overdue)
        days < 0 -> DueBadge(t("todo.due.late", "days" to -days), DueTone.Overdue)
        days == 0 -> DueBadge(t("todo.date.today"), DueTone.Today)
        days == 1 -> DueBadge(t("todo.date.tomorrow"), DueTone.Soon)
        days < 7 -> DueBadge(capital(day.dayOfWeek.getDisplayName(TextStyle.FULL, Dates.dutch)), DueTone.Soon)
        else -> DueBadge(capital(dayLabel(day, withYear = days > 300)), DueTone.Later)
    }
}

data class ListSummary(val open: Int, val overdue: Int, val today: Int)

fun listSummary(tasks: List<TodoTask>, today: LocalDate = Dates.today()): ListSummary {
    val days = tasks.mapNotNull { task -> task.dueDate?.let { daysToDue(it, today) } }
    return ListSummary(tasks.size, days.count { it < 0 }, days.count { it == 0 })
}

/** What the list shows. */
sealed interface TodoFilter {
    data object All : TodoFilter
    data object Flagged : TodoFilter
    data class In(val categoryId: Long, val projectId: Long? = null) : TodoFilter

    fun matches(task: TodoTask) = when (this) {
        All -> true
        Flagged -> task.flagged
        is In -> task.categoryId == categoryId && (projectId == null || task.projectId == projectId)
    }

    /** The category filter with real ids, without what no longer exists. */
    fun valid(data: TodoSnapshot, realId: (Long) -> Long = { it }): TodoFilter {
        if (this !is In) return this
        val category = realId(categoryId)
        if (data.categories.none { it.id == category }) return All
        return In(category, projectId?.let(realId)?.takeIf { id -> data.projects.any { it.id == id } })
    }

    fun encoded() = when (this) {
        All -> ""
        Flagged -> "flagged"
        is In -> "$categoryId/${projectId ?: ""}"
    }

    companion object {
        fun decoded(text: String): TodoFilter {
            if (text == "flagged") return Flagged
            val category = text.substringBefore('/').toLongOrNull() ?: return All
            return In(category, text.substringAfter('/', "").toLongOrNull())
        }
    }
}

/** The choice of a category and maybe one of its projects. Tapping what is chosen clears it. */
data class Selection(val categoryId: Long? = null, val projectId: Long? = null) {
    fun toggle(category: TodoCategory) = if (categoryId == category.id) Selection() else Selection(category.id)
    fun toggle(project: TodoProject) =
        if (projectId == project.id) copy(projectId = null) else Selection(project.categoryId, project.id)
}

/** What a new task gets when it is added under this filter. */
fun preselection(filter: TodoFilter, data: TodoSnapshot): Selection {
    if (filter !is TodoFilter.In) return Selection()
    val category = data.categories.firstOrNull { it.id == filter.categoryId && !it.isSystem } ?: return Selection()
    return Selection(category.id, data.projects.firstOrNull { it.id == filter.projectId && it.categoryId == category.id }?.id)
}

fun projectsOf(projects: List<TodoProject>, categoryId: Long?) = projects.filter { it.categoryId == categoryId }.sortedBy { it.sortOrder }

fun nextFreeColor(categories: List<TodoCategory>): String {
    val used = categories.map { it.color }.toSet()
    return TodoPalette.keys.firstOrNull { it !in used } ?: TodoPalette.keys.elementAt(categories.size % TodoPalette.size)
}

/** The screen of the thing an automatic task is about. */
fun sourceHref(link: TodoLink): String? = when {
    link.id <= 0 -> null
    link.module == "cashflow" -> "/cashflow/invoices/${link.id}"
    link.module == "minor" -> "/minor/sprints/${link.id}"
    else -> null
}

internal data class HistoryDay(val date: LocalDate, val label: String, val items: List<TodoTask>)

internal fun historyDays(items: List<TodoTask>, today: LocalDate = Dates.today()): List<HistoryDay> =
    items.groupBy { Dates.day(it.completedAt) ?: today }.map { (date, tasks) ->
        val label = when (date) {
            today -> t("todo.history.today")
            today.minusDays(1) -> t("todo.history.yesterday")
            else -> dayLabel(date, withYear = date.year != today.year)
        }
        HistoryDay(date, label, tasks)
    }

internal fun movingAverage(values: List<Int>, radius: Int = 7): List<Float> = values.indices.map { at ->
    val around = values.subList(maxOf(0, at - radius), minOf(values.size, at + radius + 1))
    around.sum().toFloat() / around.size
}

private val LIST_LINE = Regex("^(\\s*)([-*]|\\d+[.)])( +)(.*)$")

/**
 * What Enter does while typing notes: a list goes on with the next bullet or number, and an empty item ends the list.
 * Gives the new text and the place of the cursor, or null when there is nothing special to do. [cursor] is right after
 * the typed line break.
 */
internal fun continueList(text: String, cursor: Int): Pair<String, Int>? {
    if (cursor < 1 || text.getOrNull(cursor - 1) != '\n') return null
    val start = text.lastIndexOf('\n', cursor - 2) + 1
    val (indent, mark, gap, content) = LIST_LINE.find(text.substring(start, cursor - 1))?.destructured ?: return null
    if (content.isBlank()) return text.removeRange(start, cursor) to start
    val next = mark.dropLast(1).toIntOrNull()?.let { "${it + 1}${mark.last()}" } ?: mark
    val lead = indent + next + gap
    return text.substring(0, cursor) + lead + text.substring(cursor) to cursor + lead.length
}

