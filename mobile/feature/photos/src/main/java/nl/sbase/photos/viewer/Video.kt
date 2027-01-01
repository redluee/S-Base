package nl.sbase.photos.viewer

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.photos.PhotoText

/** Parts of videos that were played stay on the phone for a while. */
@OptIn(UnstableApi::class)
private object VideoCache {
    private var cache: SimpleCache? = null

    @Synchronized
    fun of(context: Context): SimpleCache = cache ?: SimpleCache(
        File(context.cacheDir, "videos"), LeastRecentlyUsedCacheEvictor(600L * 1024 * 1024), StandaloneDatabaseProvider(context),
    ).also { cache = it }
}

@Stable
@OptIn(UnstableApi::class)
class VideoState(core: Core, url: String, loop: Boolean, startMuted: Boolean) {
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(true)
        private set
    var hasFailed by mutableStateOf(false)
        private set
    var hasEnded by mutableStateOf(false)
        private set
    var hasFrame by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0)
    var duration by mutableLongStateOf(0)
        private set
    var isMuted by mutableStateOf(startMuted)
        private set

    val player: ExoPlayer = ExoPlayer.Builder(core.context)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                CacheDataSource.Factory().setCache(VideoCache.of(core.context.applicationContext))
                    .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(core.api.http))
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR),
            ),
        )
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), !startMuted)
        .setHandleAudioBecomingNoisy(true)
        .build()

    init {
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                isPlaying = player.isPlaying
                isBuffering = player.playbackState == Player.STATE_BUFFERING
                hasEnded = player.playbackState == Player.STATE_ENDED
                duration = player.duration.coerceAtLeast(0)
            }

            override fun onRenderedFirstFrame() {
                hasFrame = true
            }

            override fun onPlayerError(error: PlaybackException) {
                hasFailed = true
            }
        })
        player.volume = if (startMuted) 0f else 1f
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        core.media(url)?.let { player.setMediaItem(MediaItem.fromUri(it.toString())) }
        player.prepare()
    }

    fun toggle() {
        if (hasFailed) {
            hasFailed = false
            player.prepare()
            player.play()
        } else if (player.isPlaying) player.pause() else {
            if (hasEnded) player.seekTo(0)
            player.play()
        }
    }

    fun mute(on: Boolean) {
        isMuted = on
        player.volume = if (on) 0f else 1f
    }

    fun seek(to: Long) {
        position = to
        player.seekTo(to)
    }
}

/** A player that exists as long as this is on screen, and pauses when the app goes to the background. */
@Composable
fun rememberVideo(url: String, playing: Boolean, loop: Boolean = false, muted: Boolean = false): VideoState {
    val core = LocalCore.current
    val state = remember(url) { VideoState(core, url, loop, muted) }
    DisposableEffect(state) { onDispose { state.player.release() } }
    LaunchedEffect(state, playing) { if (playing) state.player.play() else state.player.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { state.player.pause() }
    LaunchedEffect(state) {
        while (isActive) {
            state.position = state.player.currentPosition
            delay(120)
        }
    }
    return state
}

@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(state: VideoState, modifier: Modifier = Modifier, crop: Boolean = false) {
    val context = LocalContext.current
    AndroidView(
        factory = {
            (android.view.LayoutInflater.from(context).inflate(nl.sbase.photos.R.layout.photo_player, null) as PlayerView).apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                isClickable = false
                isFocusable = false
            }
        },
        modifier = modifier,
        update = {
            it.resizeMode = if (crop) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            it.player = state.player
            it.keepScreenOn = state.isPlaying
        },
        onRelease = { it.player = null },
    )
}

@Composable
fun VideoButton(state: VideoState, modifier: Modifier = Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    if (state.isBuffering && !state.hasFailed) CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
    else SbIconButton(
        if (state.isPlaying) Lucide.Pause else Lucide.Play, t(if (state.isPlaying) "photos.pause" else "photos.play"), state::toggle,
        tint = Color.White, fill = Color.Black.copy(alpha = 0.5f), size = 68.dp, iconSize = 30.dp,
    )
}

@Composable
fun VideoTimeline(state: VideoState, modifier: Modifier = Modifier) {
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    val length = state.duration.coerceAtLeast(1)
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(PhotoText.duration(scrubbing?.let { (it * length).toLong() } ?: state.position), style = Sb.type.small, color = Color.White)
        Slider(
            scrubbing ?: (state.position.toFloat() / length).coerceIn(0f, 1f),
            {
                scrubbing = it
                state.seek((it * length).toLong())
            },
            Modifier.weight(1f).semantics { contentDescription = t("app.photos.scrub") },
            onValueChangeFinished = { scrubbing = null },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
        )
        Text(PhotoText.duration(state.duration), style = Sb.type.small, color = Color.White)
        SbIconButton(if (state.isMuted) Lucide.VolumeX else Lucide.Volume2, t(if (state.isMuted) "photos.unmute" else "photos.mute"), { state.mute(!state.isMuted) }, tint = Color.White)
    }
}
