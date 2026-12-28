package nl.sbase.momenten

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import nl.sbase.momenten.data.UploadEntity
import nl.sbase.momenten.net.Connection
import nl.sbase.momenten.net.PhotosApi
import nl.sbase.momenten.upload.sha256
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** The upload protocol of docs/photos-spec.md, in memory. */
class FakeServer : AutoCloseable {
    class Upload(val name: String, val size: Long, val sha: String) {
        val bytes = ByteArrayOutputStream()
    }

    val server = MockWebServer()
    val uploads = LinkedHashMap<String, Upload>()

    /** Hashes of files the server has, and of files deleted there. */
    val assets = HashSet<String>()
    val deleted = HashSet<String>()
    val stored = ArrayList<Upload>()
    val starts = ArrayList<JSONObject>()
    val requests = ArrayList<String>()
    var chunkBytes = 4

    /** Answers to give before the protocol takes over, per request line prefix. */
    val overrides = ArrayList<Pair<String, MockResponse>>()

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = handle(request)
        }
        server.start()
    }

    val origin get() = server.url("/").toString().trimEnd('/')
    val api get() = PhotosApi(Connection(origin, "token"))

    override fun close() = server.close()

    private fun json(body: JSONObject, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body.toString()).build()

    fun error(code: Int, key: String) = json(JSONObject().put("error", key), code)

    @Synchronized
    private fun handle(request: RecordedRequest): MockResponse {
        val path = request.url.encodedPath.removePrefix("/api/photos/")
        val line = "${request.method} $path"
        requests += line
        val override = overrides.indexOfFirst { line.startsWith(it.first) }
        if (override >= 0) return overrides.removeAt(override).second
        val parts = path.split('/')
        return when {
            line == "POST uploads/check" -> {
                val hashes = JSONObject(request.body!!.utf8()).getJSONArray("hashes")
                val known = JSONArray()
                (0 until hashes.length()).map(hashes::getString).filter { it in assets || it in deleted }.forEach { known.put(it) }
                json(JSONObject().put("known", known))
            }
            line == "POST uploads" -> start(JSONObject(request.body!!.utf8()))
            request.method == "PUT" -> {
                val upload = uploads[parts[1]] ?: return error(404, "photos.uploadNotFound")
                val offset = request.url.queryParameter("offset")!!.toInt()
                if (offset != upload.bytes.size()) {
                    return json(JSONObject().put("error", "photos.wrongOffset").put("offset", upload.bytes.size()), 409)
                }
                upload.bytes.write(request.body!!.toByteArray())
                json(JSONObject().put("offset", upload.bytes.size()))
            }
            parts.last() == "finish" -> {
                val upload = uploads.remove(parts[1]) ?: return error(404, "photos.uploadNotFound")
                if (sha256(upload.bytes.toByteArray().inputStream()).sha256 != upload.sha) {
                    return error(409, "photos.hashMismatch")
                }
                assets += upload.sha
                deleted -= upload.sha
                stored += upload
                json(JSONObject().put("status", "created").put("assetId", "a${stored.size}"))
            }
            else -> error(404, "common.notFound")
        }
    }

    private fun start(body: JSONObject): MockResponse {
        starts += body
        val sha = body.getString("sha256")
        if (sha in assets) return json(JSONObject().put("status", "duplicate").put("assetId", "x"))
        if (sha in deleted && !body.optBoolean("manual")) return json(JSONObject().put("status", "deleted"))
        val id = uploads.entries.firstOrNull { it.value.sha == sha }?.key
            ?: "u${starts.size}".also { uploads[it] = Upload(body.getString("name"), body.getLong("size"), sha) }
        return json(
            JSONObject().put("status", "ready").put("uploadId", id).put("offset", uploads[id]!!.bytes.size())
                .put("chunkBytes", chunkBytes),
        )
    }
}

fun hashOf(content: String) = sha256(content.byteInputStream()).sha256

fun item(id: Long, content: String, name: String = "IMG_$id.jpg", video: Boolean = false) = UploadEntity(
    mediaId = id,
    video = video,
    bucketId = 1,
    name = name,
    size = content.length.toLong(),
    dateModified = 1_700_000_000 + id,
    generation = 1,
    dateAdded = 1_700_000_000 + id,
    takenAt = id,
)
