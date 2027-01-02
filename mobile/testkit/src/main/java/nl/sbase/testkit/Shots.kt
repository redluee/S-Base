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
import nl.sbase.core.ui.Appearance
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.NoticeHost
import nl.sbase.core.ui.Notices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.ThemeChoice

private val theme = if (System.getProperty("sbase.look") == "light") ThemeChoice.Light else ThemeChoice.Dark
private val accent: String? = System.getProperty("sbase.accent")
private val folder = "build/screenshots" + (if (theme == ThemeChoice.Light) "-light" else "") + (if (accent != null) "-" + accent.removePrefix("#") else "")

/** Where a picture goes: a folder of its own for every look. */
fun shotPath(name: String) = "$folder/$name.png"

/** The look that Gradle asked for with `-Plook=light` and `-Paccent=#ff6b5e`. */
fun wearLook() = Look.show(Appearance(theme, accent?.let { mapOf(Look.APP to it) }.orEmpty()))

/** Shows a screen the way the app does, with a core from [testCore] or [liveCore]. */
fun ComposeContentTestRule.show(core: Core, navigate: (String) -> Unit = {}, content: @Composable () -> Unit) {
    Lang.load(core.context)
    wearLook()
    kotlinx.coroutines.runBlocking { core.store.open(core.session.owner) }
    val notices = Notices()
    // The package of the test is `nl.sbase.<module>`; in the app the route says which module it is.
    val module = core.context.packageName.split('.').firstNotNullOfOrNull(nl.sbase.core.app.Modules::byId)
    setContent {
        CompositionLocalProvider(
            LocalCore provides core, nl.sbase.core.ui.LocalModule provides module, LocalNotices provides notices, LocalNavigate provides navigate, LocalBack provides {},
        ) {
            SbTheme {
                Box(Modifier.fillMaxSize().background(Sb.colors.background)) {
                    content()
                    NoticeHost(notices)
                }
            }
        }
    }
}

/** Writes `build/screenshots/<name>.png` (or `screenshots-light`) when Gradle runs with `-Proborazzi.test.record=true`. */
fun ComposeContentTestRule.shot(name: String) {
    waitForIdle()
    onRoot().captureRoboImage(shotPath(name))
}
