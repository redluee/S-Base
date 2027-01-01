package nl.sbase.cashflow

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.SquareArrowOutUpRight
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbTheme

/** The invoice as a PDF in the folder for sharing, under the name that the client gets. */
suspend fun invoicePdf(core: Core, invoice: Invoice): File = withContext(Dispatchers.Default) {
    core.files.output(pdfName(invoice.invoiceNumber)).also { InvoicePdf(invoice).write(it) }
}

/** A receipt or contract, also when it was added just now or opened before, without a connection. */
suspend fun attachment(core: Core, url: String, name: String): File = withContext(Dispatchers.IO) {
    if (url.startsWith(LocalFile.PREFIX)) File(core.store.uploads, url.removePrefix(LocalFile.PREFIX)).copyTo(core.files.output(name), overwrite = true)
    else core.files.fetch(url.removePrefix("/api"), name)
}

fun isPdf(name: String) = name.endsWith(".pdf", ignoreCase = true)

fun mimeOf(name: String) = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.').lowercase())
    ?: if (isPdf(name)) "application/pdf" else "image/*"

/** A PDF or photo over the whole screen, to read, share or open elsewhere. */
@Composable
fun DocumentDialog(title: String, load: suspend () -> File, onClose: () -> Unit) {
    val context = LocalContext.current
    val core = LocalCore.current
    val notices = LocalNotices.current
    var file by remember { mutableStateOf<File?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            file = load()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            failure = error.userMessage("cashflow.pdfFailed")
        }
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SbTheme(FinPalette) {
            SbScreen(
                title, onBack = onClose, maxWidth = 1000.dp,
                actions = {
                    file?.let { ready ->
                        SbIconButton(Lucide.SquareArrowOutUpRight, t("cashflow.app.openElsewhere"), {
                            if (!core.files.open(context, ready, mimeOf(ready.name))) notices.error(t("app.noApp"))
                        })
                        SbIconButton(Lucide.Share2, t("app.share"), { core.files.share(context, ready, mimeOf(ready.name)) })
                    }
                },
            ) { padding ->
                val ready = file
                when {
                    failure != null -> Text(failure!!, Modifier.align(Alignment.Center).padding(32.dp), color = Sb.colors.muted)
                    ready == null -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Sb.colors.accent)
                    isPdf(ready.name) -> PdfPages(ready, padding)
                    else -> Zoomable { SbImage("file://${ready.path}", title, Modifier.fillMaxSize(), ContentScale.Fit) }
                }
            }
        }
    }
}

/** Two fingers zoom, a double tap does it in one go. */
@Composable
private fun Zoomable(content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        shift = if (scale == 1f) Offset.Zero else shift + pan
    }
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(0.dp))
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    shift = Offset.Zero
                })
            }
            .transformable(state, canPan = { scale > 1f })
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = shift.x
                translationY = shift.y
            },
    ) { content() }
}

/** The pages of a PDF under each other, sharp at the width of the screen. */
@Composable
fun PdfPages(file: File, padding: PaddingValues = PaddingValues(0.dp)) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val width = with(LocalDensity.current) { (maxWidth - 24.dp).roundToPx() }.coerceAtLeast(1)
    var pages by remember { mutableStateOf<List<Bitmap>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(file, width) {
        runCatching { withContext(Dispatchers.IO) { renderPdf(file, (width * 1.6f).toInt().coerceAtMost(2400)) } }
            .onSuccess { pages = it }.onFailure { failed = true }
    }
    val ready = pages
    when {
        failed -> Text(t("cashflow.documentUnreadable"), Modifier.align(Alignment.Center).padding(32.dp), color = Sb.colors.muted)
        ready == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = Sb.colors.accent)
            Text(t("cashflow.pdfViewLoading"), color = Sb.colors.muted, style = Sb.type.small)
        }
        else -> Zoomable {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(ready) { index, page ->
                    Image(
                        page.asImageBitmap(), t("cashflow.app.page", "page" to index + 1, "pages" to ready.size),
                        Modifier.fillMaxWidth().aspectRatio(page.width.toFloat() / page.height).clip(RoundedCornerShape(6.dp)).background(Color.White),
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }
        }
    }
}

/** At most this many pages are drawn: a statement of a hundred pages would not fit in the memory of a phone. */
private const val MAX_PAGES = 20

private fun renderPdf(file: File, width: Int): List<Bitmap> =
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            (0 until minOf(renderer.pageCount, MAX_PAGES)).map { index ->
                renderer.openPage(index).use { page ->
                    val bitmap = Bitmap.createBitmap(width, (width.toLong() * page.height / page.width).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
    }
