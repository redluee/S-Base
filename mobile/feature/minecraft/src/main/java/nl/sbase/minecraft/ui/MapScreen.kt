package nl.sbase.minecraft.ui

import nl.sbase.core.ui.SystemIcons
import nl.sbase.core.ui.SignalPalette
import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SbTheme
import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.viewinterop.AndroidView
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Map
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Minimize2
import nl.sbase.core.ui.icons.Play
import com.composables.icons.lucide.RotateCw
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOnline
import nl.sbase.minecraft.MapGate
import nl.sbase.minecraft.McServer
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Power
import nl.sbase.minecraft.ServerStatus

@Composable
fun MapScreen(slug: String) {
    val actions = rememberActions()
    val api = rememberApi()
    val online = rememberOnline()
    val full = rememberFullAccess()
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
        SystemIcons(onLight = false)
        SbTheme(SignalDark) { Box(Modifier.fillMaxSize()) {
            key(round) { MapPage(slug) }
            Row(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp).clip(RoundedCornerShape(14.dp)).background(tw.zinc900.copy(alpha = 0.9f))
                    .border(1.dp, Mc.edge, RoundedCornerShape(14.dp)).padding(6.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                SbIconButton(Lucide.RotateCw, t("minecraft.app.reloadMap"), { round++ }, size = 44.dp, iconSize = 16.dp)
                McButton(t("Exit Fullscreen"), { whole = false }, look = Look.Raised, icon = Lucide.Minimize2)
            }
        } }
        return
    }
    SbScreen(t("World Map"), maxWidth = 2000.dp) { room ->
        Loaded(map, { actions.refresh(MinecraftDocs.map(slug)) }) { found ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = room.calculateBottomPadding())) {
                // On its side there is only room for the map itself.
                val tall = maxHeight >= 480.dp
                Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
                    if (tall) Head(server.data, status.data, status, online, found.webExists && online, { round++ }) { whole = true }
                    if (tall) server.data?.let { ServerTabs(it, full, ServerTab.Map) }
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (found.webExists || !Sb.colors.isLight) Mc.screen else tw.zinc900).border(1.dp, Mc.edge, RoundedCornerShape(18.dp)), Alignment.Center) {
                        // A map is dark, and so is what stands where it will be.
                        SbTheme(if (found.webExists) SignalDark else SignalPalette) {
                            when {
                                found.webExists && online -> key(round) { MapPage(slug) }
                                found.webExists -> Placeholder(t("minecraft.app.mapOnline"))
                                running -> Placeholder(t("The Pl3xMap world map is being initialized by the server. It will appear automatically once ready."), busy = true)
                                else -> Placeholder(t("The world map is not generated yet. Start the server with the Pl3xMap mod to generate the map.")) {
                                    McButton("${t("Start")} Server", {
                                        starting = true
                                        actions.live({ starting = false }) { api.power(slug, Power.Start) }
                                    }, icon = Lucide.Play.filled, enabled = online, busy = starting)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Head(server: McServer?, status: ServerStatus?, state: DocState<*>, online: Boolean, hasMap: Boolean, onReload: () -> Unit, onWhole: () -> Unit) = Panel(padding = 20.dp, gap = 16.dp) {
    if (server != null) Facts(
        { Text(server.displayName, style = Sb.type.small, color = tw.zinc300) },
        { Text(server.slug, style = monoText(12), color = tw.zinc400) },
        { Text("V${server.mcVersion}", style = Sb.type.small.copy(fontWeight = FontWeight.Bold), color = Sb.colors.accent) },
    )
    val running = status?.online == true
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (online) StatusBadge(running, if (running) "${status?.playerCount ?: 0} ${t("players online")}" else t("Offline"), small = true) else LastKnown(state)
        if (hasMap) {
            SbIconButton(Lucide.RotateCw, t("minecraft.app.reloadMap"), onReload, Modifier.border(1.dp, Mc.edge, CircleShape), size = 44.dp, iconSize = 16.dp)
            McButton(t("Fullscreen"), onWhole, icon = Lucide.Maximize2)
        }
    }
}

@Composable
private fun Placeholder(text: String, busy: Boolean = false, action: @Composable () -> Unit = {}) =
    Column(Modifier.widthIn(max = 448.dp).verticalScroll(rememberScrollState()).padding(32.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.size(64.dp).clip(shape).background(Sb.colors.accent.copy(alpha = 0.1f)).border(1.dp, Sb.colors.accent.copy(alpha = 0.2f), shape), Alignment.Center) {
            if (busy) Spin(32.dp, Sb.colors.accent) else Icon(Lucide.Map, null, Modifier.size(32.dp), tint = Sb.colors.accent)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(t("World Map"), style = Sb.type.heading.copy(fontFamily = Sb.type.display.fontFamily, fontWeight = FontWeight.Bold), color = tw.zinc100)
            Text(text, style = Sb.type.text.copy(lineHeight = 1.625.em), color = tw.zinc400, textAlign = TextAlign.Center)
        }
        action()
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
                    setBackgroundColor(android.graphics.Color.BLACK)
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
        if (failed) Text(t("minecraft.app.mapFailed"), Modifier.align(Alignment.Center), style = Sb.type.text, color = tw.zinc400)
        else if (busy) Column(Modifier.fillMaxSize().background(Mc.screen), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Spin(32.dp, Sb.colors.accent)
            Text(t("Loading..."), style = Sb.type.text, color = tw.zinc400)
        }
    }
}
