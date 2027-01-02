package nl.sbase.dashboard

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import nl.sbase.core.app.AppModule
import nl.sbase.core.app.Modules
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Numbers
import nl.sbase.todo.TodoCategory
import nl.sbase.todo.TodoSnapshot
import nl.sbase.todo.TodoTask
import nl.sbase.todo.listSummary
import nl.sbase.workout.DayKind

// Port of greeting.ts, signals.ts, week-logic.ts and shortcuts.ts, and of `sortByUrgency` of the backend.

fun greetingKey(now: Instant): String = when (now.atZone(Dates.zone).hour) {
    in 0..5 -> "dashboard.greeting.night"
    in 6..11 -> "dashboard.greeting.morning"
    in 12..17 -> "dashboard.greeting.afternoon"
    else -> "dashboard.greeting.evening"
}

fun capital(text: String) = text.replaceFirstChar { it.uppercase(Dates.dutch) }

/** "x.one" for exactly one, otherwise "x.many" with the count filled in. */
fun plural(key: String, count: Int): String = t("$key.${if (count == 1) "one" else "many"}", "count" to count)

fun signedMoney(cents: Long): String = (if (cents > 0) "+" else "") + Numbers.euro(cents)

@Immutable
data class Signal(val module: String, val text: String, val urgent: Boolean)

private const val SHOW_AND_GROW_NOTICE_DAYS = 7

/** The few things worth mentioning under the greeting; urgent ones first. */
fun signalsFrom(glances: Glances): List<Signal> = buildList {
    val (todo, cashflow) = glances.todo to glances.cashflow
    fun add(module: String, text: String, urgent: Boolean = false) = add(Signal(module, text, urgent))
    if (todo != null && todo.overdue > 0) add("todo", plural("dashboard.signal.tasksOverdue", todo.overdue), true)
    if (cashflow != null && cashflow.overdueCount > 0) add("cashflow", plural("dashboard.signal.invoicesOverdue", cashflow.overdueCount), true)
    if (cashflow?.korLevel == "over") add("cashflow", t("dashboard.signal.korOver"), true)
    if (todo != null && todo.today > 0) add("todo", plural("dashboard.signal.tasksToday", todo.today))
    if (cashflow?.korLevel == "near") add("cashflow", t("dashboard.signal.korNear"))
    val days = glances.minor?.daysUntilShowAndGrow
    if (days != null && days in 0..SHOW_AND_GROW_NOTICE_DAYS) {
        add("minor", if (days == 0) t("dashboard.signal.showAndGrowToday") else plural("dashboard.signal.showAndGrow", days))
    }
    val players = glances.minecraft?.servers.orEmpty().sumOf { it.players }
    if (players > 0) add("minecraft", plural("dashboard.signal.players", players))
    val moments = glances.photos?.suggestions ?: 0
    if (moments > 0) add("photos", plural("dashboard.signal.moments", moments))
}

fun dayKind(day: WeekDay, workout: WorkoutGlance): DayKind {
    val sport = workout.sports.any { it.date == day.date }
    return if (day.count > 0) { if (sport) DayKind.Both else DayKind.Workout } else if (sport) DayKind.Sport else DayKind.Rest
}

/** What is due first, then flagged, then the rest in their own order. */
fun <T> List<T>.sortedByUrgency(today: String, task: (T) -> TaskGlance): List<T> {
    fun due(item: T) = task(item).dueDate?.takeIf { it <= today }
    return sortedWith(compareBy({ if (due(it) != null) 0 else if (task(it).flagged) 1 else 2 }, { due(it).orEmpty() }))
}

/** A task on the start page, with all that is needed to complete it and to take that back. */
@Immutable
data class TodoLine(val task: TodoTask, val color: String?, val category: TodoCategory? = null)

/** The tasks that come first, from everything that is on the phone: exact, also without a connection. */
fun todoLines(data: TodoSnapshot, today: LocalDate): List<TodoLine> {
    val categories = data.categories.associateBy { it.id }
    return data.tasks.sortedByUrgency(today.toString()) { TaskGlance(it.id, "", it.dueDate, it.flagged) }.take(MAX_TASKS)
        .map { TodoLine(it, categories[it.categoryId]?.color, categories[it.categoryId]) }
}

fun todoGlance(data: TodoSnapshot, lines: List<TodoLine>, today: LocalDate): TodoGlance {
    val summary = listSummary(data.tasks, today)
    return TodoGlance(summary.open, summary.overdue, summary.today, lines.map { TaskGlance(it.task.id, it.task.title, it.task.dueDate, it.task.flagged, it.color) })
}

fun TaskGlance.line() = TodoLine(TodoTask(id, title, dueDate = dueDate, flagged = flagged), color)

private const val MAX_TASKS = 10

@Immutable
data class Command(val id: String, val module: AppModule?, val label: String, val hint: String, val href: String) {
    val isModule get() = module?.id == id
}

private val SHORTCUTS = listOf(
    Triple("todo", "todo.add", "/todo?add=1"),
    Triple("finance", "dashboard.shortcut.subscriptions", "/finance/subscriptions"),
    Triple("workout", "Quick start", "/workouts/session/quick"),
    Triple("workout", "dashboard.shortcut.workoutHistory", "/workouts/history"),
    Triple("workout", "dashboard.shortcut.body", "/workouts/body"),
    Triple("workout", "dashboard.shortcut.newTemplate", "/workouts/new"),
    Triple("cashflow", "dashboard.shortcut.newInvoice", "/cashflow/invoices/new"),
    Triple("cashflow", "dashboard.shortcut.invoices", "/cashflow/invoices"),
    Triple("cashflow", "dashboard.shortcut.expenses", "/cashflow/expenses"),
    Triple("cashflow", "dashboard.shortcut.clients", "/cashflow/clients"),
    Triple("recipes", "dashboard.shortcut.newRecipe", "/recipes/new"),
    Triple("recipes", "dashboard.shortcut.wines", "/recipes/wines"),
    Triple("recipes", "dashboard.shortcut.newWine", "/recipes/wines/new"),
    Triple("minor", "dashboard.shortcut.stories", "/minor/stories"),
    Triple("minor", "dashboard.shortcut.sprints", "/minor/sprints"),
    Triple("minor", "dashboard.shortcut.peerHelp", "/minor/peer-help"),
    Triple("photos", "dashboard.shortcut.photosPeople", "/photos/people"),
    Triple("photos", "dashboard.shortcut.photosMap", "/photos/map"),
    Triple("photos", "dashboard.shortcut.photosDevices", "/photos/devices"),
    Triple("resume", "dashboard.shortcut.profile", "/resume/profile"),
    Triple("resume", "dashboard.shortcut.experience", "/resume/experience"),
)

/** Everything that the search can open: the modules of the user first, then pages inside them, then the app itself. */
fun commandsFor(modules: List<AppModule>): List<Command> =
    modules.map { Command(it.id, it, it.title, it.subtitle, it.href) } +
        SHORTCUTS.mapNotNull { (id, key, href) -> modules.firstOrNull { it.id == id }?.let { Command(href, it, t(key), it.title, href) } } +
        listOf("/settings" to "dashboard.app.settings", "/sync" to "dashboard.app.sync").map { (href, key) -> Command(href, null, t(key), "S-Base", href) }

private val MARKS = Regex("\\p{M}+")
private val IGNORED = Regex("[ \\-/]")

internal fun plainText(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").replace(IGNORED, "").lowercase()

/** Every word must occur in the label or hint; without a query only the modules are listed. */
fun filterCommands(commands: List<Command>, query: String): List<Command> {
    val words = query.split(Regex("\\s+")).map(::plainText).filter { it.isNotEmpty() }
    if (words.isEmpty()) return commands.filter { it.isModule }
    val (first, rest) = commands.filter { command -> plainText("${command.label} ${command.hint}").let { text -> words.all { it in text } } }
        .partition { plainText(it.label).startsWith(words[0]) }
    return first + rest
}

fun openModules(permissions: List<String>) = Modules.all.filter { module -> module.permissions.any { it in permissions } }

/** A task that was completed or opened again on the start page, and the place it had then. */
@Immutable
data class TouchedLine(val line: TodoLine, val index: Int, val done: Boolean)

/** The tasks with the touched ones still at their place, although completing them took them off the list. */
fun withTouched(lines: List<TodoLine>, touched: Map<Long, TouchedLine>): List<TodoLine> {
    if (touched.isEmpty()) return lines
    val result = lines.filterTo(mutableListOf()) { it.task.id !in touched }
    for (kept in touched.values.sortedBy { it.index }) result.add(kept.index.coerceIn(0, result.size), kept.line)
    return result
}
