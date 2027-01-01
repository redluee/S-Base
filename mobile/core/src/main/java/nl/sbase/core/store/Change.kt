package nl.sbase.core.store

import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Something the user did, as the request that tells the server about it. It is saved on the phone first, shown at
 * once through the reducers of the documents, and sent when there is a connection.
 */
@Serializable
data class Change(
    /** Changes of one module are sent in order; a stuck module does not hold up another. */
    val module: String,
    /** What reducers look at, for example `task.complete`. */
    val kind: String,
    val method: String,
    /** Below `/api`, and may contain temporary ids. */
    val path: String,
    val body: JsonObject? = null,
    /** What a reducer needs to know but the server does not. */
    val args: JsonObject? = null,
    /** The temporary id of the row that this creates, see [Ids.next]. */
    val newId: Long? = null,
    /**
     * Where the answer holds the real id, with dots for nesting and numbers for places in a list; `newest` is the
     * row of a list with the highest `id`.
     */
    val idField: String = "id",
    /** Sent as a multipart form instead of [body]. */
    val file: LocalFile? = null,
    /** More values to learn from the answer: token to field. A [file] is always learned from `filePath`. */
    val learn: Map<String, String> = emptyMap(),
    /** An unsent change with the same value takes over the fields of this one. */
    val merge: String? = null,
    /** Error keys that mean the work was already done. */
    val settledBy: List<String> = emptyList(),
    /** In words, for the list of unsent changes. */
    val label: String = "",
    val key: String = UUID.randomUUID().toString(),
    /** The answer of the server. Only set when a reducer runs for a change that was just accepted. */
    val answer: JsonElement? = null,
) {
    /** The id in the path after [segment]: `id("tasks")` of `/todo/tasks/12/complete` is 12. */
    fun id(segment: String): Long? = pathValue(segment)?.toLongOrNull()

    fun pathValue(segment: String): String? {
        val parts = path.substringBefore('?').split('/')
        return parts.getOrNull(parts.indexOf(segment).takeIf { it >= 0 }?.plus(1) ?: return null)
    }

    fun has(field: String) = body?.containsKey(field) == true
}

/** A copy of a picked file, kept until it is sent. Refer to it as [url] until the server gives the real address. */
@Serializable
data class LocalFile(
    val token: String,
    val name: String,
    val mime: String,
    val field: String = "file",
    val fields: Map<String, String> = emptyMap(),
) {
    val url get() = PREFIX + token

    companion object {
        const val PREFIX = "local-file://"
    }
}

/** Ids for rows that the server does not know yet: negative, so they never meet a real one. */
object Ids {
    private const val START = -1_000_000_000_000_000L
    private var last = 0L

    @Synchronized
    fun next(): Long {
        last = maxOf(last + 1, System.currentTimeMillis())
        return START - last
    }

    fun isTemporary(id: Long) = id <= START
}

fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
fun JsonObject.long(name: String): Long? = (this[name] as? JsonPrimitive)?.longOrNull
fun JsonObject.int(name: String): Int? = long(name)?.toInt()
fun JsonObject.double(name: String): Double? = (this[name] as? JsonPrimitive)?.doubleOrNull
fun JsonObject.bool(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull

internal fun JsonElement.at(field: String): JsonElement? =
    field.split('.').fold<String, JsonElement?>(this) { element, name ->
        when {
            element is JsonArray && name == "newest" -> element.maxByOrNull { (it as? JsonObject)?.long("id") ?: Long.MIN_VALUE }
            element is JsonArray -> name.toIntOrNull()?.let(element::getOrNull)
            else -> (element as? JsonObject)?.get(name)
        }
    }

/** Real values for what was temporary: ids as text, and file tokens. */
internal fun Change.resolved(known: Map<String, String>): Change {
    if (known.isEmpty()) return this
    return copy(
        path = resolvePath(path, known),
        body = body?.let { resolve(it, known) as JsonObject },
        args = args?.let { resolve(it, known) as JsonObject },
        newId = newId?.let { known[it.toString()]?.toLongOrNull() ?: it },
        file = file?.let { it.copy(fields = it.fields.mapValues { (_, value) -> known[value] ?: value }) },
    )
}

private val PATH_PARTS = Regex("[^/?&=,]+")

internal fun resolvePath(path: String, known: Map<String, String>) =
    PATH_PARTS.replace(path) { part -> known[part.value] ?: part.value }

internal fun resolve(element: JsonElement, known: Map<String, String>): JsonElement = when (element) {
    is JsonObject -> JsonObject(element.entries.associate { (key, value) -> (known[key] ?: key) to resolve(value, known) })
    is JsonArray -> JsonArray(element.map { resolve(it, known) })
    JsonNull -> element
    is JsonPrimitive -> when {
        element.isString -> known[element.content]?.let(::JsonPrimitive)
            ?: element.content.takeIf { LocalFile.PREFIX in it }?.let { text ->
                JsonPrimitive(known.entries.fold(text) { done, (token, value) ->
                    if (token.startsWith(LocalFile.PREFIX)) done.replace(token, value) else done
                })
            }
            ?: element
        else -> known[element.content]?.let { it.toLongOrNull()?.let(::JsonPrimitive) ?: JsonPrimitive(it) } ?: element
    }
}

private val TEMPORARY = Regex("-1\\d{15}|local-file://[0-9a-fA-F-]+")

/** The temporary values that this change still waits for. */
internal fun Change.waitsFor(): Set<String> {
    val own = setOfNotNull(newId?.toString(), file?.url)
    val text = path + " " + body.toString() + " " + file?.fields.toString()
    return TEMPORARY.findAll(text).map { it.value }.toSet() - own
}

internal fun isLocalPath(path: String) = TEMPORARY.containsMatchIn(path)
