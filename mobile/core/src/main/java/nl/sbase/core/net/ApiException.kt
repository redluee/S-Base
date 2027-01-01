package nl.sbase.core.net

import java.io.IOException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import nl.sbase.core.text.Lang
import nl.sbase.core.text.t

/** A request that did not succeed. [key] is a text key of the backend; [message] is ready to show. */
class ApiException(
    val key: String,
    val status: Int,
    val data: JsonObject? = null,
    /** There was no connection at all, so the server certainly never saw the request. */
    val neverSent: Boolean = false,
) :
    IOException(if (Lang.has(key)) t(key, *paramsOf(data)) else t("common.serverError")) {

    /** The server was not reached, so nothing is known about the request. */
    val isOffline get() = status == 0

    /** A login is needed first: at Cloudflare or at S-Base. */
    val isGate get() = key == ACCESS || key == LOGIN

    /** The same request may succeed later. */
    val mayPassLater get() = isOffline || isGate || status == 408 || status == 425 || status == 429 || status >= 500

    companion object {
        const val OFFLINE = "app.offline"
        const val UNREACHABLE = "app.serverUnreachable"
        const val ACCESS = "app.accessNeeded"
        const val LOGIN = "app.loginNeeded"
        const val USER_CHANGED = "auth.userChanged"

        private fun paramsOf(data: JsonObject?): Array<Pair<String, Any?>> =
            data.orEmpty().filterKeys { it != "error" }.map { (name, value) ->
                name to when (value) {
                    is JsonPrimitive -> value.contentOrNull.orEmpty()
                    is JsonArray -> value.joinToString(", ") { (it as? JsonPrimitive)?.contentOrNull ?: it.toString() }
                    else -> value.toString()
                }
            }.toTypedArray()
    }
}

/** The text to show for a failure that was caught. */
fun Throwable.userMessage(fallbackKey: String = "common.serverError"): String =
    (this as? ApiException)?.message ?: t(fallbackKey)
