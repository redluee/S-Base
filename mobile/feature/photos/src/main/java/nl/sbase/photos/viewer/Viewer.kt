package nl.sbase.photos.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Trash2
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.photos.Asset
import nl.sbase.photos.AssetQuery
import nl.sbase.photos.PhotoText
import nl.sbase.photos.assetUrl
import nl.sbase.photos.newestFirst
import nl.sbase.photos.rememberPages
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.tintOf

/** Every photo of a query, starting at one of them. [first] is shown until the rest is there. */
@Composable
fun QueryViewer(query: AssetQuery, first: List<Asset>, startId: String, onClose: () -> Unit, oldestFirst: Boolean = false) {
    val pages = rememberPages(query)
    // The opened photo may be on a later page than the first.
    val found = pages.assets.any { it.id == startId }
    LaunchedEffect(pages.assets.size, found) { if (!found) pages.loadMore() }
    val assets = if (found) pages.assets else first
    Viewer(if (oldestFirst && found) assets.reversed() else assets, startId, onClose, onEnd = pages.loadMore)
}

@Composable
fun Viewer(assets: List<Asset>, startId: String, onClose: () -> Unit, onEnd: () -> Unit = {}, onShow: (String) -> Unit = {}) {
    var chrome by remember { mutableStateOf(true) }
    FullScreen(onClose, immersive = !chrome) { close -> ViewerContent(assets, startId, chrome, { chrome = it }, close, onEnd, onShow) }
}

/**
 * Keeps photos in place that left the list for another reason than the trash, like a favourite that lost its star:
 * nothing should jump away under the fingers of the user.
 */
internal fun keepShown(before: List<Asset>, now: List<Asset>, gone: Set<String>): List<Asset> {
    val ids = now.mapTo(HashSet()) { it.id }
    val missing = before.filter { it.id !in ids && it.id !in gone }
    if (missing.isEmpty()) return now.filter { it.id !in gone }
    val newest = (before.first().takenAt >= before.last().takenAt)
    return (now.filter { it.id !in gone } + missing).sortedWith(if (newest) newestFirst else newestFirst.reversed())
}

@Composable
internal fun ViewerContent(
    source: List<Asset>, startId: String, chrome: Boolean, onChrome: (Boolean) -> Unit, close: () -> Unit, onEnd: () -> Unit = {}, onShow: (String) -> Unit = {},
) {
    val photos = rememberPhotoActions()
    val haptics = rememberHaptics()
    val navigate = LocalNavigate.current
    var gone by remember { mutableStateOf(emptySet<String>()) }
    var stars by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    val shown = remember { arrayOf(source) }
    val assets = remember(source, gone) { keepShown(shown[0], source, gone).also { shown[0] = it } }
    val pager = rememberPagerState(assets.indexOfFirst { it.id == startId }.coerceAtLeast(0)) { assets.size }
    var details by remember { mutableStateOf(false) }
    var live by remember { mutableStateOf<String?>(null) }
    var pulled by remember { mutableStateOf(0f) }
    if (assets.isEmpty()) {
        LaunchedEffect(Unit) { close() }
        return
    }
    val index = pager.currentPage.coerceIn(assets.indices)
    val asset = assets[index]
    val favorite = stars[asset.id] ?: asset.favorite
    val end by rememberUpdatedState(onEnd)
    val report by rememberUpdatedState(onShow)
    LaunchedEffect(asset.id) { report(asset.id) }
    LaunchedEffect(index, assets.size) { if (index >= assets.size - 6) end() }
    Preload(listOfNotNull(assets.getOrNull(index + 2), assets.getOrNull(index - 2)))

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - 0.75f * pulled)).semantics { contentDescription = t("photos.photo") }) {
        HorizontalPager(pager, Modifier.fillMaxSize(), pageSpacing = 16.dp, beyondViewportPageCount = 1, key = { assets.getOrNull(it)?.id ?: it }) { page ->
            val item = assets.getOrNull(page) ?: return@HorizontalPager
            AssetPage(
                item, active = page == pager.settledPage, chrome = chrome && !pager.isScrollInProgress, live = live == item.id, onLiveEnd = { live = null },
                onTap = { onChrome(!chrome) },
                onPull = { pull ->
                    if (pull == Pull.Close) close() else {
                        haptics.threshold()
                        details = true
                    }
                },
                onLeaving = { if (page == pager.currentPage) pulled = it },
            )
        }
        AnimatedVisibility(chrome && pulled < 0.1f, Modifier.align(Alignment.TopCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))).safeDrawingPadding().padding(start = 4.dp, end = 8.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SbIconButton(Lucide.ArrowLeft, t("photos.back"), close, tint = Color.White)
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(PhotoText.shortDay(asset.takenAt), style = Sb.type.title, color = Color.White)
                    Text("${PhotoText.time(asset.takenAt)} · ${t("photos.position", "index" to index + 1, "total" to assets.size)}", style = Sb.type.small, color = Color.White.copy(alpha = 0.75f))
                }
                if (asset.hasLive && asset.isReady) SbChip(t("photos.live"), live == asset.id, { live = if (live == asset.id) null else asset.id })
            }
        }
        AnimatedVisibility(chrome && pulled < 0.1f, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))).safeDrawingPadding().padding(top = 20.dp, bottom = 4.dp),
                Arrangement.SpaceEvenly, Alignment.CenterVertically,
            ) {
                SbIconButton(Lucide.Share2, t("photos.share"), { photos.send(listOf(asset)) }, tint = Color.White)
                SbIconButton(
                    Lucide.Star, t(if (favorite) "photos.unfavorite" else "photos.favorite"),
                    {
                        haptics.confirm()
                        stars = stars + (asset.id to !favorite)
                        photos.favorite(listOf(asset), !favorite)
                    },
                    tint = if (favorite) Sb.colors.accent else Color.White,
                )
                SbIconButton(Lucide.Info, t("photos.details"), { details = true }, tint = Color.White)
                SbIconButton(Lucide.Download, t("photos.download"), { photos.download(listOf(asset)) }, tint = Color.White)
                SbIconButton(
                    Lucide.Trash2, t("photos.toTrash"),
                    {
                        haptics.confirm()
                        gone = gone + asset.id
                        photos.trash(listOf(asset))
                    },
                    tint = Color.White,
                )
            }
        }
    }
    if (details) DetailsSheet(asset, { details = false }) { route ->
        details = false
        close()
        navigate(route)
    }
}

/** Gets the neighbours of a photo ready, so swiping on never waits. */
@Composable
fun Preload(assets: List<Asset>, variant: String = "screen") {
    val context = LocalContext.current
    val core = LocalCore.current
    LaunchedEffect(assets.map { it.id }) {
        for (asset in assets) if (asset.isReady) {
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(core.media(assetUrl(asset.id, variant))).size(coil3.size.Size.ORIGINAL).build())
        }
    }
}

/** The photo as large as it is known, over the small one that is already there. */
@Composable
fun FullPhoto(asset: Asset, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit, onState: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val core = LocalCore.current
    val request = remember(asset.id) { ImageRequest.Builder(context).data(core.media(assetUrl(asset.id, "screen"))).size(coil3.size.Size.ORIGINAL).build() }
    var shown by remember(asset.id) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        // Without a connection a photo that was never opened still shows its colour and shape.
        if (!shown && scale == ContentScale.Fit) Box(Modifier.aspectRatio(asset.width.toFloat().coerceAtLeast(1f) / asset.height.coerceAtLeast(1)).background(tintOf(asset)))
        SbImage(assetUrl(asset.id, "thumb"), null, Modifier.fillMaxSize(), scale)
        AsyncImage(request, PhotoText.describe(asset), Modifier.fillMaxSize(), contentScale = scale, onSuccess = {
            shown = true
            onState(true)
        }, onError = { onState(false) })
    }
}

@Composable
private fun AssetPage(
    asset: Asset, active: Boolean, chrome: Boolean, live: Boolean, onLiveEnd: () -> Unit, onTap: () -> Unit, onPull: (Pull) -> Unit, onLeaving: (Float) -> Unit,
) {
    val stage = remember(asset.id) { StageState() }
    LaunchedEffect(active) { if (!active) stage.zoom = Zoom() }
    LaunchedEffect(stage) { androidx.compose.runtime.snapshotFlow { stage.leaving }.collect { onLeaving(it) } }
    val video = if (asset.isVideo && asset.isReady && active) rememberVideo(assetUrl(asset.id, "video"), playing = true) else null
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().photoStage(stage, asset.width, asset.height, zooms = asset.isReady && !asset.isVideo, onTap, onPull), contentAlignment = Alignment.Center) {
            when {
                asset.status == "failed" -> Waiting(t("photos.processingFailed"), failed = true)
                !asset.isReady -> Waiting(t("photos.processing"), failed = false)
                else -> {
                    FullPhoto(asset, Modifier.fillMaxSize())
                    if (video != null) VideoSurface(video, Modifier.fillMaxSize())
                    if (live && active) LivePhoto(asset, onLiveEnd)
                }
            }
        }
        if (video != null && chrome) {
            VideoButton(video)
            VideoTimeline(video, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 64.dp))
        }
    }
}

@Composable
private fun LivePhoto(asset: Asset, onEnd: () -> Unit) {
    val video = rememberVideo(assetUrl(asset.id, "live"), playing = true)
    LaunchedEffect(video.hasEnded, video.hasFailed) { if (video.hasEnded || video.hasFailed) onEnd() }
    VideoSurface(video, Modifier.fillMaxSize())
}

@Composable
private fun Waiting(text: String, failed: Boolean) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    if (failed) Icon(Lucide.CircleAlert, null, Modifier.size(32.dp), tint = Color.White) else CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
    Text(text, color = Color.White.copy(alpha = 0.8f))
}
