package nl.sbase.testkit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.Lang
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.NoticeHost
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.SbTheme

/** Shows a screen the way the app does, with a core from [testCore] or [liveCore]. */
fun ComposeContentTestRule.show(core: Core, navigate: (String) -> Unit = {}, content: @Composable () -> Unit) {
    Lang.load(core.context)
    kotlinx.coroutines.runBlocking { core.store.open(core.session.owner) }
    val notices = Notices()
    // The package of the test is `nl.sbase.<module>`; in the app the route says which module it is.
    val module = core.context.packageName.split('.').firstNotNullOfOrNull(nl.sbase.core.app.Modules::byId)
    setContent {
        CompositionLocalProvider(
            LocalCore provides core, nl.sbase.core.ui.LocalModule provides module, LocalNotices provides notices, LocalNavigate provides navigate, LocalBack provides {},
        ) {
            SbTheme {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    content()
                    NoticeHost(notices)
                }
            }
        }
    }
}

/** Writes `build/screenshots/<name>.png` when Gradle runs with `-Proborazzi.test.record=true`. */
fun ComposeContentTestRule.shot(name: String) {
    waitForIdle()
    onRoot().captureRoboImage("build/screenshots/$name.png")
}
