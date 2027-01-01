package nl.sbase.dashboard

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import nl.sbase.core.app.Core
import nl.sbase.core.net.AppJson
import nl.sbase.core.store.LocalFile

enum class CoverPhoto { Default, None, Own }

@Immutable
@Serializable
data class Cover(
    val photo: CoverPhoto = CoverPhoto.Default,
    /** Name of the own photo in the folder of the covers. */
    val own: String? = null,
    /** 0 to [MAX_BLUR]. */
    val blur: Int = 0,
    /** 0 to 100. */
    val brightness: Int = 100,
) {
    companion object {
        const val MAX_BLUR = 50
    }
}

/** The cover of the start page; like on the web it belongs to this device, per user. */
@Stable
class CoverStore(core: Core) {
    private val owner = core.session.owner.orEmpty()
    private val uploads = core.store.uploads
    private val folder = File(core.context.filesDir, "cover")
    private val saved: SharedPreferences = core.context.getSharedPreferences("dashboard", Context.MODE_PRIVATE)

    var cover by mutableStateOf(
        saved.getString("cover:$owner", null)?.let { runCatching { AppJson.decodeFromString(Cover.serializer(), it) }.getOrNull() } ?: Cover(),
    )
        private set

    fun file(cover: Cover): File? = cover.own?.let { File(folder, it) }

    fun save(next: Cover) {
        cover = next
        saved.edit().putString("cover:$owner", AppJson.encodeToString(Cover.serializer(), next)).apply()
    }

    /** Keeps the picked photo in a place of its own; the folder of the uploads is emptied now and then. */
    suspend fun use(photo: LocalFile) {
        val name = UUID.randomUUID().toString()
        val before = file(cover)
        withContext(Dispatchers.IO) { File(uploads, photo.token).copyTo(File(folder.apply { mkdirs() }, name)) }
        save(cover.copy(photo = CoverPhoto.Own, own = name))
        withContext(Dispatchers.IO) {
            before?.delete()
            File(uploads, photo.token).delete()
        }
    }

    fun reset() = save(Cover(own = cover.own))
}
