package nl.sbase.resume.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import kotlin.math.roundToInt
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.HairLine
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.SbSwitch
import nl.sbase.core.ui.hex
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.resume.COLUMN_WIDTH
import nl.sbase.resume.CURATED_FONTS
import nl.sbase.resume.FONT_SCALE
import nl.sbase.resume.GOOGLE_PREFIX
import nl.sbase.resume.Resume
import nl.sbase.resume.StepRange
import nl.sbase.resume.fontLabel
import nl.sbase.resume.isGoogleFamily
import nl.sbase.resume.pdf.CvPdf

private enum class Sheet { Color, TitleFont, TextFont }

@Composable
internal fun LookCard(resume: Resume, edits: CvEdits) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val name = rememberDraft(resume.name) { if (it.isNotBlank()) edits.settings("name" to it.trim()) }
    SbCard {
        SbField(
            name.value, { name.set(it.take(100)) }, t("Naam van dit CV"), error = if (name.value.isBlank()) t("resume.nameRequired") else null,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        )
        SbRow(t("Accentkleur"), Modifier.padding(top = 6.dp), onClick = { sheet = Sheet.Color }, trailing = {
            Box(Modifier.size(28.dp).background(hex(resume.accentColor), CircleShape).border(1.dp, Sb.colors.line, CircleShape))
            Arrow()
        })
        HairLine()
        FontRow(t("Lettertype titels"), resume.titleFont) { sheet = Sheet.TitleFont }
        StepSlider(t("Grootte titels"), FONT_SCALE, resume.titleScalePct, { "$it%" }) { edits.settings("titleScalePct" to it) }
        HairLine()
        FontRow(t("Lettertype tekst"), resume.textFont) { sheet = Sheet.TextFont }
        StepSlider(t("Grootte tekst"), FONT_SCALE, resume.textScalePct, { "$it%" }) { edits.settings("textScalePct" to it) }
        HairLine()
        StepSlider(
            t("Kolombreedte"), COLUMN_WIDTH, resume.leftWidthPct, { if (resume.swapColumns) "${100 - it} / $it" else "$it / ${100 - it}" },
            mirrored = resume.swapColumns,
        ) { edits.settings("leftWidthPct" to it) }
        SbSwitch(t("Kolommen omwisselen"), resume.swapColumns, { edits.settings("swapColumns" to it) })
    }
    when (sheet) {
        Sheet.Color -> ColorSheet(resume.accentColor, { sheet = null }) { edits.settings("accentColor" to it) }
        Sheet.TitleFont -> FontSheet(t("Lettertype titels"), resume.titleFont, { sheet = null }) { edits.settings("titleFont" to it) }
        Sheet.TextFont -> FontSheet(t("Lettertype tekst"), resume.textFont, { sheet = null }) { edits.settings("textFont" to it) }
        null -> Unit
    }
}

@Composable
private fun FontRow(label: String, value: String, onClick: () -> Unit) = SbRow(label, onClick = onClick, trailing = {
    Text(fontLabel(value), fontFamily = previewFamily(value), fontSize = 16.sp, color = Sb.colors.text, maxLines = 1)
    Arrow()
})

/** The font itself, as soon as it is read. */
@Composable
private fun previewFamily(value: String): FontFamily? {
    val core = LocalCore.current
    val family by produceState<FontFamily?>(null, value) {
        this.value = runCatching { FontFamily(CvPdf.of(core).fonts.get(value).regular) }.getOrNull()
    }
    return family
}

/** A slider that only stops at the values of [range], with a tick at each of them. Saves when it is let go. */
@Composable
private fun StepSlider(
    label: String,
    range: StepRange,
    value: Int,
    text: (Int) -> String,
    mirrored: Boolean = false,
    onDone: (Int) -> Unit,
) {
    val haptics = rememberHaptics()
    fun shown(amount: Int) = (if (mirrored) range.min + range.max - amount else amount).toFloat()
    var place by remember(value, mirrored) { mutableFloatStateOf(shown(value)) }
    val amount = range.snap(shown(place.roundToInt()))
    Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = Sb.type.label, color = Sb.colors.muted)
            Text(text(amount), style = Sb.type.label.copy(fontFeatureSettings = "tnum"))
        }
        Slider(
            place, {
                if (range.snap(it) != range.snap(place)) haptics.tick()
                place = it
            },
            Modifier.height(44.dp).semantics { contentDescription = label },
            valueRange = range.min.toFloat()..range.max.toFloat(), steps = range.stops,
            onValueChangeFinished = { if (amount != value) onDone(amount) },
            colors = SliderDefaults.colors(
                thumbColor = Sb.colors.text, activeTrackColor = Sb.colors.muted, inactiveTrackColor = Sb.colors.raised,
                activeTickColor = Color.Transparent, inactiveTickColor = Sb.colors.subtle,
            ),
        )
    }
}

@Composable
private fun FontSheet(title: String, value: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val core = LocalCore.current
    val actions = rememberActions()
    val haptics = rememberHaptics()
    var family by remember { mutableStateOf(if (value.startsWith(GOOGLE_PREFIX)) value.removePrefix(GOOGLE_PREFIX) else "") }
    var busy by remember { mutableStateOf(false) }
    fun load() {
        val name = family.trim()
        if (busy || name.isEmpty()) return
        busy = true
        actions.live({ busy = false }) {
            if (!isGoogleFamily(name)) throw ApiException("resume.invalidFontFamily", 400)
            CvPdf.of(core).fonts.get(GOOGLE_PREFIX + name)
            onPick(GOOGLE_PREFIX + name)
            onClose()
        }
    }
    SbSheet(onClose, title = title) {
        Column {
            for (font in CURATED_FONTS) {
                Row(
                    Modifier.fillMaxWidth().tap {
                        haptics.tick()
                        onPick(font.id)
                    }.height(52.dp).padding(horizontal = 8.dp).semantics { selected = font.id == value },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(font.label, Modifier.weight(1f), fontFamily = previewFamily(font.id), fontSize = 18.sp)
                    if (font.id == value) Icon(Lucide.Check, null, Modifier.size(20.dp), tint = Sb.colors.accent)
                }
            }
        }
        SbField(
            family, { family = it.take(60) }, t("Naam van de Google Font"), placeholder = t("bijv. Open Sans"), hint = t("resume.app.googleHint"),
            keyboard = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Go),
            actions = KeyboardActions { load() },
            trailing = if (value.startsWith(GOOGLE_PREFIX)) ({ Icon(Lucide.Check, null, Modifier.size(20.dp), tint = Sb.colors.accent) }) else null,
        )
        SbButton(t("Gebruik"), ::load, Modifier.fillMaxWidth(), icon = Lucide.Download, enabled = family.isNotBlank(), busy = busy)
    }
}

private val SWATCHES = listOf(
    "#1f7bc4", "#0f4c81", "#0e7490", "#0f766e", "#15803d", "#4d7c0f", "#b45309", "#c2410c", "#b91c1c", "#be185d", "#7e22ce", "#4338ca", "#374151", "#111111",
)
private val HEX = Regex("#[0-9a-fA-F]{6}")

@Composable
private fun ColorSheet(value: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val haptics = rememberHaptics()
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(value.takeIf(HEX::matches) ?: "#1f7bc4"), it) } }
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
    SbSheet(onClose, title = t("Accentkleur")) { close ->
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, maxItemsInEachRow = 7) {
            for (color in SWATCHES) Box(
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
                    if (color.equals(text, true)) Icon(Lucide.Check, null, Modifier.size(18.dp), tint = Color.White)
                }
            }
        }
        val pure = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)
        ColorSlider(t("resume.app.hue"), hue / 360, (0..6).map { Color.hsv(it * 60f % 360, 1f, 1f) }) { hue = it * 360; mixed() }
        ColorSlider(t("resume.app.saturation"), saturation, listOf(Color.hsv(hue.coerceIn(0f, 360f), 0f, brightness), Color.hsv(hue.coerceIn(0f, 360f), 1f, brightness))) { saturation = it; mixed() }
        ColorSlider(t("resume.app.brightness"), brightness, listOf(Color.Black, pure)) { brightness = it; mixed() }
        SbField(
            text, { show("#" + it.filter { char -> char.isLetterOrDigit() }.take(6).lowercase()) }, t("resume.app.colorCode"),
            error = if (HEX.matches(text)) null else t("resume.invalidAccentColor"),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            leading = { Box(Modifier.size(22.dp).background(hex(text), CircleShape)) },
        )
        SbButton(t("app.choose"), {
            if (!text.equals(value, true)) onPick(text)
            close()
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = HEX.matches(text))
    }
}

@Composable
private fun ColorSlider(label: String, value: Float, colors: List<Color>, onChange: (Float) -> Unit) {
    Slider(
        value.coerceIn(0f, 1f), onChange, Modifier.height(44.dp).semantics { contentDescription = label },
        thumb = { Box(Modifier.size(26.dp).background(Color.White, CircleShape).border(3.dp, Color(0xFF111111), CircleShape)) },
        track = { Box(Modifier.fillMaxWidth().height(14.dp).background(androidx.compose.ui.graphics.Brush.horizontalGradient(colors), CircleShape)) },
    )
}
