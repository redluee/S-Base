package nl.sbase.momenten

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import nl.sbase.momenten.core.ManualSummary
import nl.sbase.momenten.data.Counts
import nl.sbase.momenten.data.MediaAccess
import nl.sbase.momenten.data.Settings
import nl.sbase.momenten.ui.Device
import nl.sbase.momenten.ui.FallbackDark
import nl.sbase.momenten.ui.FallbackLight
import nl.sbase.momenten.ui.FolderUi
import nl.sbase.momenten.ui.FoldersScreen
import nl.sbase.momenten.ui.HomeActions
import nl.sbase.momenten.ui.HomeScreen
import nl.sbase.momenten.ui.LocalThumbnails
import nl.sbase.momenten.ui.MomentenTheme
import nl.sbase.momenten.ui.PairForm
import nl.sbase.momenten.ui.PairScreen
import nl.sbase.momenten.ui.PickerItem
import nl.sbase.momenten.ui.PickerScreen
import nl.sbase.momenten.ui.SettingsActions
import nl.sbase.momenten.ui.SettingsScreen
import nl.sbase.momenten.ui.Thumb
import nl.sbase.momenten.ui.Thumbnails
import nl.sbase.momenten.ui.UiState
import nl.sbase.momenten.upload.Progress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the screens to build/screenshots when run with -Proborazzi.test.record=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "nl-rNL-w412dp-h892dp-420dpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val pictures = Thumbnails { _, uri ->
        val seed = uri.hashCode()
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val paint = Paint()
        paint.shader = LinearGradient(
            0f, 0f, 96f, 96f,
            android.graphics.Color.HSVToColor(floatArrayOf((seed.mod(360)).toFloat(), 0.5f, 0.8f)),
            android.graphics.Color.HSVToColor(floatArrayOf((seed.mod(360) + 60f) % 360f, 0.7f, 0.4f)),
            Shader.TileMode.CLAMP,
        )
        Canvas(bitmap).drawPaint(paint)
        bitmap.asImageBitmap()
    }

    private fun shot(name: String, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalThumbnails provides pictures) {
                MomentenTheme(dark, if (dark) FallbackDark else FallbackLight) {
                    Surface(color = MaterialTheme.colorScheme.background) { content() }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private val folders = listOf(
        FolderUi(1, "Camera", 1284, 6_400_000_000, "c", true, true, 0, false),
        FolderUi(2, "WhatsApp Images", 3172, 900_000_000, "w", false, true, 1_780_000_000, false),
        FolderUi(3, "Download", 96, 310_000_000, "d", false, false, 0, false),
        FolderUi(4, "Signal", 27, 40_000_000, "s", false, false, 0, true),
    )

    private val safe = UiState(
        settings = Settings(origin = "https://sbase.example.com", username = "tester", lastBackupAt = System.currentTimeMillis()),
        counts = Counts(1284, 0, 0, 0),
        folders = folders.take(3),
        latest = listOf("k", "l", "m", "n").map { Thumb(it, it) },
        device = Device(access = MediaAccess.FULL, location = true, notifications = true, batteryExempt = true),
    )

    @Test
    fun homeSafe() = shot("home-safe") { HomeScreen(safe, HomeActions()) }

    @Test
    fun homeRunningLight() = shot("home-running-light", dark = false) {
        HomeScreen(
            safe.copy(
                counts = Counts(359, 4124, 0, 0),
                progress = Progress(359, 4483, "PXL_20260101_120000.MP.jpg", "p", 5, 10),
                manual = ManualSummary(total = 15, sent = 12, existed = 3),
            ),
            HomeActions(),
        )
    }

    @Test
    fun foldersDark() = shot("folders") { FoldersScreen(folders, { _, _, _ -> }) }

    @Test
    fun settings() = shot("settings") { SettingsScreen(safe, SettingsActions()) }

    @Test
    fun settingsLight() = shot("settings-light", dark = false) { SettingsScreen(safe, SettingsActions()) }

    @Test
    fun pairing() = shot("pair") {
        PairScreen(PairForm("https://sbase.example.com", "ABCD1234", fromLink = true), {}, {}, {})
    }

    @Test
    fun picker() = shot("picker") {
        val day = 1_780_000_000_000
        val items = (1L..14L).map {
            PickerItem(it, "i$it", it == 4L, if (it % 5 == 0L) 2 else 1, if (it % 5 == 0L) "Download" else "Camera",
                day - (it / 8) * 86_400_000, it == 2L || it == 9L)
        }
        PickerScreen(items, {}, {}, initial = setOf(1L, 3L, 5L))
    }

    @Test
    fun launcherIcon() = shot("launcher-icon") {
        Row(Modifier.background(Color(0xFF888888)).padding(20.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            // A launcher shows the middle 72dp of the 108dp layers, cut to its own shape.
            listOf(CircleShape, RoundedCornerShape(24.dp)).forEach { mask ->
                Box(Modifier.size(72.dp).clip(mask).background(Color.Black), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(108.dp))
                }
            }
        }
    }
}
