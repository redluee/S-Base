package nl.sbase.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Undo2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Gate
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t

/** Short messages and undo, at the bottom of the app. */
class Notices {
    data class Notice(val text: String, val isError: Boolean)
    data class Undo(val text: String, val action: suspend () -> Unit)

    internal var notice by mutableStateOf<Notice?>(null)
    internal val undos = mutableStateListOf<Undo>()
    internal var stamp by mutableLongStateOf(0)

    /** Space that the current page needs at the bottom, for a navigation bar of its own. Set it back to 0 on leaving. */
    var room by mutableStateOf(0.dp)

    fun say(text: String) {
        notice = Notice(text, false)
        stamp++
    }

    fun error(text: String) {
        notice = Notice(text, true)
        stamp++
    }

    /** Offers to take back what was just done, for five seconds. Several undos stack, newest first. */
    fun undo(text: String, action: suspend () -> Unit) {
        undos += Undo(text, action)
        stamp++
    }
}

val LocalNotices = staticCompositionLocalOf { Notices() }

/** Goes to a route of the app; an address outside it opens in the browser. */
val LocalNavigate = staticCompositionLocalOf<(String) -> Unit> { {} }
val LocalBack = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun BoxScope.NoticeHost(notices: Notices) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    LaunchedEffect(notices.stamp) {
        if (notices.notice != null || notices.undos.isNotEmpty()) {
            delay(5_000)
            notices.notice = null
            notices.undos.clear()
        }
    }
    Column(
        Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(bottom = notices.room).padding(16.dp).padding(end = 72.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedVisibility(notices.undos.isNotEmpty(), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            var last by remember { mutableStateOf<Notices.Undo?>(null) }
            notices.undos.lastOrNull()?.let { last = it }
            Row(
                Modifier.tap(shape = CircleShape) {
                    val undo = notices.undos.removeLastOrNull() ?: return@tap
                    haptics.tick()
                    notices.stamp++
                    scope.launch { undo.action() }
                }.background(Sb.colors.raised, CircleShape).heightIn(min = 52.dp).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Undo2, null, Modifier.size(20.dp), tint = Sb.colors.accent)
                Text(t("app.undo") + (last?.text?.let { " · $it" } ?: ""), style = Sb.type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        AnimatedVisibility(notices.notice != null, enter = slideInVertically { it } + fadeIn(), exit = fadeOut()) {
            var last by remember { mutableStateOf<Notices.Notice?>(null) }
            notices.notice?.let { last = it }
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (last?.isError == true) Sb.colors.dangerSurface else Sb.colors.raised)
                    .padding(horizontal = 16.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (last?.isError == true) Icon(Lucide.TriangleAlert, null, Modifier.size(18.dp), tint = Sb.colors.danger)
                Text(last?.text.orEmpty(), style = Sb.type.label)
            }
        }
    }
}

/**
 * The frame of a page: title, back button, actions and the state of the connection. [title] uses the display font
 * only when [large]; a detail page uses a normal title.
 */
@Composable
fun SbScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = LocalBack.current,
    large: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    fab: (@Composable () -> Unit)? = null,
    bottom: (@Composable () -> Unit)? = null,
    maxWidth: Dp = 720.dp,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    Column(modifier.fillMaxSize().background(Sb.colors.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) SbIconButton(Lucide.ArrowLeft, t("app.back"), onBack) else Gap(12.dp)
            Text(
                title,
                Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
                style = if (large) Sb.type.display.copy(fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)) else Sb.type.heading.copy(fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp)),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            SyncHint()
            actions()
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val room = if (fab != null) 96.dp else 24.dp
            val system = if (bottom == null) WindowInsets.safeDrawing.bottomPadding() else 0.dp
            Box(Modifier.widthIn(max = maxWidth).fillMaxSize()) { content(PaddingValues(bottom = room + system)) }
            if (fab != null) Box(Modifier.align(Alignment.BottomEnd).then(if (bottom == null) Modifier.navigationBarsPadding() else Modifier).padding(20.dp)) { fab() }
        }
        bottom?.invoke()
    }
}

@Composable
private fun WindowInsets.bottomPadding(): Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    return with(density) { getBottom(density).toDp() }
}

/** Tells in the header that the page is offline or that something still has to be sent. Opens the overview of it. */
@Composable
fun SyncHint() {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val gate by core.session.gate.collectAsStateWithLifecycle()
    val pending by core.store.pending.collectAsStateWithLifecycle()
    val refused = pending.any { it.isRefused }
    val waits by androidx.compose.runtime.produceState(false, pending.size) {
        value = if (pending.isEmpty()) false else { delay(1_500); true }
    }
    val (icon, color, label) = when {
        refused -> Triple(Lucide.TriangleAlert, Sb.colors.danger, t("app.syncRefused"))
        gate != Gate.Open -> Triple(Lucide.CloudOff, Sb.colors.warning, t("app.loginNeeded"))
        !online -> Triple(Lucide.CloudOff, Sb.colors.muted, t("app.offline"))
        waits -> Triple(Lucide.RefreshCw, Sb.colors.muted, t("app.syncing"))
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SbIconButton(icon, label, { navigate("/sync") }, tint = color, iconSize = 20.dp)
    }
}

@Composable
fun PullRefresh(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // Only a pull shows the spinner; refreshes in the background stay silent.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) { if (!refreshing) pulled = false }
    LaunchedEffect(pulled) {
        if (pulled) {
            delay(8_000)
            pulled = false
        }
    }
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        pulled, {
            pulled = true
            onRefresh()
        },
        modifier.fillMaxSize(), state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state, pulled, Modifier.align(Alignment.TopCenter),
                containerColor = Sb.colors.raised, color = Sb.colors.accent,
            )
        },
        content = content,
    )
}

/** Shows the data, or why there is none. Data that is there stays visible while it refreshes or when that fails. */
@Composable
fun <T : Any> Loaded(
    state: DocState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    skeleton: @Composable () -> Unit = { ListSkeleton() },
    content: @Composable (T) -> Unit,
) {
    val data = state.data
    when {
        data != null -> content(data)
        state.isLoading -> skeleton()
        else -> FailureState(state.error, onRetry, modifier)
    }
}

@Composable
fun FailureState(error: ApiException?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val offline = error == null || error.isOffline
    EmptyState(
        icon = if (offline) Lucide.CloudOff else Lucide.TriangleAlert,
        title = if (offline) t("app.notOnPhone") else error.message.orEmpty(),
        text = if (offline) t("app.notOnPhoneDetail") else null,
        modifier = modifier,
    ) { SbButton(t("app.retry"), onRetry, icon = Lucide.RefreshCw) }
}

@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    text: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(32.dp), tint = Sb.colors.muted)
        Text(title, style = Sb.type.title, textAlign = TextAlign.Center)
        if (text != null) Text(text, style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
        if (action != null) {
            Gap(4.dp)
            action()
        }
    }
}

/** A grey shape that breathes while the real thing loads. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, radius: Dp = Sb.colors.controlRadius) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        0.5f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "skeletonAlpha",
    )
    Box(modifier.graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(radius)).background(Sb.colors.surface))
}

@Composable
fun ListSkeleton(rows: Int = 7, height: Dp = 64.dp) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(rows) { Skeleton(Modifier.fillMaxWidth().height(height)) }
    }
}
