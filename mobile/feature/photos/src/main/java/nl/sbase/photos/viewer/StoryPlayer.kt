package nl.sbase.photos.viewer

import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import nl.sbase.photos.tw
import nl.sbase.photos.filled
import kotlinx.coroutines.isActive
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Pause
import nl.sbase.core.ui.icons.Play
import nl.sbase.core.ui.icons.Star
import nl.sbase.core.ui.icons.Volume2
import nl.sbase.core.ui.icons.VolumeX
import com.composables.icons.lucide.X
import kotlin.Long
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.photos.Asset
import nl.sbase.photos.Story
import nl.sbase.photos.StoryState
import nl.sbase.photos.assetUrl
import nl.sbase.photos.rememberPhotoActions
import nl.sbase.photos.storyDuration
import nl.sbase.photos.tintOf

/** Photos that play by themselves. Tap for the next or previous one, hold to pause, swipe to another story or down to close. */
@Composable
fun StoryPlayer(stories: List<Story>, start: Int, onClose: () -> Unit) {
    val navigate = LocalNavigate.current
    FullScreen(onClose, immersive = true) { close ->
        StoryContent(stories, start, close) {
            close()
            navigate(it)
        }
    }
}

@Composable
internal fun StoryContent(stories: List<Story>, start: Int, close: () -> Unit, onGo: (String) -> Unit) = SbTheme(SignalDark) { Playing(stories, start, close, onGo) }

@Composable
private fun Playing(stories: List<Story>, start: Int, close: () -> Unit, onGo: (String) -> Unit) {
    var state by remember { mutableStateOf(StoryState(story = start)) }
    var muted by remember { mutableStateOf(true) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var stars by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    val photos = rememberPhotoActions()
    val haptics = rememberHaptics()
    val calm = Sb.reducedMotion
    val story = stories.getOrNull(state.story) ?: return
    val asset = story.assets.getOrNull(state.item) ?: return
    LaunchedEffect(state.done) { if (state.done) close() }
    LaunchedEffect(state.story, state.item, state.isRunning) {
        // A video sets its own pace.
        if (!state.isRunning || asset.isVideo) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (isActive) withFrameMillis { now ->
            state = state.tick(stories, (now - last).coerceAtMost(200))
            last = now
        }
    }
    Preload(listOfNotNull(story.assets.getOrNull(state.item + 1), story.assets.getOrNull(state.item + 2), stories.getOrNull(state.story + 1)?.assets?.firstOrNull()))

    val chrome by animateFloatAsState(if (state.holding) 0f else 1f, if (calm) snap() else tween(150, easing = Motion.InOut), label = "chrome")
    val arrival = remember { Animatable(1f) }
    var from by remember { mutableIntStateOf(start) }
    var begun by remember { mutableIntStateOf(start) }
    val side = (state.story - from).coerceIn(-1, 1)
    LaunchedEffect(state.story) {
        if (state.story == from) return@LaunchedEffect
        if (!calm) {
            arrival.snapTo(0f)
            begun = state.story
            arrival.animateTo(1f, tween(300, easing = Motion.Ease))
        }
        from = state.story
    }
    // Before the effect above runs, the next story would show at its place for one frame.
    fun arrived() = if (side == 0 || calm) 1f else if (begun == state.story) arrival.value else 0f

    Box(
        Modifier.fillMaxSize().background(Color.Black).storyGestures(
            onTap = { left -> state = if (left) state.previous() else state.next(stories) },
            onHold = { state = state.copy(holding = it) },
            onSwipe = { toNext -> state = if (toNext) state.nextStory(stories) else state.previousStory() },
            onDrag = { drag = it }, onClose = close,
        ),
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = arrived()
                translationX = side * size.width / 3 * (1 - arrived())
            },
        ) {
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    translationX = drag.x * 0.5f
                    translationY = drag.y * 0.5f
                },
            ) {
                key(state.story, state.item) {
                    StoryMedia(
                        asset, playing = !state.holding && !state.paused, muted = muted, onReady = { state = state.copy(loading = false) },
                        onProgress = { state = state.copy(elapsed = it) }, onEnd = { state = state.next(stories) },
                    )
                }
            }
            val favorite = stars[asset.id] ?: asset.favorite
            StoryTop(
                story, state, asset, muted, Modifier.graphicsLayer { alpha = chrome }, onPause = { state = state.copy(paused = !state.paused) }, onMute = { muted = !muted }, onClose = close,
            )
            Row(
                Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = chrome }.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                    .navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 32.dp, bottom = 12.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically,
            ) {
                SbIconButton(
                    if (favorite) Lucide.Star.filled else Lucide.Star, t(if (favorite) "photos.unfavorite" else "photos.favorite"),
                    {
                        haptics.confirm()
                        stars = stars + (asset.id to !favorite)
                        photos.favorite(listOf(asset), !favorite)
                    },
                    tint = if (favorite) Sb.colors.accent else Color.White, iconSize = 24.dp,
                )
                if (story.eventId != null) Box(
                    Modifier.heightIn(min = 44.dp).clip(CircleShape).background(Color.White).tap(shape = CircleShape, scale = 1f) { onGo("/photos/event/${story.eventId}") }.padding(horizontal = 20.dp), Alignment.Center,
                ) { Text(t("photos.viewEvent"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = tw.zinc900) }
            }
        }
    }
}

@Composable
private fun StoryTop(story: Story, state: StoryState, asset: Asset, muted: Boolean, modifier: Modifier, onPause: () -> Unit, onMute: () -> Unit, onClose: () -> Unit) = Column(
    modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent))).safeDrawingPadding().padding(start = 12.dp, end = 12.dp, top = 9.6.dp, bottom = 24.dp),
) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        story.assets.forEachIndexed { index, item ->
            val filled = if (index < state.item) 1f else if (index > state.item) 0f else (state.elapsed.toFloat() / storyDuration(item)).coerceIn(0f, 1f)
            Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)).drawBehind { drawRect(Color.White, size = size.copy(width = size.width * filled)) })
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(story.title, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(story.subtitle, style = Sb.type.small, color = tw.zinc200, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SbIconButton((if (state.paused) Lucide.Play else Lucide.Pause).filled, t(if (state.paused) "photos.play" else "photos.pause"), onPause, tint = Color.White, size = 44.dp, iconSize = 20.dp)
        if (asset.isVideo) SbIconButton(if (muted) Lucide.VolumeX else Lucide.Volume2, t(if (muted) "photos.unmute" else "photos.mute"), onMute, tint = Color.White, size = 44.dp, iconSize = 20.dp)
        SbIconButton(Lucide.X, t("photos.close"), onClose, tint = Color.White, size = 44.dp, iconSize = 24.dp)
    }
}

@Composable
private fun StoryMedia(asset: Asset, playing: Boolean, muted: Boolean, onReady: () -> Unit, onProgress: (Long) -> Unit, onEnd: () -> Unit) {
    val ready by rememberUpdatedState(onReady)
    val progress by rememberUpdatedState(onProgress)
    val ended by rememberUpdatedState(onEnd)
    Box(Modifier.fillMaxSize().background(tintOf(asset).copy(alpha = 0.4f)).clipToBounds(), contentAlignment = Alignment.Center) {
        // The photo itself, blurred, fills what its shape leaves open.
        if (asset.isReady) SbImage(assetUrl(asset.id, "thumb"), null, Modifier.fillMaxSize().graphicsLayer {
            alpha = 0.4f
            scaleX = 1.1f
            scaleY = 1.1f
        }.blur(40.dp), ContentScale.Crop)
        if (asset.isReady) FullPhoto(asset, Modifier.fillMaxSize()) { if (!asset.isVideo) ready() }
        if (asset.isVideo && asset.isReady) {
            val video = rememberVideo(assetUrl(asset.id, "video"), playing, muted = true)
            LaunchedEffect(muted) { video.mute(muted) }
            LaunchedEffect(video.hasFrame) { if (video.hasFrame) ready() }
            LaunchedEffect(video.hasEnded, video.hasFailed) { if (video.hasEnded || video.hasFailed) ended() }
            LaunchedEffect(video.position) { progress(video.position) }
            VideoSurface(video, Modifier.fillMaxSize())
        }
        if (!asset.isReady) LaunchedEffect(asset.id) { ready() }
    }
}

private fun Modifier.storyGestures(
    onTap: (left: Boolean) -> Unit, onHold: (Boolean) -> Unit, onSwipe: (next: Boolean) -> Unit, onDrag: (Offset) -> Unit, onClose: () -> Unit,
): Modifier = this.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown()
        val started = down.uptimeMillis
        var held = false
        var x = 0f
        var y = 0f
        var end = started
        while (true) {
            val event = if (held) awaitPointerEvent() else withTimeoutOrNull(220) { awaitPointerEvent() }
            if (event == null) {
                if (abs(x) < viewConfiguration.touchSlop && abs(y) < viewConfiguration.touchSlop) {
                    held = true
                    onHold(true)
                }
                continue
            }
            val change = event.changes.first()
            if (change.isConsumed) {
                if (held) onHold(false)
                onDrag(Offset.Zero)
                return@awaitEachGesture
            }
            x = change.position.x - down.position.x
            y = change.position.y - down.position.y
            end = change.uptimeMillis
            if (!change.pressed) break
            onDrag(Offset(x, y))
        }
        if (held) onHold(false)
        val slop = viewConfiguration.touchSlop
        when {
            abs(x) < slop && abs(y) < slop -> if (!held && end - started < 400) onTap(down.position.x < size.width / 2f)
            abs(x) > abs(y) && abs(x) > size.width * 0.12f -> onSwipe(x < 0)
            y > size.height * 0.12f -> {
                onClose()
                return@awaitEachGesture
            }
        }
        onDrag(Offset.Zero)
    }
}
