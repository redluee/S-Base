package nl.sbase.minor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.store.Change
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Notices
import nl.sbase.core.net.userMessage

/** What the user can do here. Work goes on when the screen is left. */
@Stable
class MinorActions internal constructor(val core: Core, val notices: Notices, private val context: Context) {
    /** Saved in the order of the calls, because every call takes its place in the line at once. */
    fun submit(vararg changes: Change) {
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) { changes.forEach { core.store.submit(it) } }
    }

    private fun submitWithUndo(change: Change, text: String, inverse: () -> Change) {
        core.scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val saved = core.store.submit(change)
            notices.undo(text) { if (!core.store.withdraw(saved.key)) core.store.submit(inverse()) }
        }
    }

    private fun deleted(name: String) = t("minor.deleted", "name" to name)

    fun setStatus(story: Story, status: StoryStatus) {
        if (status != story.status) submit(MinorChanges.setStatus(story, status))
    }

    fun delete(story: Story) = submitWithUndo(MinorChanges.deleteStory(story), deleted(story.title)) {
        MinorChanges.createStory(story.sprintId, story.toInput())
    }

    fun delete(sprintId: Long, item: Feedback) =
        submitWithUndo(MinorChanges.deleteFeedback(item), deleted(item.fromWhom)) { MinorChanges.createFeedback(sprintId, item) }

    fun delete(item: PeerHelp) = submitWithUndo(MinorChanges.deletePeerHelp(item), deleted(item.peerName)) { MinorChanges.createPeerHelp(item) }
    fun delete(item: Vacation) = submitWithUndo(MinorChanges.deleteVacation(item), deleted(item.name)) { MinorChanges.createVacation(item) }
    fun delete(type: StoryType) = submitWithUndo(MinorChanges.deleteType(type), deleted(type.name)) { MinorChanges.createType(type) }

    /** Opens an address from the data: a file of the server or of this phone in its own app, anything else in the browser. */
    fun open(url: String, title: String) {
        val href = externalHref(url)
        if (!href.startsWith("/") && !href.startsWith(LocalFile.PREFIX)) return core.files.browse(context, href)
        core.scope.launch {
            try {
                val name = fileName(title, href)
                val file = if (href.startsWith(LocalFile.PREFIX)) {
                    val source = File(core.store.uploads, href.removePrefix(LocalFile.PREFIX))
                    source.copyTo(core.files.output(name), overwrite = true)
                } else {
                    core.files.fetch(href.removePrefix("/api"), name)
                }
                if (!core.files.open(context, file, mimeOf(file.name))) notices.error(t("app.noApp"))
            } catch (error: ApiException) {
                notices.error(error.userMessage())
            } catch (_: java.io.IOException) {
                notices.error(t("minor.actionFailed"))
            }
        }
    }

    fun copy(text: String, label: String = t("minor.copied")) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("JSON", text))
        notices.say(label)
    }

    fun pasted(): String = context.getSystemService(ClipboardManager::class.java)
        ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
}

private fun fileName(title: String, url: String): String {
    val extension = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
    val clean = title.trim().ifEmpty { "document" }
    return if (extension.isEmpty() || clean.endsWith(".$extension", ignoreCase = true)) clean else "$clean.$extension"
}

private fun mimeOf(name: String): String =
    android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

@Composable
fun rememberMinorActions(): MinorActions {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val context = LocalContext.current
    return remember(core, notices, context) { MinorActions(core, notices, context) }
}
