package nl.sbase.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.app.App
import nl.sbase.app.AppLock
import nl.sbase.core.app.Core
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Look
import nl.sbase.todo.TodoDocs
import nl.sbase.workout.WorkoutDocs

/**
 * Keeps the widgets equal to the data for as long as the process lives. A change, a sync, the login, the lock and a new
 * day all redraw them. Without widgets on the home screen nothing is watched.
 */
class Surfaces(private val context: Context, private val core: Core) {
    private val todoUsed = MutableStateFlow(false)
    private val sportUsed = MutableStateFlow(false)
    private val day = MutableStateFlow(Dates.today())
    private val locked = AppLock.watchOn(context)

    val todo: StateFlow<Face<TodoBoard>?> = faces(core, "todo", TodoDocs.snapshot, todoUsed, locked, day, ::todoBoard)
        .stateIn(core.scope, SharingStarted.Eagerly, null)
    val sport: StateFlow<Face<SportBoard>?> = faces(core, "workout", WorkoutDocs.activity, sportUsed, locked, day, ::sportBoard)
        .stateIn(core.scope, SharingStarted.Eagerly, null)

    fun start() {
        check()
        todo.filterNotNull().onEach { redraw(TodoWidget()) }.launchIn(core.scope)
        sport.filterNotNull().onEach { redraw(SportWidget()) }.launchIn(core.scope)
        Look.changes.drop(1).onEach {
            if (todoUsed.value) redraw(TodoWidget())
            if (sportUsed.value) redraw(SportWidget())
        }.launchIn(core.scope)
    }

    private suspend fun redraw(widget: GlanceAppWidget) {
        try {
            widget.updateAll(context)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            android.util.Log.e("Surfaces", "Could not redraw a widget", error)
        }
    }

    /** Looks which widgets there are and which day it is. */
    fun check() {
        val manager = context.getSystemService(AppWidgetManager::class.java) ?: return
        fun used(receiver: Class<*>) = manager.getAppWidgetIds(ComponentName(context, receiver))?.isNotEmpty() == true
        day.value = Dates.today()
        todoUsed.value = used(TodoWidgetReceiver::class.java)
        sportUsed.value = used(SportWidgetReceiver::class.java)
        if (todoUsed.value) redrawAtMidnight(TodoWidgetReceiver::class.java)
        if (sportUsed.value) redrawAtMidnight(SportWidgetReceiver::class.java)
    }

    /** "Today" means something else tomorrow. The alarm does not wake the phone. */
    private fun redrawAtMidnight(receiver: Class<*>) {
        val ids = context.getSystemService(AppWidgetManager::class.java).getAppWidgetIds(ComponentName(context, receiver))
        val intent = Intent(context, receiver).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        context.getSystemService(AlarmManager::class.java).setWindow(AlarmManager.RTC, midnightAfter(Dates.today()), TEN_MINUTES, pending)
    }

    private companion object {
        const val TEN_MINUTES = 10L * 60 * 1000
    }
}

internal fun midnightAfter(day: LocalDate): Long = day.plusDays(1).atStartOfDay(Dates.zone).toInstant().toEpochMilli()

internal val Context.surfaces: Surfaces get() = (applicationContext as App).surfaces

/** What there is to show now. It comes from the phone, so the wait is short; a widget without an answer shows nothing. */
internal suspend fun <T> StateFlow<Face<T>?>.now(): Face<T> = withTimeoutOrNull(4_000) { filterNotNull().first() } ?: Face.Waiting
