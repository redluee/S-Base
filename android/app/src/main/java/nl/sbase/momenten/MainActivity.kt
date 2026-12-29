package nl.sbase.momenten

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import nl.sbase.momenten.core.PairingLink
import nl.sbase.momenten.ui.AppRoot
import nl.sbase.momenten.ui.AppViewModel
import nl.sbase.momenten.ui.MomentenTheme

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent { MomentenTheme { AppRoot(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        model.refresh()
    }

    /** A pairing link only fills in the form: the owner still has to confirm the server. */
    private fun handle(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SEND -> model.share(
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)),
            )
            Intent.ACTION_SEND_MULTIPLE -> model.share(
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty(),
            )
            else -> intent.data?.toString()?.let(PairingLink::parse)?.let(model::offer)
        }
    }
}
