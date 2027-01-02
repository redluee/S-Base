package nl.sbase.dashboard.ui

import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.Popover
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Upload
import kotlin.math.roundToInt
import nl.sbase.core.text.t
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.dashboard.Cover
import nl.sbase.dashboard.CoverPhoto
import nl.sbase.dashboard.CoverStore

/** The button for the photo behind the greeting. What is changed shows at once, because the page stays in sight. */
@Composable
internal fun CoverMenu(store: CoverStore) {
    var open by remember { mutableStateOf(false) }
    val cover = store.cover
    val haptics = rememberHaptics()
    val picker = rememberFilePicker { store.use(it) }
    fun choose(photo: CoverPhoto) {
        haptics.tick()
        store.save(cover.copy(photo = photo))
    }
    Box {
        RoundButton(Lucide.Image, t("dashboard.cover.settings")) { open = true }
        if (open) SbTheme { Popover(t("dashboard.cover.title"), 320.dp, { open = false }) {
            val label = Sb.type.label.copy(letterSpacing = 0.em)
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("dashboard.cover.title"), Modifier.weight(1f).semantics { heading() }, style = Sb.type.text.copy(fontWeight = FontWeight.SemiBold))
                    Row(
                        Modifier.clickable(null, null, role = Role.Button, onClick = store::reset),
                        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                    ) {
                        Icon(Lucide.RotateCcw, null, Modifier.size(14.dp), tint = Sb.colors.muted)
                        Text(t("dashboard.cover.reset"), Modifier.padding(vertical = 6.dp), style = Sb.type.small, color = Sb.colors.muted)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                    val each = Modifier.weight(1f)
                    Choice(t("dashboard.cover.default"), cover.photo == CoverPhoto.Default, each) { choose(CoverPhoto.Default) }
                    Choice(t("dashboard.cover.none"), cover.photo == CoverPhoto.None, each) { choose(CoverPhoto.None) }
                    Choice(t("dashboard.cover.upload"), cover.photo == CoverPhoto.Own, each, Lucide.Upload, picker.photo)
                }
                if (cover.own != null && cover.photo != CoverPhoto.Own) Choice(t("dashboard.app.coverOwn"), false, Modifier.fillMaxWidth().padding(bottom = 12.dp)) { choose(CoverPhoto.Own) }
                if (cover.photo != CoverPhoto.None) {
                    Slide(t("dashboard.cover.blur"), cover.blur, Cover.MAX_BLUR, "px") { store.save(store.cover.copy(blur = it)) }
                    Slide(t("dashboard.cover.brightness"), cover.brightness, 100, "%") { store.save(store.cover.copy(brightness = it)) }
                }
                Text(t("dashboard.app.coverOnly"), style = Sb.type.small.copy(fontWeight = label.fontWeight), color = Sb.colors.subtle)
            }
        } }
    }
}

@Composable
private fun Choice(name: String, chosen: Boolean, modifier: Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val quick = tween<Color>(150, easing = Motion.InOut)
    val fill by animateColorAsState(if (chosen) Sb.colors.text else Tw.white.copy(alpha = 0.07f), quick, label = "choice")
    val ink by animateColorAsState(if (chosen) Tw.black else Sb.colors.text, quick, label = "choiceInk")
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(fill).clickable(null, null, role = Role.Button, onClick = onClick).semantics { selected = chosen }
            .heightIn(min = 44.dp).padding(horizontal = 8.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = ink)
        Text(name, style = Sb.type.label.copy(letterSpacing = 0.em), color = ink, maxLines = 1)
    }
}

/** A range field as the browser draws it, in the colour of the app. */
@Composable
private fun Slide(name: String, value: Int, highest: Int, unit: String, onChange: (Int) -> Unit) = Column(Modifier.padding(bottom = 6.dp)) {
    val change by rememberUpdatedState(onChange)
    val accent = Sb.colors.accent
    val light = Sb.colors.isLight
    val track = if (light) Color(0xFFE6E6E9) else Color(0xFF3B3B3B)
    val rim = if (light) Color(0xFF8A8A8F) else Color(0xFF858585)
    Row {
        val style = Sb.type.label.copy(letterSpacing = 0.em, lineHeight = 19.5.sp)
        Text(name, Modifier.weight(1f), style = style.copy(fontWeight = FontWeight.Normal), color = Sb.colors.muted)
        Text("$value$unit", style = style.copy(fontFeatureSettings = "tnum"))
    }
    Canvas(
        Modifier.fillMaxWidth().height(44.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..highest.toFloat())
                setProgress {
                    change(it.roundToInt().coerceIn(0, highest))
                    true
                }
            }
            .pointerInput(highest) {
                fun set(x: Float) {
                    val knob = 8.dp.toPx()
                    change(((x - knob) / (size.width - knob * 2) * highest).roundToInt().coerceIn(0, highest))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    set(down.position.x)
                    horizontalDrag(down.id) {
                        it.consume()
                        set(it.position.x)
                    }
                }
            },
    ) {
        val knob = 8.dp.toPx()
        val x = knob + (size.width - knob * 2) * value / highest
        val bar = 8.dp.toPx()
        val top = size.height / 2 - bar / 2
        val round = CornerRadius(bar / 2)
        drawRoundRect(track, Offset(0f, top), Size(size.width, bar), round)
        drawRoundRect(accent, Offset(0f, top), Size(x, bar), round)
        val line = 1.dp.toPx()
        drawRoundRect(rim, Offset(line / 2, top + line / 2), Size(size.width - line, bar - line), round, Stroke(line))
        drawCircle(accent, knob, Offset(x, size.height / 2))
    }
}
