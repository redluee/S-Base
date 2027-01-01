package nl.sbase.app.widget

import java.time.LocalDate
import java.time.format.TextStyle
import nl.sbase.core.app.Core
import nl.sbase.core.ui.Dates
import nl.sbase.workout.ActivityHistory
import nl.sbase.workout.DayKind
import nl.sbase.workout.Sport
import nl.sbase.workout.SportDay
import nl.sbase.workout.WorkoutChanges
import nl.sbase.workout.WorkoutDocs
import nl.sbase.workout.byDay
import nl.sbase.workout.kindOf
import nl.sbase.workout.lastUsedSport

data class DayMark(val letter: String, val kind: DayKind, val isToday: Boolean)

/** [sport] is the one that was logged last, [done] tells whether that was today. */
data class SportBoard(val days: List<DayMark>, val sport: Sport?, val done: Boolean) {
    val active get() = days.count { it.kind != DayKind.Rest }
}

/** The last seven days, today at the end. */
internal fun sportBoard(data: ActivityHistory, today: LocalDate): SportBoard {
    val byDay = data.byDay()
    val days = (6L downTo 0L).map { today.minusDays(it) }.map { day ->
        DayMark(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Dates.dutch), kindOf(byDay[day]), day == today)
    }
    val sport = data.lastUsedSport()
    return SportBoard(days, sport, sport != null && SportDay(today.toString(), sport.sportId) in data.sportDays)
}

/** Logs a sport for today, or takes that back. Doing the same twice changes nothing. */
internal suspend fun setSportToday(core: Core, locked: Boolean, sportId: Long, done: Boolean): Boolean {
    if (isClosed(core.session.account, locked, "workout")) return false
    core.store.open(core.session.owner)
    val id = core.store.currentId(sportId)
    val data = core.store.peek(WorkoutDocs.activity) ?: return false
    val sport = data.visibleSports.firstOrNull { it.sportId == id } ?: return false
    val today = Dates.today()
    if ((SportDay(today.toString(), id) in data.sportDays) == done) return false
    core.store.submit(if (done) WorkoutChanges.logSport(id, sport.name, today) else WorkoutChanges.unlogSport(id, sport.name, today))
    return true
}
