package nl.sbase.pulse

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import nl.sbase.core.app.Core
import nl.sbase.core.net.Account
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.Change
import nl.sbase.core.store.bool
import nl.sbase.core.store.doc
import nl.sbase.core.store.string
import nl.sbase.core.text.t

object PulseDocs {
    private const val LIVE = 1_000L
    val users = doc<List<PulseUser>>("/pulse/users", MODULE, reduce = ::reduceUsers)
    val modules = doc<List<ModuleInfo>>("/pulse/modules", MODULE, freshForMs = 3_600_000)
    val glance = doc<Glance>("/pulse/glance", MODULE, freshForMs = LIVE)
    val stats = doc<Stats>("/pulse/stats", MODULE)
    val shutdown = doc<Shutdown>("/pulse/shutdown-schedule", MODULE, freshForMs = LIVE)
    val update = doc<SystemUpdate>("/pulse/system-update", MODULE, freshForMs = LIVE)

    /** The same address as the Minecraft module uses; only the names are read here. */
    val gameServers = doc<List<GameServer>>("/minecraft/servers", "minecraft")
}

/** Changes to an account. They replace a whole value, so sending one twice or late does no harm. */
object PulseChanges {
    fun email(user: PulseUser, email: String?) = change(user, "email", body("email" to email?.trim()?.lowercase()?.ifEmpty { null }))
    fun paused(user: PulseUser, paused: Boolean) = change(user, "status", body("isPaused" to paused))
    fun modules(user: PulseUser, modules: List<String>) = change(user, "modules", body("modules" to modules))
    fun servers(user: PulseUser, servers: List<String>) = change(user, "servers", body("servers" to servers))

    private fun change(user: PulseUser, what: String, body: kotlinx.serialization.json.JsonObject) = Change(
        MODULE, "user.$what", "PUT", "/pulse/users/${user.userId}/$what", body, merge = "user.$what.${user.userId}",
        label = t("pulse.app.didEdit", "name" to user.username),
    )
}

fun reduceUsers(rows: List<PulseUser>?, change: Change): List<PulseUser>? {
    if (rows == null || change.module != MODULE || !change.kind.startsWith("user.")) return rows
    val id = change.id("users") ?: return rows
    change.answer?.let { answer ->
        val saved = runCatching { AppJson.decodeFromJsonElement(PulseUser.serializer(), answer) }.getOrNull()
        if (saved != null) return rows.map { if (it.userId == id) saved else it }
    }
    val sent = change.body ?: return rows
    fun texts(name: String) = (sent[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
    return rows.map { user ->
        if (user.userId != id) user
        else when (change.kind) {
            "user.email" -> user.copy(email = sent.string("email"))
            "user.status" -> user.copy(isPaused = if (sent.bool("isPaused") == true) 1 else 0)
            "user.modules" -> user.copy(modules = texts("modules"))
            "user.servers" -> user.copy(mcServers = texts("servers"))
            else -> user
        }
    }
}

fun List<String>.toggled(value: String) = if (value in this) this - value else this + value

/** What only makes sense on the live server. */
class PulseApi(private val core: Core) {
    suspend fun createUser(username: String, email: String, password: String): PulseUser {
        val sent = body("username" to username.trim(), "email" to email.trim(), "password" to password)
        val created = core.api.call<PulseUser>("POST", "/pulse/users", sent)
        core.store.peek(PulseDocs.users)?.let { rows -> core.store.put(PulseDocs.users, listOf(created) + rows.filter { it.userId != created.userId }) }
        core.store.invalidate(MODULE)
        return created
    }

    suspend fun schedule(time: String) = shutdown("", body("time" to time))
    suspend fun schedule(enabled: Boolean) = shutdown("", body("enabled" to enabled))
    suspend fun block(blocked: Boolean) = shutdown(if (blocked) "/block" else "/unblock", null)

    private suspend fun shutdown(path: String, sent: kotlinx.serialization.json.JsonObject?) {
        core.store.put(PulseDocs.shutdown, core.api.call<Shutdown>("POST", "/pulse/shutdown-schedule$path", sent))
    }

    suspend fun startUpdate() {
        try {
            core.store.put(PulseDocs.update, core.api.call<SystemUpdate>("POST", "/pulse/system-update"))
        } finally {
            core.store.refresh(PulseDocs.update)
        }
    }

    suspend fun reboot() {
        core.api.request("POST", "/pulse/reboot", readTimeoutSeconds = 120)
    }

    suspend fun shutDownNow() {
        core.api.request("POST", "/pulse/shutdown-now", readTimeoutSeconds = 120)
    }

    /** The answer carries a session of the other user; asking who that is moves the whole app to that account. */
    suspend fun impersonate(userId: Long): Account {
        core.api.request("POST", "/pulse/users/$userId/impersonate")
        return core.api.me()
    }

    suspend fun stopImpersonating(): Account {
        core.api.request("POST", "/auth/stop-impersonate")
        return core.api.me()
    }
}
