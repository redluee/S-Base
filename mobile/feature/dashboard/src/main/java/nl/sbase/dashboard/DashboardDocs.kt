package nl.sbase.dashboard

import kotlinx.serialization.json.JsonObject
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.Store
import nl.sbase.core.store.bool
import nl.sbase.core.store.doc
import nl.sbase.core.store.string
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.todo.TodoChanges
import nl.sbase.todo.TodoTask
import nl.sbase.workout.Session
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.weekStart

object DashboardDocs {
    const val MODULE = "dashboard"

    /**
     * A glance per module. Every module can change it; here it follows tasks, sports and the running workout, because those
     * are certain. The rest is what the server said last.
     */
    val glances: Doc<Glances> = doc("/dashboard", MODULE, Store.ANY) { value, change -> value?.let { reduceGlances(it, change) } }

    val layout: Doc<DashboardLayout> = doc("/dashboard/layout", MODULE) { value, change ->
        if (change.kind == LAYOUT_SAVE) change.body?.let { AppJson.decodeFromJsonElement(DashboardLayout.serializer(), it) } ?: value else value
    }

    const val LAYOUT_SAVE = "layout.save"

    /** The whole layout; only the last of several unsent ones goes out. */
    fun saveLayout(layout: DashboardLayout) = Change(
        MODULE, LAYOUT_SAVE, "PUT", "/dashboard/layout",
        AppJson.encodeToJsonElement(DashboardLayout.serializer(), layout) as JsonObject, merge = "layout", label = t("dashboard.layout.edit"),
    )
}

internal fun reduceGlances(value: Glances, change: Change): Glances = when (change.module) {
    TodoChanges.MODULE -> value.todo?.let { value.copy(todo = reduceTodo(it, change)) } ?: value
    WorkoutDocs.MODULE -> value.workout?.let { value.copy(workout = reduceWorkout(it, change)) } ?: value
    else -> value
}

private fun TodoGlance.counting(dueDate: String?, step: Int): TodoGlance {
    val today = Dates.today().toString()
    return copy(
        overdue = if (dueDate != null && dueDate < today) (overdue + step).coerceAtLeast(0) else overdue,
        today = if (dueDate == today) (this.today + step).coerceAtLeast(0) else this.today,
    )
}

private fun TodoGlance.with(task: TaskGlance) = copy(tasks = (listOf(task) + tasks.filter { it.id != task.id }).sortedByUrgency(Dates.today().toString()) { it })

internal fun reduceTodo(value: TodoGlance, change: Change): TodoGlance {
    val id = change.id("tasks")
    val known = value.tasks.firstOrNull { it.id == id }
    val kept = (change.args?.get("task") as? JsonObject)?.let { AppJson.decodeFromJsonElement(TodoTask.serializer(), it) }
    return when (change.kind) {
        TodoChanges.TASK_CREATE -> {
            val task = TaskGlance(change.newId ?: return value, change.body?.string("title").orEmpty(), change.body?.string("dueDate"))
            value.with(task).copy(open = value.open + 1).counting(task.dueDate, 1)
        }
        TodoChanges.TASK_COMPLETE, TodoChanges.TASK_DELETE ->
            value.copy(open = (value.open - 1).coerceAtLeast(0), tasks = value.tasks.filter { it.id != id }).counting(known?.dueDate ?: kept?.dueDate, -1)
        TodoChanges.TASK_UNCOMPLETE, TodoChanges.TASK_UNDELETE, TodoChanges.TASK_RESTORE -> {
            val open = value.copy(open = value.open + 1)
            if (kept == null) open
            else open.with(TaskGlance(kept.id, kept.title, kept.dueDate, kept.flagged, kept.categoryColor)).counting(kept.dueDate, 1)
        }
        TodoChanges.TASK_UPDATE -> {
            val next = known?.copy(
                title = change.body?.string("title") ?: known.title,
                dueDate = if (change.has("dueDate")) change.body?.string("dueDate") else known.dueDate,
                flagged = change.body?.bool("flagged") ?: known.flagged,
            ) ?: return value
            value.copy(tasks = value.tasks.map { if (it.id == id) next else it }.sortedByUrgency(Dates.today().toString()) { it })
                .counting(known.dueDate, -1).counting(next.dueDate, 1)
        }
        else -> value
    }
}

internal fun reduceWorkout(value: WorkoutGlance, change: Change): WorkoutGlance {
    val sportId = change.id("sports")
    val day = change.pathValue("sport-days")
    return when (change.kind) {
        "sport.log", "sport.unlog" -> {
            val entry = SportDay(day ?: return value, change.pathValue(day)?.toLongOrNull() ?: return value)
            val others = value.sports - entry
            if (change.kind == "sport.unlog") return value.copy(sports = others, lastSportId = others.lastOrNull()?.sportId ?: value.lastSportId)
            if (others.size != value.sports.size) return value
            val from = Dates.today().let { minOf(weekStart(it), it.minusDays(6)) }.toString()
            val before = others.takeWhile { it.date <= entry.date }
            value.copy(
                sports = if (entry.date < from) others else before + entry + others.drop(before.size),
                lastSportId = if (before.size == others.size) entry.sportId else value.lastSportId,
            )
        }
        "sport.create" -> {
            val sport = Sport(change.newId ?: return value, change.body?.string("name").orEmpty(), change.body?.string("icon") ?: "other")
            value.copy(sportList = value.sportList.filter { it.sportId != sport.sportId } + sport)
        }
        "sport.edit" -> value.changing(sportId) { it.copy(name = change.body?.string("name") ?: it.name, icon = change.body?.string("icon") ?: it.icon) }
        "sport.remove" -> value.changing(sportId) { it.copy(hidden = true) }
            .let { next -> if (next.lastSportId == sportId) next.copy(lastSportId = next.sports.lastOrNull { next.sport(it.sportId)?.hidden == false }?.sportId) else next }
        "session.start" -> value.copy(active = change.session()?.let { it.copy(sessionId = change.newId ?: it.sessionId).item() } ?: value.active)
        "session.save" -> {
            val active = value.active?.takeIf { it.sessionId == change.id("sessions") } ?: return value
            val session = change.session()?.copy(sessionId = active.sessionId) ?: return value
            val done = Dates.day(session.completedAt)?.toString() ?: return value.copy(active = session.item())
            val week = if (value.week.any { it.date == done }) value.week else value.week + WeekDay(done)
            value.copy(active = null, week = week.map { if (it.date == done) it.copy(count = it.count + 1) else it })
        }
        "session.delete" -> if (value.active?.sessionId == change.id("sessions")) value.copy(active = null) else value
        else -> value
    }
}

private fun Change.session(): Session? = args?.get("session")?.let { AppJson.decodeFromJsonElement(Session.serializer(), it) }

private fun WorkoutGlance.changing(id: Long?, edit: (Sport) -> Sport) = copy(sportList = sportList.map { if (it.sportId == id) edit(it) else it })
