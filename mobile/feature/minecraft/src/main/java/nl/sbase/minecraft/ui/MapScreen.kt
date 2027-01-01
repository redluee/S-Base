package nl.sbase.minecraft.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Minimize2
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.RotateCw
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minecraft.MapGate
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Power

@Composable
fun MapScreen(slug: String) {
    val actions = rememberActions()
    val api = rememberApi()
    val online = rememberOnline()
    val server by rememberDoc(MinecraftDocs.server(slug))
    val status by rememberDoc(MinecraftDocs.status(slug))
    val map by rememberDoc(MinecraftDocs.map(slug))
    Poll(5_000, MinecraftDocs.status(slug), MinecraftDocs.map(slug))
    var whole by rememberSaveable { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var starting by remember { mutableStateOf(false) }
    val running = status.data?.online == true
    BackHandler(whole) { whole = false }

    if (whole && map.data?.webExists == true) {
        Box(Modifier.fillMaxSize()) {
            key(round) { MapPage(slug) }
            SbIconButton(
                Lucide.Minimize2, t("Exit Fullscreen"), { whole = false },
                Modifier.align(Alignment.BottomEnd).statusBarsPadding().navigationBarsPadding().padding(16.dp), fill = Sb.colors.raised,
            )
        }
        return
    }
    SbScreen(t("World Map"), maxWidth = 2000.dp, actions = {
        if (map.data?.webExists == true) {
            SbIconButton(Lucide.RotateCw, t("minecraft.app.reloadMap"), { round++ }, enabled = online)
            SbIconButton(Lucide.Maximize2, t("Fullscreen"), { whole = true }, enabled = online)
        }
    }) { room ->
        Loaded(map, { actions.refresh(MinecraftDocs.map(slug)) }) { found ->
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    if (online) StatusPill(running, if (running) "${status.data?.playerCount ?: 0} ${t("players online")}" else t("Offline")) else LastKnown(status)
                }
                when {
                    found.webExists && online -> key(round) { MapPage(slug, Modifier.padding(bottom = room.calculateBottomPadding())) }
                    found.webExists -> EmptyState(t("World Map"), text = t("minecraft.app.mapOnline"), icon = Lucide.Map)
                    running -> EmptyState(
                        t("World Map"), icon = Lucide.Map,
                        text = t("The Pl3xMap world map is being initialized by the server. It will appear automatically once ready."),
                    ) { CircularProgressIndicator(color = Sb.colors.muted) }
                    else -> EmptyState(
                        t("World Map"), icon = Lucide.Map, text = t("The world map is not generated yet. Start the server with the Pl3xMap mod to generate the map."),
                    ) {
                        SbButton("${t("Start")} ${server.data?.displayName.orEmpty()}".trim(), {
                            starting = true
                            actions.live({ starting = false }) { api.power(slug, Power.Start) }
                        }, kind = ButtonKind.Primary, icon = Lucide.Play, enabled = online, busy = starting)
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MapPage(slug: String, modifier: Modifier = Modifier) {
    val core = LocalCore.current
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(Color.BLACK)
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        setGeolocationEnabled(false)
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    }
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                    webViewClient = MapGate(core.api, slug, onReady = { busy = false }, onFailure = { failed = true })
                    loadUrl(MapGate.address(slug))
                }
            },
            modifier = Modifier.fillMaxSize().clipToBounds(),
            onRelease = { view ->
                view.stopLoading()
                view.destroy()
            },
        )
        if (failed) Text(t("minecraft.app.mapFailed"), Modifier.align(Alignment.Center), style = Sb.type.text, color = Sb.colors.muted)
        else if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Sb.colors.muted)
    }
}
