package nl.sbase.workout

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import nl.sbase.core.ui.Dates

// Port of `(main)/activity/activity-logic.ts`.

enum class DayKind { Rest, Workout, Sport, Both }

/** All activity, only workouts, or one sport. */
sealed interface ActivityFilter {
    data object All : ActivityFilter
    data object Workouts : ActivityFilter
    data class One(val sportId: Long) : ActivityFilter
}

class ActivityDay(val workouts: List<WorkoutDay>, val sportIds: List<Long>)

fun ActivityHistory.byDay(): Map<LocalDate, ActivityDay> {
    val workoutsOn = workouts.groupBy { Dates.day(it.date) }
    val sportsOn = sportDays.groupBy({ Dates.day(it.date) }, { it.sportId })
    return (workoutsOn.keys + sportsOn.keys).filterNotNull().associateWith { ActivityDay(workoutsOn[it].orEmpty(), sportsOn[it].orEmpty()) }
}

fun kindOf(day: ActivityDay?, filter: ActivityFilter = ActivityFilter.All): DayKind {
    if (day == null) return DayKind.Rest
    val workout = day.workouts.isNotEmpty() && (filter is ActivityFilter.All || filter is ActivityFilter.Workouts)
    val sport = when (filter) {
        ActivityFilter.All -> day.sportIds.isNotEmpty()
        ActivityFilter.Workouts -> false
        is ActivityFilter.One -> filter.sportId in day.sportIds
    }
    return if (workout && sport) DayKind.Both else if (workout) DayKind.Workout else if (sport) DayKind.Sport else DayKind.Rest
}

fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Weeks of seven days from Monday; null is a day outside the range. [year] null is the last twelve months. */
fun weekColumns(year: Int?, today: LocalDate): List<List<LocalDate?>> {
    val end = if (year == null) today else minOf(LocalDate.of(year, 12, 31), today)
    val start = if (year == null) weekStart(today).minusWeeks(52) else LocalDate.of(year, 1, 1)
    return generateSequence(weekStart(start)) { it.plusWeeks(1) }.takeWhile { it <= end }
        .map { monday -> List(7) { monday.plusDays(it.toLong()) }.map { day -> day.takeIf { it in start..end } } }.toList()
}

fun yearsWith(days: Map<LocalDate, ActivityDay>, today: LocalDate): List<Int> = (days.keys.map { it.year } + today.year).distinct().sortedDescending()

/** Weeks in a row with something in them, now and at most. A week that has only just started does not break the run. */
fun weekStreaks(days: Map<LocalDate, ActivityDay>, filter: ActivityFilter, today: LocalDate): Pair<Int, Int> {
    val active = days.filterValues { kindOf(it, filter) != DayKind.Rest }.keys.map(::weekStart).toSortedSet()
    var longest = 0
    var run = 0
    var previous: LocalDate? = null
    for (week in active) {
        run = if (previous?.plusWeeks(1) == week) run + 1 else 1
        longest = maxOf(longest, run)
        previous = week
    }
    var week = weekStart(today)
    if (week !in active) week = week.minusWeeks(1)
    var current = 0
    while (week in active) {
        current++
        week = week.minusWeeks(1)
    }
    return current to longest
}

fun weeklyCounts(columns: List<List<LocalDate?>>, days: Map<LocalDate, ActivityDay>, filter: ActivityFilter): List<Int> =
    columns.map { week -> week.count { it != null && kindOf(days[it], filter) != DayKind.Rest } }

/** The sport that was logged last, which is the likely one for today. */
fun ActivityHistory.lastUsedSport(): Sport? {
    val last = sportDays.maxByOrNull { it.date }?.sportId
    return visibleSports.firstOrNull { it.sportId == last } ?: visibleSports.firstOrNull()
}
