package nl.sbase.dashboard

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import nl.sbase.core.ui.Dates
import nl.sbase.workout.SessionItem
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.TemplateItem
import nl.sbase.workout.weekStart

// The types of `backend/src/types/dashboard.ts`.

/** What one module has to say on the start page. */
@Immutable
sealed interface Glance

@Immutable
@Serializable
data class TaskGlance(val id: Long, val title: String, val dueDate: String? = null, val flagged: Boolean = false, val color: String? = null)

@Immutable
@Serializable
data class TodoGlance(val open: Int = 0, val overdue: Int = 0, val today: Int = 0, val tasks: List<TaskGlance> = emptyList()) : Glance

@Immutable
@Serializable
data class WeekDay(val date: String, val count: Int = 0)

@Immutable
@Serializable
data class WorkoutGlance(
    val active: SessionItem? = null,
    val week: List<WeekDay> = emptyList(),
    val sports: List<SportDay> = emptyList(),
    /** Includes hidden sports, which the sport days may still refer to. */
    val sportList: List<Sport> = emptyList(),
    val lastSportId: Long? = null,
    val templates: List<TemplateItem> = emptyList(),
) : Glance {
    /** Monday to Sunday of the week of [today], also when the server was last asked in another week. */
    fun weekOf(today: LocalDate): List<WeekDay> {
        val known = week.associateBy { it.date }
        return List(7) { weekStart(today).plusDays(it.toLong()).toString() }.map { known[it] ?: WeekDay(it) }
    }

    fun sport(id: Long?) = sportList.firstOrNull { it.sportId == id }
}

@Immutable
@Serializable
data class SprintGlance(val id: Long, val name: String, val startDate: String, val endDate: String)

@Immutable
@Serializable
data class MinorGlance(val sprint: SprintGlance? = null, val progress: Float = 0f, val daysUntilShowAndGrow: Int? = null) : Glance {
    /** As it is on [today], when the server said this on [asked]. */
    fun on(today: LocalDate, asked: LocalDate): MinorGlance {
        val later = ChronoUnit.DAYS.between(asked, today).toInt()
        val start = Dates.day(sprint?.startDate)
        val end = Dates.day(sprint?.endDate)
        if (later <= 0 || start == null || end == null) return this
        val length = ChronoUnit.DAYS.between(start, end).coerceAtLeast(1)
        return copy(
            progress = (ChronoUnit.DAYS.between(start, today).toFloat() / length).coerceIn(0f, 1f),
            daysUntilShowAndGrow = daysUntilShowAndGrow?.minus(later),
        )
    }
}

@Immutable
@Serializable
data class FinanceGlance(val totalCents: Long? = null, val changeCents: Long? = null, val history: List<Long> = emptyList()) : Glance

@Immutable
@Serializable
data class PaidMonth(val month: String, val paid: Double = 0.0)

@Immutable
@Serializable
data class CashflowGlance(
    val openTotal: Double = 0.0,
    val openCount: Int = 0,
    val overdueCount: Int = 0,
    val paidTotal: Double = 0.0,
    val korLevel: String = "ok",
    val months: List<PaidMonth> = emptyList(),
) : Glance

@Immutable
@Serializable
data class ListGlance(val id: String, val name: String, val kind: String = "", val color: String? = null, val icon: String? = null, val count: Int = 0)

@Immutable
@Serializable
data class ListsGlance(val total: Int = 0, val lists: List<ListGlance> = emptyList()) : Glance

@Immutable
@Serializable
data class Poster(val tconst: String, val title: String, val posterPath: String? = null)

@Immutable
@Serializable
data class MoviesGlance(val watchlist: Int = 0, val watchedThisYear: Int = 0, val posters: List<Poster> = emptyList()) : Glance

@Immutable
@Serializable
data class Suggestion(val id: Long, val name: String, val kitchen: String? = null, val cookingTime: Int? = null)

@Immutable
@Serializable
data class RecipesGlance(val recipes: Int = 0, val wines: Int = 0, val toTry: Int = 0, val suggestion: Suggestion? = null) : Glance

@Immutable
@Serializable
data class ServerGlance(val slug: String, val name: String, val online: Boolean = false, val players: Int = 0)

@Immutable
@Serializable
data class MinecraftGlance(val servers: List<ServerGlance> = emptyList()) : Glance

@Immutable
@Serializable
data class ResumeEntry(val id: Long, val name: String, val updatedAt: String = "")

@Immutable
@Serializable
data class ResumeGlance(val count: Int = 0, val latest: ResumeEntry? = null) : Glance

@Immutable
@Serializable
data class PulseGlance(
    val totalUsers: Int = 0,
    val pausedUsers: Int = 0,
    val memoryPercent: Int = 0,
    val loadPercent: Int = 0,
    val uptimeSeconds: Long = 0,
) : Glance

@Immutable
@Serializable
data class Moment(val id: String, val title: String? = null, val count: Int = 0, val coverId: String? = null)

@Immutable
@Serializable
data class PhotosGlance(val assets: Int = 0, val suggestions: Int = 0, val latest: Moment? = null) : Glance

/** The answer of `GET /api/dashboard`; a module that the user may not open, or that failed, is left out. */
@Immutable
@Serializable
data class Glances(
    val todo: TodoGlance? = null,
    val workout: WorkoutGlance? = null,
    val minor: MinorGlance? = null,
    val finance: FinanceGlance? = null,
    val cashflow: CashflowGlance? = null,
    val lists: ListsGlance? = null,
    val movies: MoviesGlance? = null,
    val recipes: RecipesGlance? = null,
    val resume: ResumeGlance? = null,
    val minecraft: MinecraftGlance? = null,
    val pulse: PulseGlance? = null,
    val photos: PhotosGlance? = null,
) {
    fun of(module: String): Glance? = when (module) {
        "todo" -> todo
        "workout" -> workout
        "minor" -> minor
        "finance" -> finance
        "cashflow" -> cashflow
        "lists" -> lists
        "movies" -> movies
        "recipes" -> recipes
        "resume" -> resume
        "minecraft" -> minecraft
        "pulse" -> pulse
        "photos" -> photos
        else -> null
    }
}
