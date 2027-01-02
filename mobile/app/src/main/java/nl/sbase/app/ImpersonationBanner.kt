package nl.sbase.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowRightLeft
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserCheck
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.Account
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.TwDark
import nl.sbase.core.ui.enter
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.tap

/** `components/impersonation-banner.tsx`: above every page while an administrator looks as someone else. */
@Composable
internal fun ImpersonationBanner(account: Account) {
    val api = LocalCore.current.api
    val actions = rememberActions()
    val navigate = LocalNavigate.current
    val online = rememberOnline()
    var busy by remember { mutableStateOf(false) }
    val letters = Sb.type.small.copy(lineHeight = Sb.type.small.fontSize * 1.34f)
    Column(Modifier.fillMaxWidth().enter(Entrance(150, Motion.Ease, y = (-4).dp)).background(Tw.amber500.copy(alpha = 0.15f)).statusBarsPadding()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val shape = RoundedCornerShape(8.dp)
                Box(Modifier.size(20.dp).background(Tw.amber500.copy(alpha = 0.2f), shape).border(1.dp, Tw.amber500.copy(alpha = 0.4f), shape), Alignment.Center) {
                    Icon(Lucide.UserCheck, null, Modifier.size(14.dp), tint = Tw.amber400)
                }
                Text(
                    buildAnnotatedString {
                        append(t("Test mode active") + ": ")
                        withStyle(SpanStyle(Tw.zinc300)) {
                            append(
                                t(
                                    "You are currently logged in as {username} (impersonated by {admin})", "username" to account.username,
                                    "admin" to account.impersonatedBy.orEmpty(),
                                ),
                            )
                        }
                    },
                    Modifier.weight(1f, fill = false), style = letters.copy(fontWeight = FontWeight.Medium), color = if (Sb.colors.isLight) Tw.amber200 else Color(0xFFFEF3C6),
                )
            }
            Row(
                Modifier.alpha(if (busy || !online) 0.5f else 1f).tap(!busy && online, shape = RoundedCornerShape(10.dp), scale = 1f) {
                    busy = true
                    actions.live({ busy = false }) {
                        api.request("POST", "/auth/stop-impersonate")
                        api.me()
                        navigate("/pulse")
                    }
                }.background(TwDark.amber500).heightIn(min = 44.dp).padding(horizontal = 12.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                if (busy) Turning() else Icon(Lucide.ArrowRightLeft, null, Modifier.size(12.dp), tint = TwDark.zinc950)
                Text(t(if (busy) "Returning to admin..." else "Stop impersonation"), style = letters.copy(fontWeight = FontWeight.Bold), color = TwDark.zinc950)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Tw.amber500.copy(alpha = 0.3f)))
    }
}

@Composable
private fun Turning() {
    val turn = rememberInfiniteTransition(label = "busy").animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "turn")
    Icon(Lucide.LoaderCircle, null, Modifier.size(12.dp).graphicsLayer { rotationZ = turn.value }, tint = TwDark.zinc950)
}
