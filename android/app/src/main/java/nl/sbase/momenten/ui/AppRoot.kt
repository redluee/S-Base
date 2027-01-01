package nl.sbase.momenten.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import nl.sbase.momenten.R
import nl.sbase.momenten.data.MediaAccess

private object Route {
    const val HOME = "home"
    const val FOLDERS = "folders"
    const val SETTINGS = "settings"
    const val WELCOME = "welcome"
    const val PAIR = "pair"
    const val CHOOSE = "choose"
    const val PICK = "pick"
}

private fun mediaPermissions(): Array<String> = buildList {
    if (Build.VERSION.SDK_INT >= 33) {
        add(Manifest.permission.READ_MEDIA_IMAGES)
        add(Manifest.permission.READ_MEDIA_VIDEO)
        add(Manifest.permission.POST_NOTIFICATIONS)
    } else {
        add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    if (Build.VERSION.SDK_INT >= 34) add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    add(Manifest.permission.ACCESS_MEDIA_LOCATION)
}.toTypedArray()

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
    }
}

private fun Context.appSettings() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

// Sideloaded and meant to back up reliably, so it may ask to be left alone by battery optimisation.
@SuppressLint("BatteryLife")
private fun Context.batterySettings(exempt: Boolean) = open(
    if (exempt) {
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    } else {
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri())
    },
)

@Composable
fun AppRoot(model: AppViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    if (state.loading) return
    val form by model.form.collectAsStateWithLifecycle()
    val linkArrived by model.linkArrived.collectAsStateWithLifecycle()
    val shareArrived by model.shareArrived.collectAsStateWithLifecycle()
    val askMobile by model.askMobile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val navigation = rememberNavController()
    val entry by navigation.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val start = remember { if (state.settings.onboarded) Route.HOME else Route.WELCOME }

    // Once Android stops showing its dialog, the only way left is the app's own settings screen.
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        model.refresh()
        val blocked = results.filterValues { !it }.keys.any {
            it != Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED &&
                activity?.shouldShowRequestPermissionRationale(it) == false
        }
        if (blocked && state.settings.onboarded) context.appSettings()
    }
    val allow = { permissions.launch(mediaPermissions()) }

    val scan = {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { model.scanned(it.rawValue) }
            .addOnFailureListener { model.scanned(null) }
        Unit
    }

    // Navigating is only possible once the NavHost below has shown its first screen.
    val ready = route != null

    LaunchedEffect(linkArrived, ready) {
        if (linkArrived && ready) {
            navigation.navigate(Route.PAIR) { launchSingleTop = true }
            model.linkArrived.value = false
        }
    }

    fun tab(target: String) = navigation.navigate(target) {
        popUpTo(navigation.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    LaunchedEffect(shareArrived, ready) {
        if (shareArrived && ready) {
            if (state.settings.onboarded) tab(Route.HOME)
            model.shareArrived.value = false
        }
    }

    if (askMobile) {
        AlertDialog(
            onDismissRequest = { model.answerMobile(false) },
            title = { Text(stringResource(R.string.mobile_title)) },
            text = { Text(stringResource(R.string.mobile_text)) },
            confirmButton = { TextButton({ model.answerMobile(true) }) { Text(stringResource(R.string.mobile_now)) } },
            dismissButton = { TextButton({ model.answerMobile(false) }) { Text(stringResource(R.string.mobile_wait)) } },
        )
    }

    fun paired() {
        if (model.state.value.settings.onboarded) {
            if (!navigation.popBackStack()) tab(Route.HOME)
        } else {
            navigation.navigate(Route.CHOOSE)
        }
    }

    Scaffold(
        bottomBar = {
            if (route == Route.HOME || route == Route.FOLDERS || route == Route.SETTINGS) {
                NavigationBar {
                    listOf(
                        Triple(Route.HOME, R.string.tab_backup, Icons.cloudDone),
                        Triple(Route.FOLDERS, R.string.tab_folders, Icons.folder),
                        Triple(Route.SETTINGS, R.string.tab_settings, Icons.tune),
                    ).forEach { (target, label, icon) ->
                        NavigationBarItem(
                            selected = route == target,
                            onClick = { tab(target) },
                            icon = { Icon(icon, null) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navigation, start, Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(Route.WELCOME) {
                PermissionScreen(state.device.access, allow, onNext = {
                    navigation.navigate(if (state.settings.paired) Route.CHOOSE else Route.PAIR)
                })
            }
            composable(Route.PAIR) {
                PairScreen(
                    form,
                    onEdit = model::edit,
                    onScan = scan,
                    onPair = { model.pair(::paired) },
                    onBack = if (navigation.previousBackStackEntry != null) {
                        { navigation.popBackStack() }
                    } else {
                        null
                    },
                )
            }
            composable(Route.CHOOSE) {
                ChooseFoldersScreen(state.folders, model::setFolder, onDone = {
                    model.finishOnboarding()
                    navigation.navigate(Route.HOME) { popUpTo(navigation.graph.id) { inclusive = true } }
                })
            }
            composable(Route.HOME) {
                HomeScreen(
                    state,
                    HomeActions(
                        backupNow = model::backupNow,
                        pick = { navigation.navigate(Route.PICK) },
                        clearUpload = model::clearUpload,
                        retryUpload = model::retryUpload,
                        useMobile = { model.answerMobile(true) },
                        stop = model::stopBackup,
                        folders = { tab(Route.FOLDERS) },
                        pair = { navigation.navigate(Route.PAIR) },
                        permissions = {
                            if (state.device.access == MediaAccess.PARTIAL) context.appSettings() else allow()
                        },
                        retryFailed = model::retryFailed,
                        battery = { context.batterySettings(exempt = false) },
                        openWeb = {
                            state.settings.origin?.let {
                                context.open(Intent(Intent.ACTION_VIEW, "$it/photos".toUri()))
                            }
                        },
                    ),
                )
            }
            composable(Route.PICK) {
                val media by model.media.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { model.refresh() }
                PickerScreen(
                    media,
                    onUpload = {
                        model.upload(it)
                        navigation.popBackStack()
                    },
                    onClose = { navigation.popBackStack() },
                )
            }
            composable(Route.FOLDERS) {
                LaunchedEffect(Unit) { model.refresh() }
                DisposableEffect(Unit) { onDispose { model.foldersSeen() } }
                FoldersScreen(state.folders, model::setFolder)
            }
            composable(Route.SETTINGS) {
                SettingsScreen(
                    state,
                    SettingsActions(
                        wifiOnly = model::setWifiOnly,
                        videosOnMobile = model::setVideosOnMobile,
                        chargingOnly = model::setChargingOnly,
                        pauseOnPowerSave = model::setPauseOnPowerSave,
                        includeVideos = model::setIncludeVideos,
                        location = { if (state.device.location) context.appSettings() else allow() },
                        notifications = { if (state.device.notifications) context.appSettings() else allow() },
                        battery = { context.batterySettings(state.device.batteryExempt) },
                        pair = { navigation.navigate(Route.PAIR) },
                        unpair = model::unpair,
                    ),
                )
            }
        }
    }
}
