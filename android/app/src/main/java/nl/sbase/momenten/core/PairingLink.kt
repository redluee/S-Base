package nl.sbase.momenten.core

import java.net.URI
import java.net.URLDecoder

/** `sbasefoto://pair?url=<encoded origin>&code=<code>`, from the QR code or a deep link. */
data class PairingLink(val url: String, val code: String) {
    companion object {
        fun parse(text: String): PairingLink? {
            val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return null
            if (!"sbasefoto".equals(uri.scheme, true) || !"pair".equals(uri.host, true)) return null
            val query = uri.rawQuery ?: return null
            val params = query.split('&').mapNotNull { pair ->
                val at = pair.indexOf('=')
                if (at <= 0) return@mapNotNull null
                val value = runCatching { URLDecoder.decode(pair.substring(at + 1), "UTF-8") }.getOrNull()
                    ?: return@mapNotNull null
                pair.substring(0, at) to value
            }.toMap()
            val url = params["url"]?.trim().orEmpty()
            val code = params["code"]?.trim().orEmpty()
            if (url.isEmpty() || code.isEmpty() || code.length > 64) return null
            return PairingLink(url, code)
        }
    }
}
