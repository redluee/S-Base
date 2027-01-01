package nl.sbase.photos.upload

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Images
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.Lang
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.ProgressRing
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.tap
import nl.sbase.photos.PhotoText

@Composable
fun UploadSheet(onClose: () -> Unit, eventId: String? = null) {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val navigate = LocalNavigate.current
    val uploads = remember(core) { PhotoUploads.of(core) }
    val items by uploads.items.collectAsStateWithLifecycle(emptyList())
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    var withPlace by remember { mutableStateOf(PhoneFiles.hasLocationAccess(context)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val askPlace = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        withPlace = PhoneFiles.hasLocationAccess(context)
        if (!withPlace) notices.say(t("app.photos.placeRefused"))
    }
    val taken: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            core.scope.launch {
                val missed = uploads.take(uris, eventId)
                if (missed > 0) notices.error(t("app.photos.unreadable", "count" to missed))
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(100), taken)
    val browse = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), taken)

    SbSheet(onClose, title = t("photos.uploadTitle"), scrolls = false) { close ->
        UploadBody(
            items, online, withPlace,
            onPick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            onBrowse = { browse.launch(arrayOf("image/*", "video/*")) },
            onPlace = { askPlace.launch(PhoneFiles.locationPermissions) },
            onRetry = uploads::retryFailed, onCancel = uploads::cancel, onCancelAll = uploads::cancelAll, onClear = uploads::clearFinished,
            onDevices = {
                close()
                navigate("/photos/devices")
            },
        )
    }
}

private val order = listOf(
    UploadState.Error, UploadState.Unsupported, UploadState.Uploading, UploadState.Hashing, UploadState.Waiting, UploadState.Queued,
    UploadState.Done, UploadState.Duplicate, UploadState.Deleted,
)

@Composable
internal fun UploadBody(
    items: List<UploadItem>, online: Boolean, withPlace: Boolean, onPick: () -> Unit, onBrowse: () -> Unit, onPlace: () -> Unit,
    onRetry: () -> Unit, onCancel: (String) -> Unit, onCancelAll: () -> Unit, onClear: () -> Unit, onDevices: () -> Unit,
) {
    val summary = UploadSummary.of(items)
    Text(t("app.photos.uploadExplanation"), style = Sb.type.small, color = Sb.colors.muted)
    Gap(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SbButton(t("app.photos.choose"), onPick, Modifier.weight(1f), ButtonKind.Primary, Lucide.Images)
        SbButton(t("photos.chooseFiles"), onBrowse, Modifier.weight(1f), ButtonKind.Outline, Lucide.FolderOpen)
    }
    if (!withPlace) SbSwitch(t("app.photos.withPlace"), false, { onPlace() }, detail = t("app.photos.withPlaceDetail"))
    if (items.isEmpty()) {
        SbButton(t("photos.androidLink"), onDevices, kind = ButtonKind.Ghost)
        return
    }
    Gap(8.dp)
    if (!online) Text(t("photos.offline"), style = Sb.type.small, color = Sb.colors.danger)
    Text(
        t("photos.uploadSummary", "done" to summary.done, "pending" to summary.open, "duplicates" to summary.duplicates, "failed" to summary.failed),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.small,
    )
    if (summary.open > 0) ProgressBar(summary.fraction, Modifier.fillMaxWidth().padding(vertical = 8.dp).height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (items.any { it.state == UploadState.Error }) SbButton(t("photos.retry"), onRetry, kind = ButtonKind.Outline, compact = true)
        if (summary.open > 0) SbButton(t("photos.cancelAll"), onCancelAll, kind = ButtonKind.Ghost, compact = true)
        else SbButton(t("photos.clearList"), onClear, kind = ButtonKind.Ghost, compact = true)
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
        items(items.sortedBy { order.indexOf(it.state) }, { it.id }) { item -> UploadRow(item, onCancel) }
    }
}

@Composable
private fun UploadRow(item: UploadItem, onCancel: (String) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
    val wrong = item.state == UploadState.Error || item.state == UploadState.Unsupported
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(item.name, Modifier.weight(1f), style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val fraction = if (item.size > 0) item.sent.toFloat() / item.size else 0f
            Text(
                when {
                    item.state == UploadState.Uploading -> "${(fraction * 100).toInt()}%"
                    item.state == UploadState.Error -> item.error?.takeIf(Lang::has)?.let { t(it) } ?: t("photos.uploadFailed")
                    else -> t("photos.uploadState.${item.state.key}")
                },
                style = Sb.type.small, color = if (wrong) Sb.colors.danger else Sb.colors.muted, maxLines = 2,
            )
        }
        if (item.state == UploadState.Uploading) ProgressBar(item.sent.toFloat() / maxOf(1, item.size), Modifier.fillMaxWidth().padding(top = 6.dp).height(4.dp))
        else Text(PhotoText.bytes(item.size), style = Sb.type.tiny, color = Sb.colors.subtle)
    }
    if (item.state.isOpen || wrong) SbIconButton(Lucide.X, t("photos.cancelFile", "name" to item.name), { onCancel(item.id) }, iconSize = 18.dp, tint = Sb.colors.muted)
}

/** Floats over the photos while something is being uploaded. */
@Composable
fun UploadPill(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val core = LocalCore.current
    val uploads = remember(core) { PhotoUploads.of(core) }
    val items by uploads.items.collectAsStateWithLifecycle(emptyList())
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val summary = UploadSummary.of(items.filter { it.state.isOpen || it.state == UploadState.Done || it.state == UploadState.Error })
    AnimatedVisibility(summary.open > 0 || summary.failed > 0, modifier, enter = scaleIn(), exit = scaleOut()) {
        Row(
            Modifier.height(48.dp).clip(CircleShape).background(Sb.colors.raised).tap(shape = CircleShape, onTap = onOpen).padding(horizontal = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            if (summary.open > 0) ProgressRing(summary.fraction, Modifier.size(20.dp), stroke = 3.dp)
            Text(
                when {
                    summary.open == 0 -> t("photos.uploadErrors", "count" to summary.failed)
                    !online -> t("photos.uploadPaused", "count" to summary.open)
                    else -> t("photos.uploadingProgress", "count" to summary.open, "percent" to summary.percent)
                },
                style = Sb.type.label, color = if (summary.open == 0) Sb.colors.danger else Sb.colors.text,
            )
        }
    }
}
