package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Activity
import nl.sbase.core.ui.icons.BatteryCharging
import com.composables.icons.lucide.BicepsFlexed
import com.composables.icons.lucide.Bike
import com.composables.icons.lucide.Crown
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.Flame
import com.composables.icons.lucide.Flower2
import com.composables.icons.lucide.Footprints
import com.composables.icons.lucide.Gauge
import nl.sbase.core.ui.icons.HeartPulse
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Medal
import nl.sbase.core.ui.icons.Moon
import com.composables.icons.lucide.Mountain
import com.composables.icons.lucide.PersonStanding
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.Rocket
import com.composables.icons.lucide.Shield
import nl.sbase.core.ui.icons.Snowflake
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Swords
import com.composables.icons.lucide.Target
import com.composables.icons.lucide.Timer
import nl.sbase.core.ui.icons.Trophy
import nl.sbase.core.ui.icons.Waves
import com.composables.icons.lucide.Weight
import com.composables.icons.lucide.Wind
import com.composables.icons.lucide.Zap
import kotlinx.coroutines.delay
import nl.sbase.core.ui.MoreIcons
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.Look

/** The colour of the module. */
val WorkoutColor: Color get() = Look.identity("workout")

fun workoutIcon(key: String): ImageVector = when (key) {
    "biceps" -> Lucide.BicepsFlexed
    "weight" -> Lucide.Weight
    "person" -> Lucide.PersonStanding
    "footprints" -> Lucide.Footprints
    "snowflake" -> Lucide.Snowflake
    "flower" -> Lucide.Flower2
    "activity" -> Lucide.Activity
    "heart-pulse" -> Lucide.HeartPulse
    "zap" -> Lucide.Zap
    "flame" -> Lucide.Flame
    "bike" -> Lucide.Bike
    "waves" -> Lucide.Waves
    "mountain" -> Lucide.Mountain
    "timer" -> Lucide.Timer
    "hourglass" -> Lucide.Hourglass
    "gauge" -> Lucide.Gauge
    "repeat" -> Lucide.Repeat
    "target" -> Lucide.Target
    "trophy" -> Lucide.Trophy
    "medal" -> Lucide.Medal
    "crown" -> Lucide.Crown
    "rocket" -> Lucide.Rocket
    "shield" -> Lucide.Shield
    "swords" -> Lucide.Swords
    "volleyball" -> MoreIcons.Volleyball
    "sun" -> Lucide.Sun
    "moon" -> Lucide.Moon
    "wind" -> Lucide.Wind
    "battery-charging" -> Lucide.BatteryCharging
    else -> Lucide.Dumbbell
}

/** `workout-icon.tsx`: a green icon in a soft circle. */
@Composable
fun WorkoutBadge(key: String, modifier: Modifier = Modifier, size: Dp = 44.dp, fill: Color = Soft) = IconBadge(workoutIcon(key), modifier, size, fill)

@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 44.dp, fill: Color = Soft, tint: Color = Sb.colors.accent) = Box(
    modifier.size(size).clip(CircleShape).background(fill), contentAlignment = Alignment.Center,
) { Icon(remember(icon) { icon.drawn(line = 1.75f) }, null, Modifier.size(size * 0.45f), tint = tint) }

/** A figure with its unit above its name. */
@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null, detail: String? = null, color: Color = Sb.colors.text, size: Int = 24) = Column(modifier) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, Modifier.alignByBaseline(), style = css(size, 500, tabular = true), color = color, maxLines = 1)
            if (!unit.isNullOrEmpty()) Text(unit, Modifier.alignByBaseline(), style = css(12), color = Sb.colors.muted, maxLines = 1)
            if (detail != null) Text(detail, Modifier.alignByBaseline().padding(start = 4.dp), style = css(12), color = Sb.colors.muted, maxLines = 1)
        }
    }
    Text(label, style = css(12), color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Cards next to each other with the same height. */
@Composable
fun Columns(modifier: Modifier = Modifier, gap: Dp = 12.dp, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap), content = content)

/** The clock, a tick on every whole second counted from [anchor]. Stands still when not [running]. */
@Composable
fun rememberNow(running: Boolean = true, anchor: Long = 0): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running, anchor) {
        now = System.currentTimeMillis()
        while (running) {
            delay(1000 - Math.floorMod(System.currentTimeMillis() - anchor, 1000L) + 5)
            now = System.currentTimeMillis()
        }
    }
    return now
}
