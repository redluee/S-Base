package nl.sbase.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import nl.sbase.core.app.core
import nl.sbase.core.ui.Look

/** What another app handed over. */
sealed interface Shared {
    data class Text(val text: String) : Shared
    data class Files(val uris: List<Uri>, val mime: String) : Shared
}

class MainActivity : ComponentActivity() {
    private val lock by lazy { AppLock(this) }
    private var ready by mutableStateOf(false)
    private var route by mutableStateOf<String?>(null)
    private var shared by mutableStateOf<Shared?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !ready }
        lifecycleScope.launch { Look.changes.collect { (_, light) -> dress(light) } }
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) take(intent)
        askToNotifyWhenUseful(lock)
        lifecycleScope.launch {
            core.ready()
            ready = true
        }
        setContent {
            if (ready) Root(
                core, lock,
                route = route, onRouteTaken = { route = null },
                shared = shared, onSharedTaken = { shared = null },
            )
        }
    }

    /** The window behind the app, and what Android shows the next time the app starts. */
    private fun dress(light: Boolean) {
        window.setBackgroundDrawableResource(if (light) R.color.page_light else R.color.black)
        splashScreen.setSplashScreenTheme(if (light) R.style.Theme_SBase_Splash_Light else R.style.Theme_SBase_Splash)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    /** Another app may only hand over what it can read itself, never a file of this app. */
    private fun isForeign(uri: Uri): Boolean = uri.scheme == "content" && uri.authority?.startsWith(packageName) != true

    private fun take(intent: Intent) {
        val stream = { IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf(::isForeign) }
        val streams = { IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.filter(::isForeign) }
        val mime = intent.type.orEmpty()
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                if (data.scheme == "sbase") route = data.toString().removePrefix("sbase://open")
                else if (isForeign(data)) shared = Shared.Files(listOf(data), mime.ifEmpty { contentResolver.getType(data).orEmpty() })
            }
            Intent.ACTION_SEND -> {
                val file = stream()
                shared = when {
                    file != null -> Shared.Files(listOf(file), mime)
                    else -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { Shared.Text(it) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> streams()?.takeIf { it.isNotEmpty() }?.let { shared = Shared.Files(it, mime) }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as App).isInFront = true
        lock.onStart()
        core.sync.resumed()
    }

    override fun onStop() {
        super.onStop()
        (application as App).isInFront = false
        lock.onStop()
        core.sync.paused()
    }

    /** Hides the contents in the list of recent apps while the lock is on. */
    fun protect(secure: Boolean) {
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}
