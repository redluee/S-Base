package nl.sbase.minecraft

import android.graphics.Bitmap
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import nl.sbase.core.net.Api
import okhttp3.Request

/**
 * The world map is made by a mod, so its scripts are not trusted. The page lives on an address that does not exist.
 * Every request for it is answered here, and only with files of this one map: they are fetched by [Api.http], which adds
 * the login. The page itself never holds a cookie or token and cannot reach the rest of the server. Nothing else is
 * loaded, except pictures of players' heads.
 */
class MapGate(
    private val api: Api,
    private val slug: String,
    private val onReady: () -> Unit = {},
    private val onFailure: () -> Unit = {},
) : WebViewClient() {

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        if (request.method != "GET" && request.method != "HEAD") return refused()
        if (url.scheme == "https" && url.host in PICTURES && !request.isForMainFrame) return null
        if (url.scheme != "https" || url.host != HOST) return refused()
        val path = mapPath(url.encodedPath.orEmpty()) ?: return refused()
        return try {
            val target = api.url(path).newBuilder().encodedQuery(url.encodedQuery).build()
            val answer = api.http.newCall(Request.Builder().url(target).build()).execute()
            if (answer.code !in 200..299) {
                answer.close()
                return empty(answer.code.takeIf { it in 400..599 } ?: 502)
            }
            val type = answer.body.contentType()
            val stream = object : FilterInputStream(answer.body.byteStream()) {
                override fun close() = answer.close()
            }
            val headers = mapOf("Cache-Control" to (answer.header("Cache-Control") ?: "no-cache"), "Content-Security-Policy" to POLICY)
            WebResourceResponse(type?.let { "${it.type}/${it.subtype}" } ?: "application/octet-stream", type?.charset()?.name(), 200, "OK", headers, stream)
        } catch (_: Exception) {
            empty(502)
        }
    }

    /** The path below `/api` when [path] is a file of this map, else null. */
    internal fun mapPath(path: String): String? {
        val start = "/api/minecraft/servers/$slug/map/"
        val decoded = android.net.Uri.decode(path)
        if (!path.startsWith(start) || ".." in decoded || '\\' in decoded || "%2f" in path.lowercase()) return null
        return path.removePrefix("/api")
    }

    /** Links in the page lead nowhere: this is a map, not a browser. */
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.isForMainFrame && (request.url.host != HOST || mapPath(request.url.encodedPath.orEmpty()) == null)

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) = Unit
    override fun onPageFinished(view: WebView, url: String?) = onReady()

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) onFailure()
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
        if (request.isForMainFrame) onFailure()
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onFailure()
        return true
    }

    private fun refused() = empty(403)
    private fun empty(code: Int) = WebResourceResponse("text/plain", "utf-8", code, "Refused", emptyMap(), ByteArrayInputStream(ByteArray(0)))

    companion object {
        const val HOST = "map.sbase.invalid"
        private val PICTURES = setOf("mc-heads.net", "minotar.net", "crafatar.com")

        /** Also stops web sockets and frames, which do not pass through [shouldInterceptRequest]. */
        private val POLICY = "default-src 'self' 'unsafe-inline' 'unsafe-eval' data: blob:; connect-src 'self' data: blob:; " +
            "img-src 'self' data: blob: ${PICTURES.joinToString(" ") { "https://$it" }}; frame-src 'none'; worker-src 'none'; object-src 'none'; form-action 'none'"

        fun address(slug: String) = "https://$HOST/api/minecraft/servers/$slug/map/"
    }
}
