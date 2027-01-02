package nl.sbase.photos.event

import nl.sbase.core.net.body
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.AppJson
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SwitchKnob
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.Event
import nl.sbase.photos.LoadFailed
import nl.sbase.photos.Loading
import nl.sbase.photos.PHOTOS
import nl.sbase.photos.PhotoDialog
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.QrCode
import nl.sbase.photos.Share
import nl.sbase.photos.TextLink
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

    PhotoDialog(onClose, t("photos.share.title")) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when {
                state.data == null && state.isLoading -> Loading()
                state.data == null -> LoadFailed(state.error, { actions.refresh(doc) })
                share != null -> ShareLink(event, share)
                else -> Text(t("photos.share.intro"), style = Sb.type.text, color = Sb.colors.muted)
            }
            if (state.data != null) Controls(
                listOf(
                    Option(t("photos.share.allowUpload"), upload) { change { upload = it } }, Option(t("photos.share.allowDownload"), download) { change { download = it } },
                    Option(t("photos.share.expires"), expires) { change { expires = it } },
                ),
                shared = share != null, busy = busy, onCreate = ::save,
                onRenew = {
                    confirm(t("photos.share.renewTitle"), t("photos.share.renewHint"), t("photos.share.renew"), danger = false) {
                        run { core.api.request("POST", "/photos/events/${event.id}/share/renew") }
                    }
                },
                onStop = {
                    confirm(t("photos.share.stopTitle"), t("photos.share.stopHint"), t("photos.share.stop")) {
                        run {
                            core.api.request("DELETE", "/photos/events/${event.id}/share")
                            JsonNull
                        }
                    }
                },
            )
        }
    }
}

private class Option(val label: String, val on: Boolean, val set: (Boolean) -> Unit)

@Composable
private fun Controls(options: List<Option>, shared: Boolean, busy: Boolean, onCreate: () -> Unit, onRenew: () -> Unit, onStop: () -> Unit) {
    Column {
        for (option in options) {
            HairLine()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(option.on, remember { MutableInteractionSource() }, null, !busy, Role.Switch, option.set),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Text(option.label, Modifier.weight(1f), style = Sb.type.text)
                SwitchKnob(option.on)
            }
        }
    }
    Text(t("photos.share.cloudflare"), style = Sb.type.small, color = Sb.colors.muted)
    if (!shared) SbButton(t("photos.share.create"), onCreate, Modifier.fillMaxWidth().heightIn(min = 48.dp), ButtonKind.Primary, enabled = !busy)
    else FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp)) {
        SbButton(t("photos.share.renew"), onRenew, kind = ButtonKind.Ghost, enabled = !busy)
        SbButton(t("photos.share.stop"), onStop, kind = ButtonKind.Danger, enabled = !busy)
    }
}

@Composable
private fun ShareLink(event: Event, share: Share) {
    val core = LocalCore.current
    val context = LocalContext.current
    val url = shareUrl(core.session.current.server, share.token)
    val message = shareMessage(PhotoText.title(event), url, share.allowUpload)
    var copied by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            QrCode(url, t("photos.share.qrLabel"), Modifier.size(176.dp).clip(RoundedCornerShape(14.dp)))
            Text(t("photos.share.scan"), style = Sb.type.small, color = Sb.colors.muted)
        }
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            SelectionContainer {
                Text(url, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Sb.colors.raised).padding(horizontal = 12.dp, vertical = 8.dp), style = Sb.type.text)
            }
            SbButton(t("photos.share.whatsapp"), { core.files.browse(context, whatsappUrl(message)) }, Modifier.fillMaxWidth(), ButtonKind.Primary)
            SbButton(t(if (copied) "photos.share.copied" else "photos.share.copy"), {
                context.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(null, url))
                copied = true
            }, Modifier.fillMaxWidth())
            SbButton(t("photos.share.native"), { core.files.shareText(context, message) }, Modifier.fillMaxWidth(), ButtonKind.Outline)
            share.expiresAt?.let { Text(t("photos.share.expiresOn", "date" to Dates.day(it)?.let { day -> PhotoText.dayMonth(day.toString()) }.orEmpty()), style = Sb.type.small, color = Sb.colors.muted) }
            TextLink(t("photos.share.preview"), { core.files.browse(context, url) })
        }
    }
}
