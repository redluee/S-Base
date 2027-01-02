package nl.sbase.dashboard.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import nl.sbase.core.text.t
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.enter

/** In reach at the bottom of the screen while the tiles are being arranged. [moved] is only read aloud. */
@Composable
internal fun BoxScope.EditBar(wide: Boolean, moved: String?, onReset: () -> Unit, onDone: () -> Unit) {
    val name = t("dashboard.layout.edit")
    val label = Sb.type.label.copy(letterSpacing = 0.em)
    Box(
        Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
            .enter(Entrance(300, Motion.Ease, y = 16.dp)),
    ) {
        Box(Modifier.size(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = moved.orEmpty()
        })
        Row(
            Modifier.semantics { paneTitle = name }.clip(CircleShape).background(Tw.zinc900).border(1.dp, Tw.white.copy(alpha = 0.15f), CircleShape).padding(6.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            if (wide) Text(t("dashboard.layout.hint"), Modifier.padding(start = 14.dp, end = 16.dp), style = label.copy(fontWeight = FontWeight.Normal), color = Sb.colors.muted)
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val fill by animateColorAsState(Tw.white.copy(alpha = if (pressed) 0.1f else 0f), tween(150, easing = Motion.InOut), label = "reset")
            Row(
                Modifier.clip(CircleShape).background(fill).clickable(source, null, role = Role.Button, onClick = onReset).heightIn(min = 44.dp).padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(Lucide.RotateCcw, null, Modifier.size(16.dp), tint = Tw.zinc300)
                Text(t("dashboard.layout.reset"), style = label, color = Tw.zinc300, maxLines = 1)
            }
            val doneSource = remember { MutableInteractionSource() }
            val donePressed by doneSource.collectIsPressedAsState()
            Box(
                Modifier.alpha(if (donePressed) 0.9f else 1f).clip(CircleShape).background(Sb.colors.accent)
                    .clickable(doneSource, null, role = Role.Button, onClick = onDone).heightIn(min = 44.dp).padding(horizontal = 24.dp),
                Alignment.Center,
            ) { Text(t("dashboard.layout.done"), style = label.copy(fontWeight = FontWeight.SemiBold), color = Sb.colors.onAccent, maxLines = 1) }
        }
    }
}
