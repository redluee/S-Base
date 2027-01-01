package nl.sbase.photos.viewer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.X
import kotlin.math.abs
import kotlinx.coroutines.isActive
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.photos.Asset
import nl.sbase.photos.Story
import nl.sbase.photos.StoryState
import nl.sbase.photos.assetUrl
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
internal fun StoryContent(stories: List<Story>, start: Int, close: () -> Unit, onGo: (String) -> Unit) {
    var state by remember { mutableStateOf(StoryState(story = start)) }
    var muted by remember { mutableStateOf(true) }
    var pull by remember { mutableFloatStateOf(0f) }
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

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - (pull / 1600f).coerceIn(0f, 0.7f))).storyGestures(
            onTap = { left -> state = if (left) state.previous() else state.next(stories) },
            onHold = { state = state.copy(holding = it) },
            onSwipe = { toNext -> state = if (toNext) state.nextStory(stories) else state.previousStory() },
            onPull = { pull = it }, onClose = close,
        ).graphicsLayer {
            translationY = pull
            val size = 1f - (pull / 6000f).coerceIn(0f, 0.15f)
            scaleX = size
            scaleY = size
        },
    ) {
        AnimatedContent(
            state.story to state.item,
            transitionSpec = {
                val side = targetState.first.compareTo(initialState.first)
                if (side == 0) fadeIn() togetherWith fadeOut()
                else (slideInHorizontally { it * side } + fadeIn()) togetherWith (slideOutHorizontally { -it * side } + fadeOut())
            },
            label = "story",
        ) { (shownStory, shownItem) ->
            val shown = stories.getOrNull(shownStory)?.assets?.getOrNull(shownItem) ?: return@AnimatedContent
            val current = shownStory == state.story && shownItem == state.item
            StoryMedia(
                shown, playing = current && !state.holding && !state.paused, muted = muted,
                onReady = { if (current) state = state.copy(loading = false) },
                onProgress = { if (current) state = state.copy(elapsed = it) },
                onEnd = { if (current) state = state.next(stories) },
            )
        }
        Box(Modifier.fillMaxWidth().height(180.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(180.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))))
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), Arrangement.spacedBy(3.dp)) {
                story.assets.forEachIndexed { index, item ->
                    val filled = if (index < state.item) 1f else if (index > state.item) 0f else (state.elapsed.toFloat() / storyDuration(item)).coerceIn(0f, 1f)
                    Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxWidth(filled).fillMaxHeight().background(Color.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(story.title, style = Sb.type.heading, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(story.subtitle, style = Sb.type.small, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (asset.isVideo) SbIconButton(if (muted) Lucide.VolumeX else Lucide.Volume2, t(if (muted) "photos.unmute" else "photos.mute"), { muted = !muted }, tint = Color.White)
                SbIconButton(if (state.paused) Lucide.Play else Lucide.Pause, t(if (state.paused) "photos.play" else "photos.pause"), { state = state.copy(paused = !state.paused) }, tint = Color.White)
                SbIconButton(Lucide.X, t("photos.close"), close, tint = Color.White)
            }
            Box(Modifier.weight(1f))
            if (story.eventId != null) SbButton(
                t("photos.viewEvent"), { onGo("/photos/event/${story.eventId}") }, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 20.dp), ButtonKind.Default,
            )
        }
    }
}

@Composable
private fun StoryMedia(asset: Asset, playing: Boolean, muted: Boolean, onReady: () -> Unit, onProgress: (Long) -> Unit, onEnd: () -> Unit) {
    val ready by rememberUpdatedState(onReady)
    val progress by rememberUpdatedState(onProgress)
    val ended by rememberUpdatedState(onEnd)
    Box(Modifier.fillMaxSize().background(tintOf(asset).copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
        // The photo itself, blurred, fills what its shape leaves open.
        if (asset.isReady) SbImage(assetUrl(asset.id, "thumb"), null, Modifier.fillMaxSize().graphicsLayer { alpha = 0.45f }.blur(36.dp), ContentScale.Crop)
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
    onTap: (left: Boolean) -> Unit, onHold: (Boolean) -> Unit, onSwipe: (next: Boolean) -> Unit, onPull: (Float) -> Unit, onClose: () -> Unit,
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
                onPull(0f)
                return@awaitEachGesture
            }
            x = change.position.x - down.position.x
            y = change.position.y - down.position.y
            end = change.uptimeMillis
            if (!change.pressed) break
            if (abs(y) > abs(x)) onPull(y.coerceAtLeast(0f))
        }
        if (held) onHold(false)
        val slop = viewConfiguration.touchSlop
        when {
            abs(x) < slop && abs(y) < slop -> if (!held && end - started < 400) onTap(down.position.x < size.width * 0.35f)
            abs(x) > abs(y) && abs(x) > size.width * 0.12f -> onSwipe(x < 0)
            y > size.height * 0.12f -> {
                onClose()
                return@awaitEachGesture
            }
        }
        onPull(0f)
    }
}
