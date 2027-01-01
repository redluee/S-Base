package nl.sbase.workout.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.composables.icons.lucide.*
import kotlinx.coroutines.delay
import nl.sbase.core.ui.MoreIcons
import nl.sbase.core.ui.Sb

/** The colour of the module. */
val WorkoutColor = Color(0xFFFEA06E)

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

@Composable
fun WorkoutBadge(key: String, modifier: Modifier = Modifier, size: Dp = 44.dp, bright: Boolean = false) = IconBadge(workoutIcon(key), modifier, size, bright)

@Composable
fun IconBadge(icon: ImageVector, modifier: Modifier = Modifier, size: Dp = 44.dp, bright: Boolean = false) = Box(
    modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(if (bright) Sb.colors.accent else Sb.colors.raised),
    contentAlignment = Alignment.Center,
) { Icon(icon, null, Modifier.size(size * 0.46f), tint = if (bright) Sb.colors.onAccent else Sb.colors.text) }

/** A figure with its name and unit. */
@Composable
fun Figure(label: String, value: String, modifier: Modifier = Modifier, unit: String? = null, detail: String? = null, color: Color = Sb.colors.text) = Column(modifier) {
    Text(label, style = Sb.type.small, color = Sb.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, Modifier.alignByBaseline(), style = Sb.type.heading.copy(fontFamily = Sb.type.number.fontFamily, fontFeatureSettings = "tnum"), color = color, maxLines = 1)
        if (!unit.isNullOrEmpty()) Text(unit, Modifier.alignByBaseline(), style = Sb.type.small, color = Sb.colors.muted, maxLines = 1)
    }
    if (detail != null) Text(detail, style = Sb.type.tiny, color = Sb.colors.subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Figures next to each other in cards of the same height. */
@Composable
fun Tile(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(
    modifier.clip(RoundedCornerShape(20.dp)).background(Sb.colors.surface).heightIn(min = 84.dp).fillMaxHeight().padding(14.dp),
) { content() }

@Composable
fun Columns(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)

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
