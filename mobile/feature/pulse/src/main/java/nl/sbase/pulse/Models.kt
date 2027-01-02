package nl.sbase.pulse

import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates

const val MODULE = "pulse"

@Serializable
data class PulseUser(
    val userId: Long,
    val username: String = "",
    val email: String? = null,
    val isPaused: Int = 0,
    val lastLoginAt: String? = null,
    val createdAt: String? = null,
    val modules: List<String> = emptyList(),
    val mcServers: List<String> = emptyList(),
) {
    val paused get() = isPaused == 1
}

@Serializable
data class ModuleInfo(val moduleId: Long = 0, val moduleName: String, val moduleAlias: String? = null, val description: String? = null)

@Serializable
data class Glance(
    val totalUsers: Int = 0,
    val pausedUsers: Int = 0,
    val memoryPercent: Int = 0,
    val loadPercent: Int = 0,
    val uptimeSeconds: Long = 0,
)

@Serializable
data class Stats(val totalUsers: Int = 0, val activeUsers: Int = 0, val pausedUsers: Int = 0, val totalPermissions: Int = 0)

@Serializable
data class PowerRequest(val action: String = "", val failed: Boolean = false)

@Serializable
data class Shutdown(
    val enabled: Boolean = false,
    val time: String = "01:00",
    val isBlocked: Boolean = false,
    val powerRequest: PowerRequest? = null,
    val nextShutdownAt: String? = null,
    val minutesUntilShutdown: Long? = null,
) {
    fun minutesLeft(now: Instant): Long = Dates.moment(nextShutdownAt)?.let { Duration.between(now, it).toMinutes().coerceAtLeast(0) } ?: minutesUntilShutdown ?: 0
}

@Serializable
data class Progress(val current: Int = 0, val total: Int = 0)

@Serializable
data class SystemUpdate(
    val status: String = "idle",
    val phase: String? = null,
    val progress: Progress? = null,
    val finishedAt: String? = null,
    val log: List<String> = emptyList(),
    val error: String? = null,
) {
    val isRunning get() = status == "running"
}

@Serializable
data class GameServer(val slug: String, val displayName: String = "")

/** Ported from `backend/src/shared/pulse.ts`. */
val UPDATE_STEPS = listOf(
    "repositories" to "Repositories laden", "resolving" to "Afhankelijkheden oplossen", "downloading" to "Downloaden", "installing" to "Installeren",
    "cleanup" to "Opruimen", "verifying" to "Verifiëren", "complete" to "Klaar",
)

fun waitingTime(totalMinutes: Long): String {
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours == 0L -> t("pulse.shutdown.minutes", "minutes" to minutes)
        minutes == 0L -> t("pulse.shutdown.hours", "hours" to hours)
        else -> t("pulse.shutdown.hoursMinutes", "hours" to hours, "minutes" to minutes)
    }
}

fun uptime(seconds: Long): String {
    val days = seconds / 86_400
    val hours = seconds % 86_400 / 3_600
    return when {
        days > 0 -> t("pulse.app.daysHours", "days" to days, "hours" to hours)
        hours > 0 -> t("pulse.app.hours", "hours" to hours)
        else -> t("pulse.shutdown.minutes", "minutes" to seconds / 60)
    }
}

/** As `Intl.RelativeTimeFormat` says it in Dutch, which the web app uses. */
fun lastSeen(value: String?, now: Instant): String {
    val moment = Dates.moment(value) ?: return value?.ifBlank { null } ?: t("Never")
    val seconds = Duration.between(moment, now).seconds.coerceAtLeast(0)
    fun count(unit: Int) = (seconds.toDouble() / unit).roundToInt()
    fun words(key: String, count: Int) = t("pulse.app.$key", "count" to count)
    return when {
        seconds < 60 -> t("pulse.app.now")
        seconds < HOUR -> count(60).let { words(if (it == 1) "minuteAgo" else "minutesAgo", it) }
        seconds < DAY -> words("hoursAgo", count(HOUR))
        seconds < 30 * DAY -> count(DAY).let { words(if (it == 1) "dayAgo" else if (it == 2) "twoDaysAgo" else "daysAgo", it) }
        seconds < 365 * DAY -> count(30 * DAY).let { words(if (it == 1) "monthAgo" else "monthsAgo", it) }
        else -> count(365 * DAY).let { words(if (it == 1) "yearAgo" else "yearsAgo", it) }
    }
}

private const val HOUR = 3_600
private const val DAY = 24 * HOUR

/** Who was there last comes first. */
fun List<PulseUser>.found(query: String): List<PulseUser> {
    val text = query.trim().lowercase(Locale.ROOT)
    return filter { text in it.username.lowercase(Locale.ROOT) || it.email?.lowercase(Locale.ROOT)?.contains(text) == true }
        .sortedWith(compareByDescending<PulseUser> { Dates.moment(it.lastLoginAt) ?: Instant.MIN }.thenBy { it.username })
}

private val EMAIL = Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
const val USERNAME_MAX = 50
const val PASSWORD_MIN = 8

/** What is wrong with the address, as the key of a text. */
fun emailProblem(email: String): String? = if (email.trim().length <= 254 && EMAIL.matches(email.trim())) null else "pulse.emailInvalid"
