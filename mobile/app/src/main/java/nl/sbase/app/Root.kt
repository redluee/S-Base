package nl.sbase.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.NoticeHost
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbTheme
import nl.sbase.pulse.ui.ImpersonationBar

private typealias Scope = AnimatedContentTransitionScope<NavBackStackEntry>

@Composable
fun Root(
    core: Core,
    lock: AppLock,
    route: String?,
    onRouteTaken: () -> Unit,
    shared: Shared?,
    onSharedTaken: () -> Unit,
) {
    val notices = remember { Notices() }
    val credentials by core.session.credentials.collectAsStateWithLifecycle()
    SbTheme {
        CompositionLocalProvider(LocalCore provides core, LocalNotices provides notices) {
            Box(Modifier.fillMaxSize().background(Sb.colors.background)) {
                when {
                    lock.isLocked -> Locked(lock)
                    credentials.account == null -> LoginFlow(core) {}
                    else -> Pages(core, lock, notices, route, onRouteTaken, shared, onSharedTaken)
                }
                NoticeHost(notices)
            }
        }
    }
}

@Composable
private fun Locked(lock: AppLock) {
    LaunchedEffect(Unit) { lock.unlock() }
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_mark), null, Modifier.size(140.dp), tint = Sb.colors.accent)
        SbButton(t("shell.unlock"), lock::unlock, kind = ButtonKind.Outline)
    }
}

@Composable
private fun Pages(
    core: Core,
    lock: AppLock,
    notices: Notices,
    route: String?,
    onRouteTaken: () -> Unit,
    shared: Shared?,
    onSharedTaken: () -> Unit,
) {
    val controller = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    val navigate = remember(controller) { { path: String -> controller.go(path, core, context, notices) } }
    val back: () -> Unit = remember(controller) {
        { if (!controller.popBackStack()) controller.navigate(HOME) { popUpTo(0) } }
    }
    val calm = Sb.reducedMotion
    CompositionLocalProvider(LocalNavigate provides navigate, LocalBack provides back) {
        val imitating = core.session.credentials.collectAsStateWithLifecycle().value.account?.isImpersonated == true
        Column(Modifier.fillMaxSize()) {
            if (imitating) ImpersonationBar(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp))
            NavHost(
                controller, HOME, Modifier.weight(1f).then(if (imitating) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                enterTransition = { if (calm) fadeIn(tween(120)) else forwardIn() },
                exitTransition = { if (calm) fadeOut(tween(120)) else forwardOut() },
                popEnterTransition = { if (calm) fadeIn(tween(120)) else backIn() },
                popExitTransition = { if (calm) fadeOut(tween(120)) else backOut() },
            ) {
                composable("/settings") { SettingsScreen(lock) }
                composable("/sync") { SyncScreen() }
                composable("/login") { LoginFlow(core, onDone = back) }
                for (feature in core.features) with(feature) { screens(core) }
                if (core.features.none { it.id == "dashboard" }) composable(HOME) { ModuleList() }
            }
        }
        val take by rememberUpdatedState(onRouteTaken)
        LaunchedEffect(route) {
            if (route != null) {
                take()
                navigate(route)
            }
        }
        if (shared != null) ShareSheet(shared, onSharedTaken)
    }
}

const val HOME = "/dashboard"

private fun NavHostController.go(path: String, core: Core, context: android.content.Context, notices: Notices) {
    val server = core.session.current.server
    val local = if (server != null && path.startsWith("$server/")) path.removePrefix(server) else path
    if (!local.startsWith("/")) return core.files.browse(context, local)
    val target = if (local == "/" || local.isEmpty()) HOME else local
    try {
        val current = currentDestination
        // The same shortcut or widget may be used twice in a row; its parameters then have to count again.
        val again = '?' in target && target.substringBefore('?') != HOME &&
            current?.route?.substringBefore('?') == target.substringBefore('?')
        navigate(target) {
            if (again) popUpTo(current.id) { inclusive = true } else launchSingleTop = true
        }
    } catch (_: IllegalArgumentException) {
        val module = Modules.all.firstOrNull { !it.external && target.startsWith(it.href) && it.href != target.substringBefore('?') }
        if (module != null) runCatching { navigate(module.href) { launchSingleTop = true } }.onFailure { notices.error(t("shell.notNative")) }
        else notices.error(t("shell.notNative"))
    }
}

private fun Scope.forwardIn(): EnterTransition = slideInHorizontally(tween(280)) { it / 6 } + fadeIn(tween(200))
private fun Scope.forwardOut(): ExitTransition = fadeOut(tween(160)) + scaleOut(tween(280), 0.97f)
private fun Scope.backIn(): EnterTransition = fadeIn(tween(200)) + scaleIn(tween(280), 0.97f)
private fun Scope.backOut(): ExitTransition = slideOutHorizontally(tween(260)) { it / 6 } + fadeOut(tween(160))
