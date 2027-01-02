package nl.sbase.photos.more

import kotlinx.coroutines.isActive
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.Device
import nl.sbase.photos.PHOTOS
import nl.sbase.photos.PairingCode
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
import nl.sbase.photos.PhotosPage
import nl.sbase.photos.QrCode
import nl.sbase.photos.QuietLabel
import nl.sbase.photos.SectionHeading
import nl.sbase.photos.Status
import nl.sbase.photos.countdown
import nl.sbase.photos.pairingUri
import nl.sbase.photos.serverAddress

private val momentFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", Dates.dutch)
private fun moment(value: String) = runCatching { Instant.parse(value).atZone(Dates.zone).format(momentFormat) }.getOrDefault("")

/** Links phones that back up their photos by themselves, and shows how the server is doing. */
@Composable
fun DevicesScreen() {
    val core = LocalCore.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val devices = rememberDoc(PhotoDocs.devices).value.data
    val status = rememberDoc(PhotoDocs.status).value.data
    LaunchedEffect(Unit) {
        while (isActive) {
            delay(5_000)
            core.store.refresh(PhotoDocs.devices)
            core.store.refresh(PhotoDocs.status)
        }
    }
    PhotosPage(t("photos.devices.title"), null) { padding, nav ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            nav()
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), Arrangement.spacedBy(24.dp)) {
                PairingCard()
                Column {
                    SectionHeading(t("photos.devices.linked"), Modifier.padding(bottom = 8.dp))
                    if (devices?.isEmpty() == true) Text(t("photos.devices.none"), style = Sb.type.text, color = Sb.colors.muted)
                    for (device in devices.orEmpty()) DeviceRow(device) {
                        confirm(t("photos.devices.unlinkTitle", "name" to device.name), t("photos.devices.unlinkHint"), t("photos.devices.unlink")) { actions.submit(PhotoChanges.removeDevice(device.id)) }
                    }
                }
                if (status != null) ServerStatus(status) {
                    actions.live {
                        core.api.request("POST", "/photos/jobs/retry")
                        core.store.invalidate(PHOTOS)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeading(t("photos.devices.installTitle"))
                    Text(t("photos.devices.install"), style = Sb.type.text, color = Sb.colors.muted)
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: Device, onUnlink: () -> Unit) = Column {
    HairLine()
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(device.name, style = Sb.type.text.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(device.lastSeenAt?.let { t("photos.devices.lastSeen", "when" to moment(it)) } ?: t("photos.devices.neverSeen"), style = Sb.type.small, color = Sb.colors.muted)
        }
        SbButton(t("photos.devices.unlink"), onUnlink, kind = ButtonKind.Danger)
    }
}

@Composable
private fun ServerStatus(status: Status, onRetry: () -> Unit) = Column {
    SectionHeading(t("photos.status.title"), Modifier.padding(bottom = 8.dp))
    val rows = listOf(
        "assets" to Numbers.plain(status.assets), "bytes" to PhotoText.bytes(status.bytes), "free" to (status.freeBytes?.let(PhotoText::bytes) ?: t("photos.status.unknown")),
        "waiting" to Numbers.plain(status.waiting), "failed" to Numbers.plain(status.failed), "worker" to (status.workerSeenAt?.let(::moment) ?: t("photos.status.never")),
    )
    for ((name, value) in rows) {
        HairLine()
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
            Text(t("photos.status.$name"), Modifier.weight(1f), style = Sb.type.text, color = Sb.colors.muted)
            Text(value, style = Sb.type.text.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"))
        }
    }
    if (status.failed > 0) SbButton(t("photos.status.retry"), onRetry, Modifier.padding(top = 8.dp))
}

@Composable
private fun PairingCard() {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val actions = rememberActions()
    val origin = core.session.current.server.orEmpty()
    var pairing by remember { mutableStateOf<PairingCode?>(null) }
    var address by rememberSaveable { mutableStateOf(origin) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(pairing) {
        while (pairing != null && isActive) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val server = serverAddress(address)
    val code = pairing
    val expired = code != null && countdown(code.expiresAt, now) == "0:00"
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Sb.colors.surface).border(1.dp, Color.White.copy(alpha = 0.1f), shape).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Text(t("photos.devices.intro"), style = Sb.type.text, color = Sb.colors.muted)
        if (code != null && !expired && server != null) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            QrCode(pairingUri(server, code.code), t("photos.devices.qrLabel"), Modifier.size(224.dp).clip(RoundedCornerShape(14.dp)))
            SelectionContainer { Text(code.code, style = Sb.type.mono.copy(fontSize = 24.sp, letterSpacing = 0.2.em)) }
            Text(t("photos.devices.expiresIn", "time" to countdown(code.expiresAt, now)), style = Sb.type.small, color = Sb.colors.muted)
            SbButton(t("app.photos.openBackupApp"), {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(pairingUri(server, code.code))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isFailure) notices.say(t("app.photos.noBackupApp"))
            }, kind = ButtonKind.Outline)
        }
        if (expired) Text(t("photos.devices.expired"), style = Sb.type.text)
        if (code != null) Column {
            QuietLabel(t("photos.devices.address"))
            SbField(
                address, { address = it }, t("photos.devices.address"), showLabel = false,
                hint = t("photos.devices.addressHint").takeIf { server != null }, error = t("photos.devices.addressInvalid").takeIf { server == null },
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            )
        }
        SbButton(t(if (code == null) "photos.devices.create" else "photos.devices.newCode"), {
            busy = true
            actions.live({ busy = false }) { pairing = core.api.call<PairingCode>("POST", "/photos/devices/pairing") }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp), ButtonKind.Primary, busy = busy)
    }
}
