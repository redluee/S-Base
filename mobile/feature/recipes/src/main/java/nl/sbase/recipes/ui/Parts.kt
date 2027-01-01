package nl.sbase.recipes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.UtensilsCrossed
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbChip
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.recipes.RECIPE_STATUSES
import nl.sbase.recipes.flagOf

/**
 * A rating of at most 10, by tapping or by sliding along it. Tapping the current rating removes it. [from] is the
 * lowest rating there is.
 */
@Composable
fun RatingBar(value: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier, from: Int = 1, color: Color = Sb.colors.accent, empty: Color = Sb.colors.raised) {
    val haptics = rememberHaptics()
    val count = 11 - from
    var sliding by remember { mutableStateOf<Int?>(null) }
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val shown = sliding ?: value
    Row(
        modifier.fillMaxWidth().height(48.dp)
            .pointerInput(count) {
                detectTapGestures { at ->
                    val rating = from + (at.x / size.width * count).toInt().coerceIn(0, count - 1)
                    haptics.confirm()
                    change(if (rating == current) null else rating)
                }
            }
            .pointerInput(count) {
                detectHorizontalDragGestures(
                    onDragCancel = { sliding = null },
                    onDragEnd = {
                        sliding?.let { if (it != current) change(it) }
                        sliding = null
                    },
                ) { pointer, _ ->
                    val rating = from + (pointer.position.x / size.width * count).toInt().coerceIn(0, count - 1)
                    if (rating != sliding) haptics.tick()
                    sliding = rating
                    pointer.consume()
                }
            }
            .clearAndSetSemantics {
                contentDescription = t("Rating")
                stateDescription = value?.let { t("recipes.rate", "rating" to it) } ?: t("recipes.noRating")
                progressBarRangeInfo = ProgressBarRangeInfo((value ?: from).toFloat(), from.toFloat()..10f, count - 2)
                setProgress { target ->
                    change(Math.round(target).coerceIn(from, 10))
                    true
                }
            },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (rating in from..10) {
            val lit = shown != null && rating <= shown
            val fill by animateColorAsState(if (lit) color else empty, label = "rating")
            Box(
                Modifier.weight(1f).fillMaxHeight().padding(vertical = 3.dp).clip(RoundedCornerShape(8.dp)).background(fill),
                contentAlignment = Alignment.Center,
            ) {
                Text("$rating", style = Sb.type.label, color = if (lit) Sb.colors.onAccent else Sb.colors.muted, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun statusColor(status: String): Color = when (status) {
    "success" -> Sb.colors.accent
    "needs tweak" -> Color(0xFFFBBF24)
    "failure" -> Sb.colors.danger
    "archived" -> Sb.colors.subtle
    else -> Color(0xFFE4E4E7)
}

@Composable
fun StatusPill(status: String, modifier: Modifier = Modifier) = Pill(t(status), modifier, statusColor(status))

@Composable
fun StatusChips(status: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in RECIPE_STATUSES) SbChip(
            t(option), option == status,
            {
                if (option != status) {
                    haptics.tick()
                    onChange(option)
                }
            },
            color = statusColor(option),
        )
    }
}

/** The flag of the kitchen on a quiet tile. */
@Composable
fun KitchenTile(kitchen: String?, modifier: Modifier = Modifier) {
    Box(
        modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Sb.colors.raised).semantics { },
        contentAlignment = Alignment.Center,
    ) {
        val flag = flagOf(kitchen)
        if (flag != null) Text(flag, Modifier.clearAndSetSemantics { }, style = Sb.type.heading)
        else Icon(Lucide.UtensilsCrossed, null, Modifier.size(20.dp), tint = Sb.colors.muted)
    }
}

@Composable
fun RatingLabel(text: String, color: Color = Sb.colors.accent) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Lucide.Star, null, Modifier.size(14.dp), tint = color)
        Text(text, style = Sb.type.label, color = color)
    }
}

@Composable
fun FieldTitle(text: String, modifier: Modifier = Modifier, detail: String? = null) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = Sb.type.label, color = Sb.colors.muted)
        if (detail != null) Text(detail, style = Sb.type.small, color = Sb.colors.subtle)
    }
}

/** The button at the bottom of a form, above the keyboard. */
@Composable
fun SaveBar(text: String, enabled: Boolean = true, onSave: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Sb.colors.background).navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        SbButton(
            text, onSave, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), ButtonKind.Primary, enabled = enabled,
        )
    }
}

/** Values to tap instead of typing them. */
@Composable
fun Suggestions(values: List<String>, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    if (values.isEmpty()) return
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (value in values) SbChip(value, false, { onPick(value) })
    }
}

@Composable
internal fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    SbIconButton(icon, label, onClick, tint = Sb.colors.muted, iconSize = 18.dp)
