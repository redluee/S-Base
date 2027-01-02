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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.enter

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

/** A field without a name above it: the name stands in it until something is typed. */
@Composable
private fun LoginField(
    value: String, onChange: (String) -> Unit, name: String, keyboard: KeyboardOptions, modifier: Modifier = Modifier, hint: String? = null, secret: Boolean = false,
    onGo: (() -> Unit)? = null,
) = SbField(
    value, onChange, name, modifier, placeholder = name, hint = hint, keyboard = keyboard, actions = KeyboardActions(onGo = { onGo?.invoke() }),
    visual = if (secret) PasswordVisualTransformation() else VisualTransformation.None, showLabel = false,
)

@Composable
private fun AddressStep(stored: Credentials, busy: Boolean, error: String?, onContinue: (String, String, String) -> Unit) {
    var address by rememberSaveable { mutableStateOf(stored.server.orEmpty()) }
    var id by rememberSaveable { mutableStateOf(stored.serviceId) }
    var secret by remember { mutableStateOf(stored.serviceSecret) }
    var advanced by rememberSaveable { mutableStateOf(stored.hasServiceToken) }
    val go = { onContinue(address, id, secret) }
    Welcome({ if (!advanced) SbButton(t("shell.advanced"), { advanced = true }, kind = ButtonKind.Ghost) }) {
        LoginField(
            address, { address = it }, t("shell.address"), KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            hint = t("shell.addressHint"), onGo = go,
        )
        if (advanced) Column(Modifier.enter(Entrance.Fade), Arrangement.spacedBy(16.dp)) { ServiceTokenFields(id, { id = it }, secret, { secret = it }) }
        Problem(error)
        SbButton(t("shell.continue"), go, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = address.isNotBlank(), busy = busy)
    }
}

@Composable
private fun ServiceTokenFields(id: String, onId: (String) -> Unit, secret: String, onSecret: (String) -> Unit) {
    Text(t("shell.advancedText"), style = Sb.type.small, color = Sb.colors.muted)
    LoginField(id, onId, t("shell.serviceId"), KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next))
    LoginField(secret, onSecret, t("shell.serviceSecret"), KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), secret = true)
}

@Composable
private fun PasswordStep(stored: Credentials, busy: Boolean, error: String?, onBack: () -> Unit, onLogin: (String, String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf(stored.username ?: stored.account?.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var keep by rememberSaveable { mutableStateOf(stored.password != null || stored.account == null) }
    val former = stored.account
    val ready = name.isNotBlank() && password.isNotEmpty()
    BackHandler(onBack = onBack)
    Welcome({ SbButton(if (former == null) t("shell.otherServer") else t("app.cancel"), onBack, kind = ButtonKind.Ghost) }) {
        LoginField(
            name, { name = it }, t("shell.username"), KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            Modifier.semantics { contentType = ContentType.Username },
        )
        LoginField(
            password, { password = it }, t("shell.password"), KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            Modifier.semantics { contentType = ContentType.Password }, secret = true, onGo = { if (ready) onLogin(name, password, keep) },
        )
        SbSwitch(t("shell.remember"), keep, { keep = it }, detail = t("shell.rememberText"))
        if (former != null && name.isNotBlank() && !name.trim().equals(former.username, ignoreCase = true)) {
            Text(t("shell.otherUser", "name" to former.username), style = Sb.type.small, color = Sb.colors.warning)
        }
        Problem(error)
        SbButton(t(if (busy) "Logging in..." else "shell.login"), { onLogin(name, password, keep) }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = ready && !busy)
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
