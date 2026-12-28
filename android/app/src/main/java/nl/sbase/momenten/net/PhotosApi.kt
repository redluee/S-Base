package nl.sbase.momenten.net

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import nl.sbase.momenten.core.AddressRules
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class Connection(
    val origin: String,
    val token: String? = null,
    val accessId: String = "",
    val accessSecret: String = "",
)

sealed class ApiException(message: String) : IOException(message) {
    /** 401: the token is gone or revoked. */
    class Unauthorized : ApiException("unauthorized")

    /** Cloudflare Access showed its login page instead of letting the request through. */
    class AccessLogin : ApiException("access")

    class Insecure : ApiException("insecure")

    class Http(val code: Int, val key: String?, val offset: Long? = null) : ApiException("http $code ${key.orEmpty()}")
}

@Serializable data class ClaimRequest(val code: String, val name: String)

@Serializable data class ClaimResponse(val token: String, val deviceId: String, val username: String)

@Serializable data class CheckRequest(val hashes: List<String>)

@Serializable data class CheckResponse(val known: List<String>)

@Serializable
data class StartRequest(
    val name: String,
    val size: Long,
    val sha256: String? = null,
    val modifiedAt: String? = null,
    val folder: String? = null,
    /** Hand-picked: the server then also accepts a file that was deleted there before. */
    val manual: Boolean = false,
)

@Serializable
data class StartResponse(
    val status: String,
    val uploadId: String? = null,
    val offset: Long = 0,
    val chunkBytes: Int = 0,
    val assetId: String? = null,
)

@Serializable data class OffsetResponse(val offset: Long)

@Serializable data class DoneResponse(val status: String, val assetId: String)

@Serializable data class ErrorBody(val error: String? = null, val offset: Long? = null)

class PhotosApi(private val connection: Connection, base: OkHttpClient = defaultClient()) {
    private val client = base.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor { chain ->
            if (!AddressRules.allows(chain.request().url)) throw ApiException.Insecure()
            chain.proceed(chain.request())
        }
        .build()

    suspend fun claim(code: String, deviceName: String): ClaimResponse =
        send("devices/claim", "POST", json(ClaimRequest(code, deviceName)))

    suspend fun check(hashes: List<String>): Set<String> =
        send<CheckResponse>("uploads/check", "POST", json(CheckRequest(hashes))).known.toSet()

    suspend fun start(request: StartRequest): StartResponse = send("uploads", "POST", json(request))

    suspend fun putChunk(uploadId: String, offset: Long, bytes: ByteArray, length: Int): Long =
        send<OffsetResponse>(
            "uploads/$uploadId",
            "PUT",
            bytes.toRequestBody(OCTETS, 0, length),
            "offset" to offset.toString(),
        ).offset

    suspend fun finish(uploadId: String): DoneResponse =
        send("uploads/$uploadId/finish", "POST", ByteArray(0).toRequestBody(null))

    private inline fun <reified T> json(value: T): RequestBody = JSON.encodeToString(value).toRequestBody(JSON_TYPE)

    private suspend inline fun <reified T> send(
        path: String,
        method: String,
        body: RequestBody?,
        vararg query: Pair<String, String>,
    ): T {
        val url = "${connection.origin}/api/photos/$path".toHttpUrl().newBuilder()
        query.forEach { url.addQueryParameter(it.first, it.second) }
        val request = Request.Builder().url(url.build()).method(method, body).header("Accept", "application/json")
        connection.token?.let { request.header("Authorization", "Bearer $it") }
        if (connection.accessId.isNotBlank() && connection.accessSecret.isNotBlank()) {
            request.header("CF-Access-Client-Id", connection.accessId.trim())
            request.header("CF-Access-Client-Secret", connection.accessSecret.trim())
        }
        val text = execute(request.build())
        return try {
            JSON.decodeFromString<T>(text)
        } catch (_: IllegalArgumentException) {
            throw ApiException.Http(502, null)
        }
    }

    private suspend fun execute(request: Request): String = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching { response.use(::read) }
                if (!continuation.isActive) return
                result.fold(continuation::resume, continuation::resumeWithException)
            }
        })
    }

    private fun read(response: Response): String {
        val code = response.code
        val location = response.header("Location").orEmpty()
        if (code in 300..399) {
            if ("cloudflareaccess.com" in location || "/cdn-cgi/access" in location) throw ApiException.AccessLogin()
            throw ApiException.Http(code, null)
        }
        val text = response.body.string()
        val html = response.header("Content-Type").orEmpty().startsWith("text/html")
        // Proxy error pages (502 and friends) are HTML as well; only a login-like answer counts as Access.
        if (html && (code in 200..299 || code == 401 || code == 403)) throw ApiException.AccessLogin()
        if (code in 200..299) return text
        val error = runCatching { JSON.decodeFromString<ErrorBody>(text) }.getOrNull()
        if (code == 401) throw ApiException.Unauthorized()
        throw ApiException.Http(code, error?.error, error?.offset)
    }

    companion object {
        private val JSON = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        private val JSON_TYPE = "application/json".toMediaType()
        private val OCTETS = "application/octet-stream".toMediaType()

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
