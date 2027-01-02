package nl.sbase.resume.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Skeleton
import nl.sbase.resume.CvContent
import nl.sbase.resume.Resume
import nl.sbase.resume.fontLabel
import nl.sbase.resume.pdf.CvFile
import nl.sbase.resume.pdf.CvPdf
import nl.sbase.resume.pdf.renderPages
import nl.sbase.resume.pdfName

private class Shown(val pages: List<Bitmap>, val cv: CvContent, val result: CvFile)

/** The real PDF, made again shortly after every change. Pinch to look closer. */
@Composable
internal fun CvPreview(cv: CvContent, room: PaddingValues) {
    val core = LocalCore.current
    var shown by remember { mutableStateOf<Shown?>(null) }
    var failed by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        // Twice as sharp as the screen, so there is something to see after zooming in.
        val width = with(LocalDensity.current) { maxWidth.roundToPx() * 2 }.coerceIn(600, 2400)
        LaunchedEffect(cv, width) {
            if (shown != null) delay(250)
            val file = CvPdf.previewFile(core)
            try {
                val result = CvPdf.of(core).write(cv, file)
                shown = Shown(renderPages(file, width), cv, result)
                failed = false
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("Resume", "Could not show the CV", error)
                failed = true
            } finally {
                file.delete()
            }
        }
        val zoom = remember { Zoom() }
        LazyColumn(
            zoom.modifier(Modifier.fillMaxSize()), contentPadding = PaddingValues(bottom = room.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (shown == null && !failed) item("skeleton") { Skeleton(Modifier.fillMaxWidth().aspectRatio(595f / 842f), 4.dp) }
            itemsIndexed(shown?.pages.orEmpty()) { index, page ->
                Image(
                    page.asImageBitmap(), t("resume.app.page", "page" to index + 1), Modifier.fillMaxWidth().aspectRatio(page.width.toFloat() / page.height),
                    contentScale = ContentScale.FillWidth,
                )
            }
            item("status") { Status(shown, cv, failed) }
        }
    }
}

@Composable
private fun Status(shown: Shown?, cv: CvContent, failed: Boolean) {
    val lines = when {
        failed -> listOf(t("Voorbeeld kon niet worden geladen."))
        shown == null || shown.cv != cv -> listOf(t("Voorbeeld bijwerken…"))
        else -> listOfNotNull(
            if (shown.pages.size > 1) t("Dit CV past niet op één pagina ({pages} pagina's in de PDF).", "pages" to shown.pages.size) else null,
            *notes(shown.result).toTypedArray(),
        )
    }
    if (lines.isNotEmpty()) Text(lines.joinToString("\n"), style = Sb.type.small, color = Color.White.copy(alpha = 0.6f))
}

private fun notes(result: CvFile) = listOfNotNull(
    result.missingFonts.takeIf { it.isNotEmpty() }?.let { fonts -> t("resume.app.fontMissing", "fonts" to fonts.joinToString(", ") { fontLabel(it) }) },
    if (result.missesPhoto) t("resume.app.photoMissing") else null,
)

/** Two fingers zoom; after that one finger moves the page around. */
private class Zoom {
    private var scale by mutableFloatStateOf(1f)
    private var offset by mutableStateOf(Offset.Zero)

    fun modifier(base: Modifier) = base.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2 || scale > 1f) {
                    val next = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                    val center = if (fingers >= 2) event.calculateCentroid() else Offset.Zero
                    val moved = if (fingers >= 2) (offset - center) * (next / scale) + center else offset
                    scale = next
                    val wanted = moved + event.calculatePan()
                    offset = Offset(wanted.x.coerceIn(size.width * (1 - next), 0f), wanted.y.coerceIn(size.height * (1 - next), 0f))
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }.graphicsLayer {
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
        scaleX = scale
        scaleY = scale
        translationX = offset.x
        translationY = offset.y
    }
}

/** Makes the PDF and hands it over: to another app, or to a folder of the phone. */
@Composable
internal fun ExportSheet(cv: CvContent, onClose: () -> Unit) {
    val core = LocalCore.current
    val context = LocalContext.current
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val name = pdfName(cv.resume.name)
    var busy by remember { mutableStateOf(false) }

    fun make(use: suspend (File) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val result = CvPdf.of(core).write(cv, core.files.output(name))
                use(result.file)
                notes(result).firstOrNull()?.let(notices::error)
                onClose()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("Resume", "Could not export the CV", error)
                notices.error(t("Exporteren mislukt"))
            } finally {
                busy = false
            }
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        if (target != null) make { file ->
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(target, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } } }
            notices.say(t("resume.app.savedPdf"))
        }
    }

    @Composable
    fun choice(text: String, icon: ImageVector, onClick: () -> Unit) =
        SbRow(text, onClick = onClick, leading = { Icon(icon, null, Modifier.size(22.dp), tint = Sb.colors.muted) })

    SbSheet(onClose, title = t("Exporteer PDF")) {
        Text(name, style = Sb.type.small, color = Sb.colors.muted)
        Column {
            choice(t("app.share"), Lucide.Share2) { make { core.files.share(context, it, "application/pdf", name) } }
            choice(t("resume.app.savePdf"), Lucide.FileDown) { runCatching { save.launch(name) }.onFailure { notices.error(t("app.noApp")) } }
            choice(t("resume.app.openPdf"), Lucide.ExternalLink) {
                make { if (!core.files.open(context, it, "application/pdf")) notices.error(t("app.noApp")) }
            }
        }
    }
}
