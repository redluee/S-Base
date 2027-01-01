package nl.sbase.photos.event

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import com.composables.icons.lucide.Share2
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.net.body
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.ListSkeleton
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.Event
import nl.sbase.photos.PHOTOS
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.QrCode
import nl.sbase.photos.Share
import nl.sbase.photos.shareMessage
import nl.sbase.photos.shareUrl
import nl.sbase.photos.whatsappUrl

internal fun shareOf(element: JsonElement?): Share? =
    (element as? JsonObject)?.let { runCatching { AppJson.decodeFromJsonElement(Share.serializer(), it) }.getOrNull() }

/** The guest link of a moment. Only the server can make or change one, so this needs a connection. */
@Composable
fun ShareSheet(event: Event, onClose: () -> Unit) {
    val core = LocalCore.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val doc = PhotoDocs.share(event.id)
    val state = rememberDoc(doc).value
    val share = shareOf(state.data)
    var upload by remember { mutableStateOf(true) }
    var download by remember { mutableStateOf(true) }
    var expires by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(share) {
        if (share == null) return@LaunchedEffect
        upload = share.allowUpload
        download = share.allowDownload
        expires = share.expiresAt != null
    }
    fun run(block: suspend () -> JsonElement) {
        busy = true
        actions.live({ busy = false }) {
            core.store.put(doc, block())
            core.store.invalidate(PHOTOS)
        }
    }
    fun save() = run {
        core.api.request("PUT", "/photos/events/${event.id}/share", body("allowUpload" to upload, "allowDownload" to download, "expires" to expires))
    }
    fun change(set: () -> Unit) {
        set()
        if (share != null) save()
    }

    SbSheet(onClose, title = t("photos.share.title")) {
        when {
            state.data == null && state.isLoading -> ListSkeleton(3)
            state.data == null -> FailureState(state.error, { actions.refresh(doc) })
            share != null -> ShareLink(event, share)
            else -> Text(t("photos.share.intro"), color = Sb.colors.muted)
        }
        if (state.data == null) return@SbSheet
        Gap(8.dp)
        SbSwitch(t("photos.share.allowUpload"), upload, { change { upload = it } }, enabled = !busy)
        SbSwitch(t("photos.share.allowDownload"), download, { change { download = it } }, enabled = !busy)
        SbSwitch(t("photos.share.expires"), expires, { change { expires = it } }, enabled = !busy)
        Text(t("photos.share.cloudflare"), Modifier.padding(vertical = 8.dp), style = Sb.type.small, color = Sb.colors.muted)
        if (share == null) SbButton(t("photos.share.create"), ::save, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Link, busy = busy)
        else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            SbButton(t("photos.share.renew"), {
                confirm(t("photos.share.renewTitle"), t("photos.share.renewHint"), t("photos.share.renew"), danger = false) {
                    run { core.api.request("POST", "/photos/events/${event.id}/share/renew") }
                }
            }, kind = ButtonKind.Ghost, enabled = !busy)
            SbButton(t("photos.share.stop"), {
                confirm(t("photos.share.stopTitle"), t("photos.share.stopHint"), t("photos.share.stop")) {
                    run {
                        core.api.request("DELETE", "/photos/events/${event.id}/share")
                        JsonNull
                    }
                }
            }, kind = ButtonKind.Danger, enabled = !busy)
        }
    }
}

@Composable
private fun ShareLink(event: Event, share: Share) {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val url = shareUrl(core.session.current.server, share.token)
    val message = shareMessage(PhotoText.title(event), url, share.allowUpload)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        QrCode(url, t("photos.share.qrLabel"), Modifier.size(190.dp))
        Text(t("photos.share.scan"), style = Sb.type.small, color = Sb.colors.muted)
        SelectionContainer {
            Text(url, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Sb.colors.raised).padding(12.dp), style = Sb.type.small)
        }
        SbButton(t("photos.share.native"), { core.files.shareText(context, message) }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Share2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SbButton(t("app.photos.whatsapp"), { core.files.browse(context, whatsappUrl(message)) }, Modifier.weight(1f), ButtonKind.Outline, Lucide.MessageCircle)
            SbButton(t("photos.share.copy"), {
                context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(null, url))
                notices.say(t("photos.share.copied"))
            }, Modifier.weight(1f), ButtonKind.Outline, Lucide.Copy)
        }
        SbButton(t("photos.share.preview"), { core.files.browse(context, url) }, kind = ButtonKind.Ghost, icon = Lucide.ExternalLink)
        share.expiresAt?.let { Text(t("photos.share.expiresOn", "date" to Dates.day(it)?.let { day -> PhotoText.dayMonth(day.toString()) }.orEmpty()), style = Sb.type.small, color = Sb.colors.muted) }
    }
}
