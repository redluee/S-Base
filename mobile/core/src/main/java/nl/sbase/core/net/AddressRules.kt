package nl.sbase.core.net

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Plain http is only allowed where the traffic stays on the local network or inside Tailscale. */
object AddressRules {
    sealed interface Result {
        data class Ok(val origin: String) : Result
        data object Invalid : Result
        data object Insecure : Result
    }

    fun isPrivateHost(host: String): Boolean {
        val name = host.lowercase().trimEnd('.')
        if (name == "localhost" || name == "::1" || name.endsWith(".ts.net")) return true
        val parts = name.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { part ->
            part.takeIf { it.length in 1..3 && it.all(Char::isDigit) }?.toInt()?.takeIf { it <= 255 } ?: return false
        }
        val (a, b) = octets
        return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 100 && b in 64..127)
    }

    fun allows(url: HttpUrl): Boolean = url.isHttps || isPrivateHost(url.host)

    fun normalize(input: String): Result {
        val text = input.trim()
        if (text.isEmpty() || text.any(Char::isWhitespace)) return Result.Invalid
        val hasScheme = "://" in text
        if (hasScheme && !text.startsWith("http://", true) && !text.startsWith("https://", true)) return Result.Invalid
        var url = (if (hasScheme) text else "https://$text").toHttpUrlOrNull() ?: return Result.Invalid
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return Result.Invalid
        if (!hasScheme && isPrivateHost(url.host)) url = "http://$text".toHttpUrlOrNull() ?: return Result.Invalid
        if (!allows(url)) return Result.Insecure
        return Result.Ok(url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString().trimEnd('/'))
    }
}

fun HttpUrl.sameOrigin(origin: String): Boolean {
    val other = origin.toHttpUrlOrNull() ?: return false
    return scheme == other.scheme && host == other.host && port == other.port
}
