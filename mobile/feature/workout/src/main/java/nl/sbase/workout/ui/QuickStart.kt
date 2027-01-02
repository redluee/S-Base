package nl.sbase.workout.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Zap
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Tw

private val Spark by lazy { Lucide.Zap.drawn(fill = 0.2f) }

/** `quick-start-link.tsx`: begins a workout without a template. */
@Composable
internal fun QuickStart(starter: WorkoutStarter, modifier: Modifier = Modifier, compact: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val size by animateFloatAsState(if (pressed && !Sb.reducedMotion) 0.95f else 1f, tween(200, easing = Motion.Out), label = "press")
    val accent = Sb.colors.accent
    Row(
        modifier.fillMaxWidth().clip(CircleShape).background(Sb.colors.surface).border(1.dp, Soft, CircleShape)
            .clickable(source, null, role = Role.Button) { starter.start(null) }
            .heightIn(min = if (compact) 60.dp else 104.dp)
            .padding(start = if (compact) 20.dp else 28.dp, end = if (compact) 8.dp else 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Spark, null, Modifier.size(if (compact) 20.dp else 24.dp), tint = accent)
            Text(t("Quick start"), style = css(if (compact) 16 else 20, 500))
        }
        Box(
            Modifier.graphicsLayer { scaleX = size; scaleY = size }
                .then(if (compact) Modifier else Modifier.glow(accent.copy(alpha = 0.4f), 40.dp))
                .size(if (compact) 44.dp else 80.dp).background(accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (starter.busy == 0L) CircularProgressIndicator(Modifier.size(20.dp), color = Tw.zinc950, strokeWidth = 2.dp)
            else Icon(PlayFilled, null, Modifier.offset(x = 2.dp).size(if (compact) 16.dp else 28.dp), tint = Tw.zinc950)
        }
    }
}
