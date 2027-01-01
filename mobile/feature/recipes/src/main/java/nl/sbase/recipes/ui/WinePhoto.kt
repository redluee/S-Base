package nl.sbase.recipes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ScanLine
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
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.recipes.ScannedFields
import nl.sbase.recipes.UploadedPhoto
import nl.sbase.recipes.WineForm
import nl.sbase.recipes.WineScan
import nl.sbase.recipes.filled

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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (form.imageUrl == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SbButton(t("Take photo"), picker.camera, Modifier.weight(1f).height(64.dp), icon = Lucide.Camera)
                SbButton(t("Choose photo"), picker.photo, Modifier.weight(1f).height(64.dp), icon = Lucide.Image)
            }
            if (isNew) Text(if (online) t("The AI reads the label and fills in the form.") else t("recipes.scanOffline"), style = Sb.type.small, color = Sb.colors.muted)
        } else {
            Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp)).background(Sb.colors.surface)) {
                SbImage(form.imageUrl, t("Label photo"), Modifier.fillMaxSize(), ContentScale.Fit)
                SbIconButton(Lucide.X, t("Delete photo"), {
                    job?.cancel()
                    stage = ScanStage.Idle
                    error = null
                    change(now.copy(imageUrl = null, photo = null, uploaded = null))
                }, Modifier.align(Alignment.TopEnd).padding(6.dp), fill = Color(0xB3000000))
                if (stage == ScanStage.Uploading || stage == ScanStage.Reading) Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (stage == ScanStage.Uploading) t("Uploading photo...") else t("Reading label…"), style = Sb.type.label)
                    ProgressBar(if (stage == ScanStage.Uploading) progress * 0.6f else 0.8f, Modifier.fillMaxWidth().height(5.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val busy = stage == ScanStage.Uploading || stage == ScanStage.Reading
                SbButton(
                    if (stage == ScanStage.Done) t("Read again") else t("Fill in from photo"), { read(now) },
                    Modifier.weight(1f), icon = Lucide.ScanLine, enabled = online, busy = busy,
                )
                SbIconButton(Lucide.Camera, t("Take photo"), picker.camera, Modifier.width(48.dp), fill = Sb.colors.raised)
                SbIconButton(Lucide.Image, t("Choose photo"), picker.photo, Modifier.width(48.dp), fill = Sb.colors.raised)
            }
            val message = error ?: when {
                stage == ScanStage.Done -> t("Label read. Check the fields before saving.")
                !online -> if (form.unsentPhoto != null) t("recipes.scanOffline") else t("recipes.scanNeedsConnection")
                else -> null
            }
            if (message != null) Text(
                message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Sb.type.small,
                color = if (error != null) Sb.colors.danger else Sb.colors.muted,
            )
        }
    }
}
