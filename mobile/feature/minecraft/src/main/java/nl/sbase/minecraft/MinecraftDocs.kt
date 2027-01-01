package nl.sbase.minecraft

import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import nl.sbase.core.app.Core
import nl.sbase.core.net.Account
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.doc

/** What the phone remembers of the servers, so the last known state can be shown without a connection. */
object MinecraftDocs {
    private const val SHORT = 2_000L
    private const val LONG = 3_600_000L

    val servers = doc<List<McServer>>("/minecraft/servers", MODULE, freshForMs = SHORT)
    fun server(slug: String) = doc<McServer>("/minecraft/servers/$slug", MODULE)
    fun status(slug: String) = doc<ServerStatus>("/minecraft/servers/$slug/status", MODULE, freshForMs = SHORT)
    fun players(slug: String) = doc<Players>("/minecraft/servers/$slug/players", MODULE, freshForMs = SHORT)
    fun console(slug: String) = doc<ConsoleLines>("/minecraft/servers/$slug/console?lines=100", MODULE, freshForMs = SHORT)
    fun failure(slug: String) = doc<ConsoleLines>("/minecraft/servers/$slug/error", MODULE, freshForMs = SHORT)
    fun properties(slug: String) = doc<Map<String, String>>("/minecraft/servers/$slug/properties", MODULE)
    fun files(slug: String, folder: Folder) = doc<List<McFile>>("/minecraft/servers/$slug/files/${folder.wire}", MODULE)
    fun map(slug: String) = doc<MapStatus>("/minecraft/servers/$slug/map/status", MODULE, freshForMs = SHORT)
    val templates = doc<List<Template>>("/minecraft/templates", MODULE)
    val versions = doc<List<String>>("/minecraft/versions", MODULE, freshForMs = LONG)
    val found = doc<List<Found>>("/minecraft/import/scan", MODULE)
}

/** Full access, as opposed to only watching (`minecraft:monitor`). */
val Account.controlsServers get() = has("minecraft")

enum class Power(val path: String) { Start("start"), Stop("stop"), Restart("restart") }

/** Everything that is done to a server. All of it needs the live server, so nothing here waits for a connection. */
class MinecraftApi(private val core: Core) {
    private fun of(slug: String) = "/minecraft/servers/$slug"
    private suspend fun run(method: String, path: String, body: JsonElement? = null, seconds: Int? = null): JsonElement =
        withContext(NonCancellable) { core.api.request(method, path, body, readTimeoutSeconds = seconds) }.also { core.store.invalidate(MODULE) }

    suspend fun power(slug: String, power: Power) {
        run("POST", "${of(slug)}/${power.path}", seconds = SLOW)
    }

    suspend fun command(slug: String, command: String) {
        run("POST", "${of(slug)}/console", body("command" to command))
    }

    suspend fun op(slug: String, uuid: String, on: Boolean) {
        run("POST", "${of(slug)}/players/${segment(uuid)}/${if (on) "op" else "deop"}")
    }

    suspend fun kick(slug: String, uuid: String, reason: String) {
        run("POST", "${of(slug)}/players/${segment(uuid)}/kick", reason(reason))
    }

    suspend fun ban(slug: String, uuid: String, reason: String) {
        run("POST", "${of(slug)}/players/${segment(uuid)}/ban", reason(reason))
    }

    suspend fun unban(slug: String, uuid: String) {
        run("POST", "${of(slug)}/players/${segment(uuid)}/unban")
    }

    /** Sends only what changed; a line with null is removed from the file. */
    suspend fun setProperties(slug: String, changes: Map<String, String?>) {
        run("PATCH", "${of(slug)}/properties", JsonObject(changes.mapValues { (_, value) -> value?.let(::JsonPrimitive) ?: JsonNull }))
        // Shown at once, so a switch does not jump back until the file is read again.
        val doc = MinecraftDocs.properties(slug)
        core.store.peek(doc)?.let { old ->
            core.store.put(doc, old - changes.keys + changes.mapNotNull { (key, value) -> value?.let { key to it } })
            core.store.invalidate(MODULE)
        }
    }

    suspend fun setJavaArgs(slug: String, line: String) {
        run("PATCH", of(slug), body("javaArgs" to line.trim().ifEmpty { null }))
    }

    suspend fun rename(slug: String, name: String) {
        run("PATCH", of(slug), body("displayName" to name.trim()))
    }

    suspend fun delete(slug: String, withFiles: Boolean) {
        run("DELETE", of(slug) + if (withFiles) "?deleteDisk=true" else "", seconds = SLOW)
    }

    suspend fun create(identity: Identity, engine: String, version: String, javaArgs: String, templateId: Long?) {
        val optional = listOfNotNull(javaArgs.trim().ifEmpty { null }?.let { "javaArgs" to it }, templateId?.let { "templateId" to it })
        run("POST", "/minecraft/servers", body(*basics(identity, engine, version), *optional.toTypedArray()), SLOW)
    }

    suspend fun import(identity: Identity, engine: String, version: String, javaArgs: String, folder: String) {
        val optional = listOfNotNull(javaArgs.trim().ifEmpty { null }?.let { "javaArgs" to it })
        run("POST", "/minecraft/import", body(*basics(identity, engine, version), "serverDir" to folder, *optional.toTypedArray()), SLOW)
    }

    private fun basics(identity: Identity, engine: String, version: String): Array<Pair<String, Any?>> =
        arrayOf("slug" to identity.slug, "displayName" to identity.name.trim(), "engine" to engine, "mcVersion" to version)

    suspend fun inspect(folder: String): Inspection = core.api.call("POST", "/minecraft/import/inspect", body("serverDir" to folder))

    suspend fun createTemplate(name: String, notes: String, engine: String, version: String, javaArgs: String, properties: Map<String, String>): Template {
        val optional = listOfNotNull(
            notes.trim().ifEmpty { null }?.let { "notes" to it },
            javaArgs.trim().ifEmpty { null }?.let { "javaArgs" to it },
        )
        val sent = body("name" to name.trim(), "engine" to engine, "mcVersion" to version, "properties" to properties, *optional.toTypedArray())
        return AppJson.decodeFromJsonElement(Template.serializer(), run("POST", "/minecraft/templates", sent, SLOW))
    }

    suspend fun deleteTemplate(id: Long) {
        run("DELETE", "/minecraft/templates/$id")
    }

    suspend fun speedrun(id: Long, name: String): String {
        val slug = toServerSlug(name)
        run("POST", "/minecraft/templates/$id/speedrun", body("slug" to slug, "displayName" to name.trim()), SLOW)
        return slug
    }

    /** Sends one file to a folder of a server or template (`servers/<slug>` or `templates/<id>`). */
    suspend fun upload(owner: String, folder: Folder, file: LocalFile, onProgress: (Float) -> Unit = {}) {
        val stored = File(core.store.uploads, file.token)
        core.api.upload("/minecraft/$owner/files/${folder.wire}", stored, file.name, file.mime, field = "files", onProgress = onProgress)
        stored.delete()
        core.store.invalidate(MODULE)
    }

    fun forget(file: LocalFile) {
        File(core.store.uploads, file.token).delete()
    }

    suspend fun deleteFile(slug: String, folder: Folder, name: String) {
        run("DELETE", "${of(slug)}/files/${folder.wire}/${segment(name)}")
    }

    suspend fun copyFile(slug: String, folder: Folder, source: String, name: String) {
        run("POST", "${of(slug)}/files/${folder.wire}/copy", body("sourceSlug" to source, "filename" to name))
    }

    private fun reason(text: String) = body(*listOfNotNull(text.trim().ifEmpty { null }?.let { "reason" to it }).toTypedArray())
    private fun segment(value: String) = android.net.Uri.encode(value)

    private companion object {
        /** Downloading a server or waiting for it to stop takes a while. */
        const val SLOW = 180
    }
}
