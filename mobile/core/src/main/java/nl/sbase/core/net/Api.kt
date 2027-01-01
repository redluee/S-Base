package nl.sbase.core.net

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import okio.BufferedSink
import okio.ForwardingSink
import okio.buffer

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    encodeDefaults = true
    isLenient = true
}

private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
const val SESSION_COOKIE = "session_id"
const val ACCESS_COOKIE = "CF_Authorization"

/** Talks to S-Base, through Cloudflare Access when that is in front of it. Paths are those below `/api`. */
class Api(val session: Session, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val renewing = Mutex()

    /** Also used for images and video. Credentials only ever travel to the user's own server. */
    val http: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(Interceptor(::withCredentials))
        .build()

    fun url(path: String): HttpUrl {
        val server = session.current.server ?: throw ApiException(ApiException.LOGIN, 401)
        return "$server/api$path".toHttpUrl()
    }

    private fun withCredentials(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val credentials = session.current
        val server = credentials.server
        if (server == null || !request.url.sameOrigin(server)) return chain.proceed(request)
        if (!AddressRules.allows(request.url)) throw ApiException("app.insecureAddress", 400)
        val builder = request.newBuilder().header("User-Agent", "S-Base Android")
        val cookies = buildList {
            credentials.sessionId?.let { add("$SESSION_COOKIE=$it") }
            credentials.accessCookie?.let { add("$ACCESS_COOKIE=$it") }
            if (credentials.accessExtras.isNotEmpty()) add(credentials.accessExtras)
        }
        if (cookies.isNotEmpty() && request.header("Cookie") == null) builder.header("Cookie", cookies.joinToString("; "))
        if (credentials.hasServiceToken) {
            builder.header("CF-Access-Client-Id", credentials.serviceId.trim())
            builder.header("CF-Access-Client-Secret", credentials.serviceSecret.trim())
        }
        val isAuth = request.url.encodedPath.startsWith("/api/auth/")
        if (!isAuth) credentials.account?.let { builder.header("x-page-user", it.id.toString()) }
        val response = chain.proceed(builder.build())
        keepCookies(request.url, response)
        return response
    }

    private fun keepCookies(url: HttpUrl, response: Response) {
        for (cookie in Cookie.parseAll(url, response.headers)) {
            if (cookie.value.isEmpty()) continue
            when (cookie.name) {
                SESSION_COOKIE -> session.update { it.copy(sessionId = cookie.value) }
                ACCESS_COOKIE -> session.update { it.copy(accessCookie = cookie.value) }
            }
        }
    }

    /** One request without any recovery. The caller closes the response. */
    suspend fun execute(request: Request, readTimeoutSeconds: Int? = null): Response {
        val client = readTimeoutSeconds?.let {
            http.newBuilder().readTimeout(it.toLong(), TimeUnit.SECONDS).build()
        } ?: http
        return try {
            client.newCall(request).await()
        } catch (error: ApiException) {
            throw error
        } catch (error: IOException) {
            val neverSent = error is java.net.UnknownHostException || error is java.net.ConnectException
            throw ApiException(ApiException.OFFLINE, 0, neverSent = neverSent)
        }
    }

    /** Sends a request and gives the response when it is a success; renews an expired session once. */
    suspend fun send(
        method: String,
        path: String,
        body: RequestBody? = null,
        headers: Map<String, String> = emptyMap(),
        readTimeoutSeconds: Int? = null,
    ): Response {
        val build = {
            val payload = body ?: if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody()
            val builder = Request.Builder().url(url(path)).method(method, payload)
            for ((name, value) in headers) builder.header(name, value)
            builder.build()
        }
        val used = session.current.sessionId
        val first = execute(build(), readTimeoutSeconds)
        val failure = failureOf(first) ?: return opened(first)
        if (failure.status == 401 && !failure.isGate && renew(used)) {
            val second = execute(build(), readTimeoutSeconds)
            val again = failureOf(second) ?: return opened(second)
            throw closing(again)
        }
        throw closing(failure)
    }

    private fun opened(response: Response) = response.also { session.open() }

    private fun closing(failure: ApiException): ApiException {
        if (failure.key == ApiException.ACCESS) session.close(Gate.Access)
        if (failure.status == 401 && !failure.isGate) {
            session.close(Gate.Login)
            return ApiException(ApiException.LOGIN, 401)
        }
        return failure
    }

    suspend fun request(
        method: String,
        path: String,
        body: JsonElement? = null,
        headers: Map<String, String> = emptyMap(),
        readTimeoutSeconds: Int? = null,
    ): JsonElement = read(send(method, path, body?.let(::jsonBody), headers, readTimeoutSeconds))

    private suspend fun read(response: Response): JsonElement = withContext(io) {
        response.use {
            val text = try {
                it.body.string()
            } catch (_: IOException) {
                throw ApiException(ApiException.OFFLINE, 0)
            }
            if (text.isBlank()) JsonNull else runCatching { AppJson.parseToJsonElement(text) }
                .getOrElse { throw ApiException(ApiException.UNREACHABLE, 502) }
        }
    }

    suspend inline fun <reified T> get(path: String): T = decode(request("GET", path))

    /** An action that only makes sense on the live server. Offline work goes through `Store.submit`. */
    suspend inline fun <reified T> call(
        method: String,
        path: String,
        body: JsonElement? = null,
        readTimeoutSeconds: Int? = null,
    ): T = decode(request(method, path, body, readTimeoutSeconds = readTimeoutSeconds))

    inline fun <reified T> decode(element: JsonElement): T = AppJson.decodeFromJsonElement(serializer<T>(), element)

    suspend fun upload(
        path: String,
        file: File,
        name: String,
        mime: String,
        field: String = "file",
        fields: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        onProgress: ((Float) -> Unit)? = null,
    ): JsonElement {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
        for ((key, value) in fields) form.addFormDataPart(key, value)
        form.addFormDataPart(field, name, file.asRequestBody(mime.toMediaTypeOrNull()))
        val body = form.build().let { if (onProgress == null) it else Measured(it, onProgress) }
        return read(send("POST", path, body, headers, readTimeoutSeconds = 130))
    }

    /** Streams a file of the server to [target]. */
    suspend fun download(path: String, target: File) = withContext(io) {
        send("GET", path).use { response ->
            val part = File(target.parentFile, "${target.name}.part")
            try {
                part.outputStream().use { out -> response.body.byteStream().copyTo(out) }
            } catch (_: IOException) {
                part.delete()
                throw ApiException(ApiException.OFFLINE, 0)
            }
            part.renameTo(target)
        }
        target
    }

    /** Logs in with a name and password. */
    suspend fun login(username: String, password: String, remember: Boolean): Account {
        val body = buildJsonObject {
            put("username", username)
            put("password", password)
        }
        val answer = read(execute(post("/auth/login", body)).also { failureOf(it)?.let { failure -> throw closingAccess(failure) } })
        val account = accountIn(answer)
        session.update {
            it.copy(account = account, username = username, password = password.takeIf { remember })
        }
        session.open()
        return account
    }

    private fun closingAccess(failure: ApiException) =
        failure.also { if (it.key == ApiException.ACCESS) session.close(Gate.Access) }

    /** Turns a Cloudflare login into an S-Base session, and tells who it belongs to. Null when that is impossible. */
    suspend fun exchangeAccess(): Account? {
        val server = session.current.server ?: return null
        val request = Request.Builder().url("$server/api/auth/cf-exchange?redirect=/dashboard").build()
        val response = execute(request)
        val started = Cookie.parseAll(request.url, response.headers).any { it.name == SESSION_COOKIE && it.value.isNotEmpty() }
        val failure = when {
            response.isRedirect -> accessRedirect(response)
            response.code == 403 && !isAccessPage(response) -> ApiException("app.noAccountForLogin", 403)
            else -> failureOf(response)
        }
        response.close()
        if (failure?.isGate == true) throw closingAccess(failure)
        if (failure?.key == "app.noAccountForLogin") throw failure
        return if (started) me() else null
    }

    private fun isAccessPage(response: Response): Boolean {
        val text = runCatching { response.peekBody(MAX_ERROR_BYTES).string() }.getOrDefault("")
        return "cloudflareaccess" in text || "cdn-cgi/access" in text || "Cloudflare Access" in text
    }

    /** What is at this address: null when S-Base answers, which then only needs a login. */
    suspend fun probe(): ApiException? {
        val response = execute(Request.Builder().url(url("/auth/me")).build())
        val failure = failureOf(response)
        response.close()
        return if (failure != null && failure.status == 401 && !failure.isGate) null else failure
    }

    suspend fun me(): Account {
        val response = execute(Request.Builder().url(url("/auth/me")).build())
        failureOf(response)?.let { throw it }
        val account = accountIn(read(response))
        session.update { it.copy(account = account) }
        session.open()
        return account
    }

    private fun accountIn(answer: JsonElement): Account =
        AppJson.decodeFromJsonElement(Account.serializer(), (answer as JsonObject).getValue("user"))

    /** Gets a fresh session without bothering the user. False when only the user can do that. */
    private suspend fun renew(expired: String?): Boolean = renewing.withLock {
        val before = session.current
        if (before.sessionId != expired) return true
        val owner = before.account?.id
        val renewed = try {
            (if (before.accessCookie != null) exchangeAccess() else null) ?: run {
                val name = before.username
                val password = before.password
                if (name != null && password != null) login(name, password, remember = true) else null
            }
        } catch (error: ApiException) {
            if (error.isOffline || error.status >= 500 || error.key == ApiException.ACCESS) throw error
            null
        }
        if (renewed != null && owner != null && renewed.id != owner) {
            session.update { it.copy(account = before.account) }
            return false
        }
        renewed != null
    }

    private fun post(path: String, body: JsonElement) = Request.Builder().url(url(path)).post(jsonBody(body)).build()

    private fun accessRedirect(response: Response): ApiException? {
        val target = response.header("Location")?.let { response.request.url.resolve(it) } ?: return null
        val isAccess = target.host.endsWith(".cloudflareaccess.com") || target.encodedPath.startsWith("/cdn-cgi/access")
        return if (isAccess) ApiException(ApiException.ACCESS, 401) else null
    }

    /** What went wrong, or null for a success. Closes the response of a failure. */
    internal fun failureOf(response: Response): ApiException? {
        if (response.isSuccessful || response.code == 304) return null
        return response.use {
            if (it.isRedirect) return accessRedirect(it) ?: ApiException(ApiException.UNREACHABLE, 502)
            val text = runCatching { it.peekBody(MAX_ERROR_BYTES).string() }.getOrDefault("")
            val json = runCatching { AppJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
            val key = (json?.get("error") as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            val fromAccess = json == null && (it.code == 401 || it.code == 403)
            when {
                fromAccess -> ApiException(ApiException.ACCESS, 401)
                key != null -> ApiException(key, it.code, json)
                it.code == 413 -> ApiException("upload.tooLarge", it.code)
                it.code in 502..530 -> ApiException(ApiException.UNREACHABLE, it.code)
                else -> ApiException("common.serverError", it.code)
            }
        }
    }

    private fun jsonBody(body: JsonElement): RequestBody =
        AppJson.encodeToString(JsonElement.serializer(), body).toRequestBody(JSON_TYPE)

    private companion object {
        const val MAX_ERROR_BYTES = 64L * 1024
    }
}

private class Measured(private val inner: RequestBody, private val onProgress: (Float) -> Unit) : RequestBody() {
    override fun contentType() = inner.contentType()
    override fun contentLength() = inner.contentLength()
    override fun writeTo(sink: BufferedSink) {
        val total = contentLength().coerceAtLeast(1)
        var sent = 0L
        val counting = object : ForwardingSink(sink) {
            override fun write(source: Buffer, byteCount: Long) {
                super.write(source, byteCount)
                sent += byteCount
                onProgress((sent.toFloat() / total).coerceAtMost(1f))
            }
        }.buffer()
        inner.writeTo(counting)
        counting.flush()
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, late, _ -> late.close() }
        }

        override fun onFailure(call: Call, e: IOException) {
            if (!continuation.isCancelled) continuation.resumeWithException(e)
        }
    })
}

/** Builds a request body: `null` values are sent as null, `Omit` values are left out. */
fun body(vararg fields: Pair<String, Any?>): JsonObject = buildJsonObject {
    for ((name, value) in fields) if (value !== Omit) put(name, value.toJson())
}

object Omit

fun Any?.toJson(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is String -> kotlinx.serialization.json.JsonPrimitive(this)
    is Number -> kotlinx.serialization.json.JsonPrimitive(this)
    is Boolean -> kotlinx.serialization.json.JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (key, value) -> key.toString() to value.toJson() })
    is Iterable<*> -> kotlinx.serialization.json.JsonArray(map { it.toJson() })
    else -> error("Cannot send ${this::class}")
}

fun <T> KSerializer<T>.encode(value: T): JsonElement = AppJson.encodeToJsonElement(this, value)
