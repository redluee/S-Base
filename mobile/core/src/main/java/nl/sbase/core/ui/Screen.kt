package nl.sbase.core.ui

import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.contentDescription
import nl.sbase.core.app.AppModule
import nl.sbase.core.app.Modules
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Gate
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t

val LocalNotices = staticCompositionLocalOf { Notices() }

/** Goes to a route of the app; an address outside it opens in the browser. */
val LocalNavigate = staticCompositionLocalOf<(String) -> Unit> { {} }
val LocalBack = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The frame of a page: the bar with the icon of the module, the title and the actions of the page. There is no back button: Android has its
 * own gesture for that. Give [onBack] only when going back has to do something else than leaving the page, such as asking about unsaved
 * changes. The icon goes to the start of the module, and from there to the dashboard.
 */
@Composable
fun SbScreen(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: (@Composable () -> Unit)? = null,
    bottom: (@Composable () -> Unit)? = null,
    maxWidth: Dp = 720.dp,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val notices = LocalNotices.current
    val isFin = Sb.isFin
    SideEffect { notices.isFin = isFin }
    val visit = remember { Visit() }
    CompositionLocalProvider(LocalVisit provides visit) {
        Column(modifier.fillMaxSize().background(Sb.colors.background).nestedScroll(visit.watch)) {
            ModuleBar(title, actions)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                val room = if (fab != null) 96.dp else 24.dp
                val system = if (bottom == null) WindowInsets.safeDrawing.bottomPadding() else 0.dp
                Box(Modifier.widthIn(max = maxWidth).fillMaxSize()) { content(PaddingValues(bottom = room + system)) }
                if (fab != null) Box(Modifier.align(Alignment.BottomEnd).then(if (bottom == null) Modifier.navigationBarsPadding() else Modifier).padding(end = 16.dp, bottom = 20.dp)) { fab() }
            }
            bottom?.invoke()
        }
    }
}

/** The module of the page that is in front, from its route. [LocalModule] wins, for places without a route. */
@Composable
fun currentModule(): AppModule? {
    val given = LocalModule.current
    val route = (LocalLifecycleOwner.current as? NavBackStackEntry)?.destination?.route
    return given ?: remember(route) { route?.let(Modules::forPath) }
}

val LocalModule = staticCompositionLocalOf<AppModule?> { null }

@Composable
fun ModuleBar(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    val module = currentModule()
    val navigate = LocalNavigate.current
    val route = (LocalLifecycleOwner.current as? NavBackStackEntry)?.destination?.route
    // A page that stays dark in the light theme, or the other way around.
    if (Sb.colors.isLight != Look.isLight) SystemIcons(Sb.colors.isLight)
    Column(Modifier.fillMaxWidth().background(Sb.colors.bar)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(start = if (module != null) 10.dp else 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (module != null) {
                val isHome = route?.substringBefore('?') == module.href
                Box(
                    Modifier.size(44.dp).tap(shape = CircleShape) { navigate(if (isHome) "/dashboard" else module.href) }
                        .semantics { contentDescription = if (isHome) t("common.page.toDashboard") else module.title },
                    contentAlignment = Alignment.Center,
                ) { ModuleBadge(module, size = 32.dp) }
                Gap(6.dp)
            }
            Text(
                title, Modifier.weight(1f).padding(end = 8.dp).semantics { heading() }, style = Sb.type.bar,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            SyncHint()
            actions()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Sb.colors.barLine))
    }
}

/** Whether the clock at the top and the buttons at the bottom of Android stand on something light, for as long as this is there. */
@Composable
fun SystemIcons(onLight: Boolean, bottomOnLight: Boolean = onLight) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, onLight, bottomOnLight) {
        val bars = WindowCompat.getInsetsController(window, view)
        fun show(top: Boolean, bottom: Boolean) {
            bars.isAppearanceLightStatusBars = top
            bars.isAppearanceLightNavigationBars = bottom
        }
        show(onLight, bottomOnLight)
        onDispose { show(Look.isLight, Look.isLight) }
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
