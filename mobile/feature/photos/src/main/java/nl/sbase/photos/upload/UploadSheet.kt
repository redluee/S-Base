package nl.sbase.photos.upload

import androidx.compose.foundation.lazy.items
import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.FolderUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.Lang
import nl.sbase.core.text.t
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap
import nl.sbase.photos.ActionButton
import nl.sbase.photos.PhotoDialog
import nl.sbase.photos.PhotoText
import nl.sbase.photos.TextLink
import nl.sbase.photos.Tone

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

    PhotoDialog(onClose, t("photos.uploadTitle"), scrolls = false) { close ->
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
    LazyColumn(Modifier.fillMaxWidth()) {
        item("pick") {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).dashedEdge().padding(horizontal = 16.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t("app.photos.pickTitle"), Modifier.padding(bottom = 6.dp), style = Sb.type.title.copy(fontWeight = FontWeight.SemiBold), color = Color.White, textAlign = TextAlign.Center)
                Text(t("photos.uploadExplanation"), Modifier.padding(bottom = 16.dp), style = Sb.type.text, color = Tw.zinc400, textAlign = TextAlign.Center)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(t("app.photos.choose"), onPick, tone = Tone.Primary, icon = Lucide.Upload)
                    ActionButton(t("photos.chooseFiles"), onBrowse, icon = Lucide.FolderUp)
                }
            }
        }
        if (!withPlace) item("place") { SbSwitch(t("app.photos.withPlace"), false, { onPlace() }, detail = t("app.photos.withPlaceDetail")) }
        if (items.isNotEmpty()) item("summary") {
            Column(Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (!online) Text(t("photos.offline"), style = Sb.type.text, color = Sb.colors.danger)
                Text(t("photos.uploadSummary", "done" to summary.done, "pending" to summary.open, "duplicates" to summary.duplicates, "failed" to summary.failed), style = Sb.type.text, color = Tw.zinc300)
                if (summary.open > 0) Text("${PhotoText.bytes(summary.sent)} / ${PhotoText.bytes(summary.size)}", style = Sb.type.text, color = Tw.zinc400)
            }
            FlowRow(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                if (items.any { it.state == UploadState.Error }) ActionButton(t("photos.retry"), onRetry, tone = Tone.Outline)
                if (summary.open > 0) ActionButton(t("photos.cancelAll"), onCancelAll, tone = Tone.Outline) else ActionButton(t("photos.clearList"), onClear, tone = Tone.Outline)
            }
        }
        items(items.sortedBy { order.indexOf(it.state) }, { it.id }) { item -> UploadRow(item, onCancel) }
        item("devices") { TextLink(t("photos.androidLink"), onDevices) }
    }
}

private fun Modifier.dashedEdge() = drawBehind {
    val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
    drawRoundRect(Color.White.copy(alpha = 0.35f), cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = dash))
}

@Composable
private fun UploadRow(item: UploadItem, onCancel: (String) -> Unit) = Column {
    val isError = item.state == UploadState.Error
    val canStop = item.state.isOpen || isError || item.state == UploadState.Unsupported
    val fraction = when (item.state) {
        UploadState.Done, UploadState.Duplicate, UploadState.Deleted -> 1f
        else -> if (item.size > 0) item.sent.toFloat() / item.size else 0f
    }
    val status = when {
        item.state == UploadState.Uploading -> "${(fraction * 100).toInt()}%"
        isError -> item.error?.takeIf(Lang::has)?.let { t(it) } ?: t("photos.uploadFailed")
        else -> t("photos.uploadState.${item.state.key}")
    }
    HairLine()
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            if (isError) {
                Text(item.name, style = Sb.type.text, color = Color.White)
                Text(status, style = Sb.type.text, color = Sb.colors.danger)
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(item.name, Modifier.weight(1f), style = Sb.type.text, color = Color.White)
                Text(status, style = Sb.type.text, color = Tw.zinc400)
            }
            val fill = if (item.state == UploadState.Done || canStop && item.state != UploadState.Unsupported) Sb.colors.accent else Tw.zinc500
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(fill))
            }
        }
        if (canStop) SbIconButton(Lucide.X, t("photos.cancelFile", "name" to item.name), { onCancel(item.id) }, tint = Color.White, size = 44.dp, iconSize = 16.dp)
    }
}

/** Floats over the photos while something is being uploaded. */
@Composable
fun UploadPill(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val core = LocalCore.current
    val uploads = remember(core) { PhotoUploads.of(core) }
    val items by uploads.items.collectAsStateWithLifecycle(emptyList())
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val summary = UploadSummary.of(items.filter { it.state.isOpen || it.state == UploadState.Done || it.state == UploadState.Error })
    if (summary.open > 0 || summary.failed > 0) UploadPillBody(summary, online, onOpen, modifier)
}

@Composable
internal fun UploadPillBody(summary: UploadSummary, online: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.heightIn(min = 48.dp).clip(CircleShape).background(Sb.colors.surface).border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape).tap(shape = CircleShape, scale = 1f, onTap = onOpen).padding(horizontal = 16.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Icon(Lucide.Upload, null, Modifier.size(16.dp), tint = Sb.colors.accent)
    Text(
        when {
            summary.open == 0 -> t("photos.uploadErrors", "count" to summary.failed)
            !online -> t("photos.uploadPaused", "count" to summary.open)
            else -> t("photos.uploadingProgress", "count" to summary.open, "percent" to summary.percent)
        },
        style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Color.White,
    )
}
