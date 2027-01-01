package nl.sbase.photos.more

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.QrCode
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Smartphone
import com.composables.icons.lucide.Unlink
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Numbers
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SectionTitle
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.photos.PHOTOS
import nl.sbase.photos.PairingCode
import nl.sbase.photos.PhotoChanges
import nl.sbase.photos.PhotoDocs
import nl.sbase.photos.PhotoText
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
    SbScreen(t("photos.devices.title")) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(padding)) {
            PairingCard()
            SectionTitle(t("photos.devices.linked"))
            if (devices?.isEmpty() == true) Text(t("photos.devices.none"), color = Sb.colors.muted)
            for (device in devices.orEmpty()) SbRow(
                device.name, detail = device.lastSeenAt?.let { t("photos.devices.lastSeen", "when" to moment(it)) } ?: t("photos.devices.neverSeen"),
                leading = { Icon(Lucide.Smartphone, null, tint = Sb.colors.muted) },
                trailing = {
                    SbIconButton(Lucide.Unlink, t("photos.devices.unlink"), {
                        confirm(t("photos.devices.unlinkTitle", "name" to device.name), t("photos.devices.unlinkHint"), t("photos.devices.unlink")) { actions.submit(PhotoChanges.removeDevice(device.id)) }
                    }, tint = Sb.colors.danger)
                },
            )
            if (status != null) ServerStatus(status) {
                actions.live {
                    core.api.request("POST", "/photos/jobs/retry")
                    core.store.invalidate(PHOTOS)
                }
            }
            SectionTitle(t("photos.devices.installTitle"))
            Text(t("photos.devices.install"), style = Sb.type.small, color = Sb.colors.muted)
        }
    }
}

@Composable
private fun ServerStatus(status: Status, onRetry: () -> Unit) {
    SectionTitle(t("photos.status.title"))
    val rows = listOf(
        "assets" to Numbers.plain(status.assets), "bytes" to PhotoText.bytes(status.bytes), "free" to (status.freeBytes?.let(PhotoText::bytes) ?: t("photos.status.unknown")),
        "waiting" to Numbers.plain(status.waiting), "failed" to Numbers.plain(status.failed), "worker" to (status.workerSeenAt?.let(::moment) ?: t("photos.status.never")),
    )
    for ((name, value) in rows) Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.SpaceBetween) {
        Text(t("photos.status.$name"), color = Sb.colors.muted)
        Text(value, style = Sb.type.number)
    }
    if (status.failed > 0) SbButton(t("photos.status.retry"), onRetry, Modifier.padding(top = 6.dp), ButtonKind.Outline, Lucide.RefreshCw)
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
    SbCard {
        Text(t("photos.devices.intro"), style = Sb.type.small, color = Sb.colors.muted)
        if (code != null && !expired && server != null) Column(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            nl.sbase.photos.QrCode(pairingUri(server, code.code), t("photos.devices.qrLabel"), Modifier.size(224.dp))
            SelectionContainer { Text(code.code, style = Sb.type.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp))) }
            Text(t("photos.devices.expiresIn", "time" to countdown(code.expiresAt, now)), style = Sb.type.small, color = Sb.colors.muted)
            SbButton(t("app.photos.openBackupApp"), {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(pairingUri(server, code.code))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isFailure) notices.say(t("app.photos.noBackupApp"))
            }, kind = ButtonKind.Ghost)
        }
        if (expired) Text(t("photos.devices.expired"), Modifier.padding(top = 12.dp))
        if (code != null) SbField(
            address, { address = it }, t("photos.devices.address"), Modifier.padding(top = 12.dp),
            hint = t("photos.devices.addressHint").takeIf { server != null }, error = t("photos.devices.addressInvalid").takeIf { server == null },
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        )
        SbButton(t(if (code == null) "photos.devices.create" else "photos.devices.newCode"), {
            busy = true
            actions.live({ busy = false }) { pairing = core.api.call<PairingCode>("POST", "/photos/devices/pairing") }
        }, Modifier.fillMaxWidth().padding(top = 14.dp), ButtonKind.Primary, Lucide.QrCode, busy = busy)
    }
}
