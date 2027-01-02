package nl.sbase.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import nl.sbase.core.text.t

private val HEX = Regex("#[0-9a-fA-F]{6}")

/**
 * Choosing a colour: a swatch, the three sliders or the code itself. [more] comes under the button.
 */
@Composable
fun ColorSheet(
    title: String,
    value: String,
    swatches: List<String>,
    onClose: () -> Unit,
    more: (@Composable (close: () -> Unit) -> Unit)? = null,
    onPick: (String) -> Unit,
) {
    val haptics = rememberHaptics()
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(value.takeIf(HEX::matches) ?: Look.BRAND), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var saturation by remember { mutableFloatStateOf(start[1]) }
    var brightness by remember { mutableFloatStateOf(start[2]) }
    var text by remember { mutableStateOf(value) }
    fun show(next: String) {
        text = next
        if (HEX.matches(next)) FloatArray(3).let {
            android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(next), it)
            hue = it[0]
            saturation = it[1]
            brightness = it[2]
        }
    }
    fun mixed() {
        text = "#%06x".format(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness)) and 0xFFFFFF)
    }
    SbSheet(onClose, title = title) { close ->
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, maxItemsInEachRow = 7) {
            for (color in swatches) Box(
                Modifier.size(44.dp).tap(shape = CircleShape) {
                    haptics.tick()
                    show(color)
                }.semantics {
                    contentDescription = color
                    selected = color.equals(text, true)
                },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(34.dp).background(hex(color), CircleShape).border(1.dp, Sb.colors.line, CircleShape), contentAlignment = Alignment.Center) {
                    if (color.equals(text, true)) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = Accents.inkOn(color))
                }
            }
        }
        val pure = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)
        ColorSlider(t("app.color.hue"), hue / 360, (0..6).map { Color.hsv(it * 60f % 360, 1f, 1f) }) { hue = it * 360; mixed() }
        ColorSlider(t("app.color.saturation"), saturation, listOf(Color.hsv(hue.coerceIn(0f, 360f), 0f, brightness), Color.hsv(hue.coerceIn(0f, 360f), 1f, brightness))) { saturation = it; mixed() }
        ColorSlider(t("app.color.brightness"), brightness, listOf(Color.Black, pure)) { brightness = it; mixed() }
        SbField(
            text, { show("#" + it.filter { char -> char.isLetterOrDigit() }.take(6).lowercase()) }, t("app.color.code"),
            error = if (HEX.matches(text)) null else t("app.color.invalid"),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            leading = { Box(Modifier.size(22.dp).background(hex(text), CircleShape)) },
        )
        SbButton(t("app.choose"), {
            if (!text.equals(value, true)) onPick(text)
            close()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = HEX.matches(text))
        more?.invoke(close)
    }
}

@Composable
private fun ColorSlider(label: String, value: Float, colors: List<Color>, onChange: (Float) -> Unit) {
    Slider(
        value.coerceIn(0f, 1f), onChange, Modifier.height(44.dp).semantics { contentDescription = label },
        thumb = { Box(Modifier.size(26.dp).background(Color.White, CircleShape).border(3.dp, Color(0xFF111111), CircleShape)) },
        track = { Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.horizontalGradient(colors), CircleShape)) },
    )
}
