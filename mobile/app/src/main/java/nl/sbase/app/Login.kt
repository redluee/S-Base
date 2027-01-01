package nl.sbase.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.net.ACCESS_COOKIE
import nl.sbase.core.net.AddressRules
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Credentials
import nl.sbase.core.net.Gate
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSwitch

private enum class Step { Address, Access, Password }

/** Address, then Cloudflare when that is in front, then S-Base itself when Cloudflare did not say who it is. */
@Composable
fun LoginFlow(core: Core, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val stored = remember { core.session.current }
    val again = stored.account != null
    var step by rememberSaveable {
        mutableStateOf(
            when {
                !again -> Step.Address
                core.session.gate.value == Gate.Login -> Step.Password
                else -> Step.Access
            },
        )
    }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun attempt(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (failure: ApiException) {
                error = if (failure.isOffline && core.online.isOnline.value) t(ApiException.UNREACHABLE) else failure.userMessage()
                if (failure.key == ApiException.ACCESS) step = Step.Access
            } finally {
                busy = false
            }
        }
    }

    suspend fun afterAccess() {
        val account = try {
            core.api.exchangeAccess()
        } catch (failure: ApiException) {
            if (failure.key != "app.noAccountForLogin") throw failure
            error = failure.message
            null
        }
        if (account != null) onDone() else step = Step.Password
    }

    when (step) {
        Step.Address -> AddressStep(stored, busy, error) { address, id, secret ->
            when (val result = AddressRules.normalize(address)) {
                AddressRules.Result.Invalid -> error = t("shell.addressInvalid")
                AddressRules.Result.Insecure -> error = t("shell.addressInsecure")
                is AddressRules.Result.Ok -> attempt {
                    core.session.update {
                        val kept = if (it.server == result.origin) it else Credentials()
                        kept.copy(server = result.origin, serviceId = id.trim(), serviceSecret = secret.trim())
                    }
                    when (core.api.probe()?.key) {
                        null -> afterAccess()
                        ApiException.ACCESS -> {
                            if (core.session.current.hasServiceToken) error = t("shell.serviceRefused")
                            step = Step.Access
                        }
                        ApiException.OFFLINE -> throw ApiException(ApiException.OFFLINE, 0)
                        ApiException.UNREACHABLE -> throw ApiException(ApiException.UNREACHABLE, 502)
                        else -> error = t("shell.notSBase")
                    }
                }
            }
        }
        Step.Access -> AccessStep(core, error, onBack = { if (again) onDone() else step = Step.Address }) { cookie, extras ->
            attempt {
                core.session.update { it.copy(accessCookie = cookie, accessExtras = extras) }
                core.session.open()
                afterAccess()
            }
        }
        Step.Password -> PasswordStep(stored, busy, error, onBack = { if (again) onDone() else step = Step.Address }) { name, password, remember ->
            attempt {
                core.api.login(name.trim(), password, remember)
                onDone()
            }
        }
    }
}

@Composable
private fun Welcome(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(R.drawable.ic_mark), null, Modifier.size(132.dp), tint = Sb.colors.accent)
            Text("S-Base", style = Sb.type.display)
            Text(t("shell.welcome"), style = Sb.type.text, color = Sb.colors.muted, textAlign = TextAlign.Center)
            content()
        }
    }
}

@Composable
private fun AddressStep(stored: Credentials, busy: Boolean, error: String?, onContinue: (String, String, String) -> Unit) {
    var address by rememberSaveable { mutableStateOf(stored.server.orEmpty()) }
    var id by rememberSaveable { mutableStateOf(stored.serviceId) }
    var secret by remember { mutableStateOf(stored.serviceSecret) }
    var advanced by rememberSaveable { mutableStateOf(stored.hasServiceToken) }
    Welcome {
        SbField(
            address, { address = it }, t("shell.address"), placeholder = "https://", error = error, hint = t("shell.addressHint"),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            actions = KeyboardActions(onGo = { onContinue(address, id, secret) }),
        )
        AnimatedVisibility(advanced) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ServiceTokenFields(id, { id = it }, secret, { secret = it }) }
        }
        SbButton(
            t("shell.continue"), { onContinue(address, id, secret) }, Modifier.fillMaxWidth(), ButtonKind.Primary,
            enabled = address.isNotBlank(), busy = busy,
        )
        if (!advanced) SbButton(t("shell.advanced"), { advanced = true }, kind = ButtonKind.Ghost)
    }
}

@Composable
fun ServiceTokenFields(id: String, onId: (String) -> Unit, secret: String, onSecret: (String) -> Unit) {
    Text(t("shell.advancedText"), style = Sb.type.small, color = Sb.colors.muted)
    SbField(id, onId, t("shell.serviceId"), keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next))
    SbField(
        secret, onSecret, t("shell.serviceSecret"), visual = PasswordVisualTransformation(),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
    )
}

@Composable
private fun PasswordStep(stored: Credentials, busy: Boolean, error: String?, onBack: () -> Unit, onLogin: (String, String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf(stored.username ?: stored.account?.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var keep by rememberSaveable { mutableStateOf(stored.password != null || stored.account == null) }
    BackHandler(onBack = onBack)
    Welcome {
        SbField(
            name, { name = it }, t("shell.username"), Modifier.semantics { contentType = ContentType.Username },
            keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
        )
        SbField(
            password, { password = it }, t("shell.password"), Modifier.semantics { contentType = ContentType.Password },
            error = error, visual = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            actions = KeyboardActions(onGo = { onLogin(name, password, keep) }),
        )
        SbSwitch(t("shell.remember"), keep, { keep = it }, detail = t("shell.rememberText"))
        val former = stored.account
        if (former != null && name.isNotBlank() && !name.trim().equals(former.username, ignoreCase = true)) {
            Text(t("shell.otherUser", "name" to former.username), style = Sb.type.small, color = Sb.colors.warning)
        }
        SbButton(
            t("shell.login"), { onLogin(name, password, keep) }, Modifier.fillMaxWidth(), ButtonKind.Primary,
            enabled = name.isNotBlank() && password.isNotEmpty(), busy = busy,
        )
        SbButton(if (former == null) t("shell.otherServer") else t("app.cancel"), onBack, kind = ButtonKind.Ghost)
    }
}

/** The login page of Cloudflare, until it leaves a cookie for the server. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AccessStep(core: Core, error: String?, onBack: () -> Unit, onCookie: (String, String) -> Unit) {
    val server = core.session.current.server ?: return onBack()
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    // The browser runs in a process of its own, which Android may end. Each attempt is a new one.
    var attempt by remember { mutableIntStateOf(0) }
    var gone by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    BackHandler { view?.takeIf { it.canGoBack() }?.goBack() ?: onBack() }
    SbScreen(t("shell.accessTitle"), onBack = onBack) {
        Column(Modifier.fillMaxSize().imePadding()) {
            val message = error ?: if (failed) t("shell.accessFailed") else null
            if (message != null) Text(message, Modifier.padding(16.dp), color = Sb.colors.danger, style = Sb.type.text)
            if (failed) SbButton(t("app.retry"), {
                failed = false
                gone = false
                loading = true
                attempt++
            }, Modifier.padding(horizontal = 16.dp))
            if (loading && !failed) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Sb.colors.accent, trackColor = Sb.colors.line)
            if (!gone) key(attempt) { AndroidView(
                // Without the clip a web view paints its background over the whole window until its first frame.
                modifier = Modifier.fillMaxSize().clipToBounds(),
                onRelease = {
                    view = null
                    it.destroy()
                },
                factory = { context ->
                    val cookies = CookieManager.getInstance()
                    // A cookie that the server refused would end this step at once.
                    val old = core.session.current.accessCookie
                    var given = false
                    WebView(context).apply {
                        view = this
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        // Some identity providers refuse a browser that calls itself a web view.
                        settings.userAgentString = settings.userAgentString.replace("; wv", "").replace(Regex("Version/\\S+ "), "")
                        cookies.setAcceptThirdPartyCookies(this, true)
                        fun look(): Boolean {
                            val all = cookies.getCookie(server).orEmpty().split("; ").filter { '=' in it }
                                .associate { it.substringBefore('=') to it.substringAfter('=') }
                            val cookie = all[ACCESS_COOKIE]?.takeIf { it.isNotEmpty() && it != old } ?: return false
                            if (!given) {
                                given = true
                                cookies.flush()
                                onCookie(cookie, all.filterKeys { it.startsWith("CF_") && it != ACCESS_COOKIE }.map { "${it.key}=${it.value}" }.joinToString("; "))
                            }
                            return true
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                if (request.url.scheme != "https" && request.url.scheme != "http") return true
                                return request.isForMainFrame && request.url.toString().startsWith("$server/") && look()
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                failed = false
                                if (url.startsWith("$server/") && look()) view.stopLoading()
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                loading = false
                                if (url.startsWith("$server/")) look()
                            }

                            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame && !given) failed = true
                            }

                            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                if (attempt == 0) {
                                    loading = true
                                    attempt++
                                } else {
                                    gone = true
                                    failed = true
                                }
                                return true
                            }
                        }
                        loadUrl("$server/api/auth/me")
                    }
                },
            ) }
        }
    }
}
