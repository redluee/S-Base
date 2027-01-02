package nl.sbase.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.Easing
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Undo2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.Gate
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t

/** Short messages and undo, at the bottom of the app. */
class Notices {
    data class Notice(val text: String, val isError: Boolean)
    data class Undo(val text: String, val action: suspend () -> Unit)

    internal var notice by mutableStateOf<Notice?>(null)
    internal val undos = mutableStateListOf<Undo>()
    internal var stamp by mutableLongStateOf(0)

    /** Whether the page in front has the looks of Finance, and so its own kind of message. */
    internal var isFin by mutableStateOf(false)

    /** Space that the current page needs at the bottom, for a navigation bar of its own. Set it back to 0 on leaving. */
    var room by mutableStateOf(0.dp)

    fun say(text: String) {
        notice = Notice(text, false)
        stamp++
    }

    fun error(text: String) {
        notice = Notice(text, true)
        stamp++
    }

    /** Offers to take back what was just done, for five seconds. Several undos stack, newest first. */
    fun undo(text: String, action: suspend () -> Unit) {
        undos += Undo(text, action)
        stamp++
    }
}

/** Undo of Todo and Lijstjes (`components/motion/undo-button.tsx`), the toast of Finance (`finance/toast.tsx`), and the message of a failed action. */
@Composable
fun BoxScope.NoticeHost(notices: Notices) {
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    var seconds by remember { mutableStateOf(UNDO_SECONDS) }
    LaunchedEffect(notices.stamp) {
        if (notices.undos.isNotEmpty()) {
            for (left in UNDO_SECONDS downTo 1) {
                seconds = left
                delay(1_000)
            }
        } else if (notices.notice != null) delay(if (notices.notice?.isError == true) 5_000 else 2_400)
        notices.notice = null
        notices.undos.clear()
    }
    val undo = notices.undos.lastOrNull()
    Column(
        Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(bottom = notices.room).padding(start = 16.dp, end = 16.dp, bottom = 20.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Arriving(undo != null, 300, Motion.Back, (-24).dp, 8.dp) {
            var text by remember { mutableStateOf("") }
            undo?.let { text = it.text }
            Row(
                Modifier.tap(shape = CircleShape, scale = 0.95f) {
                    val last = notices.undos.removeLastOrNull() ?: return@tap
                    haptics.tick()
                    notices.stamp++
                    scope.launch { last.action() }
                }.background(if (notices.isFin) FinPalette.raised else SignalPalette.surface, CircleShape).heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp).semantics { contentDescription = t("app.undo") + ": " + text },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Lucide.Undo2, null, Modifier.size(20.dp))
                Text(t("todo.undo.countdown", "seconds" to seconds), style = Sb.type.text.copy(fontFeatureSettings = "tnum"), color = Sb.colors.muted)
            }
        }
        val notice = notices.notice
        Arriving(notice != null, 520, Motion.Pop, 0.dp, 16.dp, Modifier.align(Alignment.CenterHorizontally)) {
            var last by remember { mutableStateOf<Notices.Notice?>(null) }
            if (notice != null) last = notice
            last?.let { Message(it, notices.isFin) }
        }
    }
}

private const val UNDO_SECONDS = 5

@Composable
private fun Arriving(visible: Boolean, millis: Int, easing: Easing, x: Dp, y: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val calm = Sb.reducedMotion
    val offset = with(LocalDensity.current) { IntOffset(x.roundToPx(), y.roundToPx()) }
    AnimatedVisibility(
        visible, modifier,
        enter = if (calm) fadeIn() else slideIn(tween(millis, easing = easing)) { offset } + scaleIn(tween(millis, easing = easing), 0.9f) + fadeIn(tween(260, easing = Motion.Ease)),
        exit = if (calm) fadeOut() else slideOut(tween(200, easing = Motion.In)) { offset } + scaleOut(tween(200, easing = Motion.In), 0.9f) + fadeOut(tween(200, easing = Motion.In)),
    ) { content() }
}

@Composable
private fun Message(notice: Notices.Notice, isFin: Boolean) {
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    val style = Sb.type.text.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    if (notice.isError) {
        val color = if (isFin) FinPalette.danger else SignalPalette.danger
        val shape = RoundedCornerShape(if (isFin) 16.dp else 10.dp)
        Text(
            notice.text,
            live.clip(shape).background(if (isFin) FinPalette.background else SignalPalette.background).background(color.copy(alpha = 0.1f))
                .border(1.dp, color.copy(alpha = 0.2f), shape).padding(horizontal = 12.dp, vertical = 10.dp),
            style = style.copy(fontWeight = FontWeight.Normal), color = color,
        )
    } else Row(
        live.clip(CircleShape).background(if (isFin) FinPalette.text else Color(0xFFFAFAFA)).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).background(FinColors.accentDeep, CircleShape))
        Text(notice.text, style = style, color = FinPalette.background)
    }
}
