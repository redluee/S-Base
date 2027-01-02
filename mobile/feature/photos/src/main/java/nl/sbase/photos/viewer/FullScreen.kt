package nl.sbase.photos.viewer

import android.view.WindowManager
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.NoticeHost
import nl.sbase.core.ui.Sb

/** Covers the whole app, bars included. It is there at once, as on the web, and follows the back gesture. */
@Composable
fun FullScreen(onClose: () -> Unit, immersive: Boolean, content: @Composable (close: () -> Unit) -> Unit) {
    Dialog(onClose, DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.apply {
                setWindowAnimations(0)
                setDimAmount(0f)
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                attributes = attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
                WindowCompat.getInsetsController(this, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (immersive) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
        val calm = Sb.reducedMotion
        val leaving = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        PredictiveBackHandler { progress ->
            try {
                progress.collect { leaving.snapTo(it.progress * 0.35f) }
                onClose()
            } catch (_: CancellationException) {
                scope.launch { leaving.animateTo(0f, tween(150, easing = Motion.InOut)) }
            }
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                alpha = 1f - leaving.value
                val scale = if (calm) 1f else 1f - 0.08f * leaving.value
                scaleX = scale
                scaleY = scale
            },
        ) {
            content(onClose)
            NoticeHost(LocalNotices.current)
        }
    }
}
