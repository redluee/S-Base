package nl.sbase.core.store

import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializer

/**
 * A resource of the server that is kept on the phone: the answer to `GET /api<path>`.
 *
 * [reduce] shows a change that the server does not know yet. It must be pure, and return the value as it was for
 * changes it does not care about. It gets null when there is no answer yet, so a screen for something that was just
 * created can be built from the change itself. When a change is accepted the reducer runs once more on the stored
 * answer, with the real ids filled in and [Change.answer] set.
 */
class Doc<T : Any>(
    val path: String,
    val serializer: KSerializer<T>,
    /** Changes of these modules may alter this resource. The first is its own. */
    val modules: Set<String>,
    /** Shown without asking the server again when it is younger than this. */
    val freshForMs: Long = 15_000,
    val reduce: (T?, Change) -> T? = { value, _ -> value },
) {
    override fun equals(other: Any?) = other is Doc<*> && other.path == path
    override fun hashCode() = path.hashCode()
}

inline fun <reified T : Any> doc(
    path: String,
    vararg modules: String,
    freshForMs: Long = 15_000,
    noinline reduce: (T?, Change) -> T? = { value, _ -> value },
) = Doc(path, serializer<T>(), modules.toSet(), freshForMs, reduce)

data class DocState<out T>(
    val data: T? = null,
    /** False until the phone was checked for stored data. */
    val loaded: Boolean = false,
    val refreshing: Boolean = false,
    val fetchedAt: Long? = null,
    /** The last attempt to refresh failed. With [data] present this is only worth a small hint. */
    val error: nl.sbase.core.net.ApiException? = null,
) {
    /** Nothing to show yet, and still trying. */
    val isLoading get() = data == null && (!loaded || refreshing || error == null)
}
