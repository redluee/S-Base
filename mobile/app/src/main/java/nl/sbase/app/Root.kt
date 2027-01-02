package nl.sbase.app

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalAccentModule
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.NoticeHost
import nl.sbase.core.ui.LocalModuleOpening
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.ModuleOpening
import nl.sbase.core.ui.ModuleOpeningHost
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.SystemIcons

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
    val opening = remember { ModuleOpening() }
    val credentials by core.session.credentials.collectAsStateWithLifecycle()
    SystemIcons(Look.isLight)
    SbTheme {
        CompositionLocalProvider(LocalCore provides core, LocalNotices provides notices, LocalModuleOpening provides opening) {
            Box(Modifier.fillMaxSize().background(Sb.colors.background)) {
                when {
                    lock.isLocked -> Locked(lock)
                    credentials.account == null -> LoginFlow(core) {}
                    else -> Pages(core, lock, notices, route, onRouteTaken, shared, onSharedTaken)
                }
                ModuleOpeningHost(opening)
                NoticeHost(notices)
            }
        }
    }
}

@Composable
private fun Locked(lock: AppLock) {
    LaunchedEffect(Unit) { lock.unlock() }
    LockFace(lock::unlock)
}

@Composable
internal fun LockFace(onUnlock: () -> Unit) = Front {
    Column(verticalArrangement = Arrangement.spacedBy(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mark()
        SbButton(t("shell.unlock"), onUnlock, kind = ButtonKind.Outline)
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
    val entry by controller.currentBackStackEntryAsState()
    val module = entry?.destination?.route?.let(Modules::forPath)?.id
    CompositionLocalProvider(LocalNavigate provides navigate, LocalBack provides back, LocalAccentModule provides module) {
        SbTheme { Pages(core, lock, controller, route, navigate, back, onRouteTaken, shared, onSharedTaken) }
    }
}

@Composable
private fun Pages(
    core: Core,
    lock: AppLock,
    controller: NavHostController,
    route: String?,
    navigate: (String) -> Unit,
    back: () -> Unit,
    onRouteTaken: () -> Unit,
    shared: Shared?,
    onSharedTaken: () -> Unit,
) {
    val calm = Sb.reducedMotion
    Box {
        val imitated = core.session.credentials.collectAsStateWithLifecycle().value.account?.takeIf { it.isImpersonated }
        Column(Modifier.fillMaxSize()) {
            if (imitated != null) ImpersonationBanner(imitated)
            NavHost(
                controller, HOME, Modifier.weight(1f).then(if (imitated != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier),
                // The web app swaps pages at once; what moves is inside the page. A short fade keeps that calm on a phone.
                enterTransition = { fadeIn(tween(if (calm) 0 else 150, easing = Motion.Out)) },
                exitTransition = { fadeOut(tween(if (calm) 0 else 100, easing = Motion.Out)) },
                popEnterTransition = { fadeIn(tween(if (calm) 0 else 150, easing = Motion.Out)) },
                popExitTransition = { fadeOut(tween(if (calm) 0 else 150, easing = Motion.Out)) + if (calm) ExitTransition.None else scaleOut(tween(200, easing = Motion.Out), 0.96f) },
            ) {
                composable("/settings") { SettingsScreen(lock) }
                composable("/settings/colors") { ColorsScreen() }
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
