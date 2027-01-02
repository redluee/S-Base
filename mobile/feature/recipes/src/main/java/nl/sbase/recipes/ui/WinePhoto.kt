package nl.sbase.recipes.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Sparkles
import com.composables.icons.lucide.X
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.FilePicker
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.recipes.ScannedFields
import nl.sbase.recipes.UploadedPhoto
import nl.sbase.recipes.WineForm
import nl.sbase.recipes.WineScan
import nl.sbase.recipes.filled
import nl.sbase.core.ui.Tw

private enum class ScanStage { Idle, Uploading, Reading, Done }

/** Puts the photo on the server now, because the label can only be read there. */
private suspend fun upload(core: Core, file: LocalFile, onProgress: (Float) -> Unit): String {
    val answer = core.api.upload("/wines/upload", File(core.store.uploads, file.token), file.name, file.mime, file.field, onProgress = onProgress)
    return core.api.decode<UploadedPhoto>(answer).filePath
}

/**
 * The photo of the label. Choosing one works offline: it is then sent with the wine. With a connection the server reads
 * the label of a new wine at once; it never replaces what was typed.
 */
@Composable
internal fun WinePhoto(form: WineForm, onChange: (WineForm) -> Unit, isNew: Boolean, scanned: ScannedFields, onScanned: (ScannedFields) -> Unit) {
    val core = LocalCore.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val now by rememberUpdatedState(form)
    val change by rememberUpdatedState(onChange)
    val before by rememberUpdatedState(scanned)
    val remembered by rememberUpdatedState(onScanned)
    var stage by remember { mutableStateOf(ScanStage.Idle) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun read(start: WineForm) {
        job?.cancel()
        error = null
        job = scope.launch {
            try {
                val photo = start.photo?.takeIf { it.url == start.imageUrl }
                val address = if (photo == null) start.imageUrl ?: return@launch else start.uploaded ?: run {
                    stage = ScanStage.Uploading
                    progress = 0f
                    upload(core, photo) { progress = it }.also { path -> if (now.imageUrl == photo.url) change(now.copy(uploaded = path)) }
                }
                stage = ScanStage.Reading
                val scan = core.api.call<WineScan>("POST", "/wines/scan", body("imageUrl" to address), readTimeoutSeconds = 120)
                val (next, known) = now.filled(before, scan)
                change(next)
                remembered(known)
                stage = ScanStage.Done
                haptics.confirm()
            } catch (failure: ApiException) {
                stage = ScanStage.Idle
                error = if (failure.isOffline) t("recipes.scanLater") else failure.userMessage()
            }
        }
    }

    val picker = rememberFilePicker { file ->
        val next = now.copy(imageUrl = file.url, photo = file, uploaded = null)
        job?.cancel()
        stage = ScanStage.Idle
        error = null
        change(next)
        if (isNew && online) read(next)
    }

    val uploading = stage == ScanStage.Uploading
    val busy = uploading || stage == ScanStage.Reading
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FormLabel(t("Label photo"), isOptional = true)
        if (form.imageUrl == null) PhotoChoice(
            picker, if (!isNew) null else if (online) t("The AI reads the label and fills in the form.") else t("recipes.scanOffline"),
        ) else ShownPhoto(form.imageUrl, if (uploading) progress else null) {
            job?.cancel()
            stage = ScanStage.Idle
            error = null
            change(now.copy(imageUrl = null, photo = null, uploaded = null))
        }
        error?.let { InlineAlert(it) }
        if (form.imageUrl != null && !uploading) FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            TintButton(
                if (stage == ScanStage.Reading) t("Reading label…") else if (stage == ScanStage.Done) t("Read again") else t("Fill in from photo"),
                Lucide.Sparkles, Sb.colors.accent, { read(now) }, enabled = online, busy = busy,
            )
            val message = when {
                stage == ScanStage.Done -> t("Label read. Check the fields before saving.")
                !online -> if (form.unsentPhoto != null) t("recipes.scanOffline") else t("recipes.scanNeedsConnection")
                else -> null
            }
            if (message != null) Row(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stage == ScanStage.Done) Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                Text(message, style = Sb.type.small, color = Sb.colors.muted)
            }
        }
    }
}

@Composable
private fun PhotoChoice(picker: FilePicker, hint: String?) {
    val line = Sb.colors.line
    val dash = with(LocalDensity.current) { PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())) }
    val radius = Sb.colors.cardRadius
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(Sb.colors.background.copy(alpha = 0.5f)).drawBehind {
            val wide = 2.dp.toPx()
            drawRoundRect(line, Offset(wide / 2, wide / 2), Size(size.width - wide, size.height - wide), CornerRadius(radius.toPx()), Stroke(wide, pathEffect = dash))
        },
    ) {
        Row(
            Modifier.drawBehind {
                drawLine(line, Offset(size.width / 2, 2.dp.toPx()), Offset(size.width / 2, size.height), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
            },
        ) {
            PhotoOption(t("Take photo"), Lucide.Camera, Modifier.weight(1f), picker.camera)
            PhotoOption(t("Choose photo"), Lucide.Image, Modifier.weight(1f), picker.photo)
        }
        if (hint != null) Text(hint, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), style = Sb.type.small, color = Sb.colors.muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PhotoOption(text: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.tap(scale = 1f, onTap = onClick).heightIn(min = 96.dp).padding(horizontal = 12.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, Modifier.size(28.dp), tint = Sb.colors.muted)
        Text(text, style = Sb.type.text, textAlign = TextAlign.Center)
    }
}

/** The label, and how far it is on its way to the server. */
@Composable
private fun ShownPhoto(url: String, progress: Float?, onRemove: () -> Unit) {
    val shape = RoundedCornerShape(Sb.colors.cardRadius)
    Box(Modifier.fillMaxWidth().height(192.dp).clip(shape).background(Tw.black.copy(alpha = 0.4f)).border(1.dp, Sb.colors.line, shape)) {
        SbImage(url, t("Label photo"), Modifier.fillMaxSize().padding(8.dp), ContentScale.Fit)
        if (progress != null) Column(
            Modifier.fillMaxSize().background(Sb.colors.background.copy(alpha = 0.8f)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(200, easing = Motion.Out), label = "upload")
            CircularProgressIndicator(Modifier.size(28.dp), color = Sb.colors.accent, strokeWidth = 2.5.dp)
            Text("${t("Uploading photo...")} ${Math.round(progress * 100)}%", style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold))
            val accent = Sb.colors.accent
            Box(Modifier.size(176.dp, 8.dp).clip(CircleShape).background(Sb.colors.muted).drawBehind { drawRect(accent, size = Size(size.width * shown, size.height)) })
        }
        SbIconButton(Lucide.X, t("Delete photo"), onRemove, Modifier.align(Alignment.TopEnd).padding(4.dp), tint = Color.White, fill = Color.Black.copy(alpha = 0.7f), size = 44.dp, iconSize = 16.dp)
    }
}
