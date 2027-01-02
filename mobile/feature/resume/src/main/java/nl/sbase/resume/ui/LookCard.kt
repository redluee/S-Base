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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.hex
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.resume.COLUMN_WIDTH
import nl.sbase.resume.CURATED_FONTS
import nl.sbase.resume.Entry
import nl.sbase.resume.FONT_SCALE
import nl.sbase.resume.GOOGLE_PREFIX
import nl.sbase.resume.Resume
import nl.sbase.resume.isGoogleFamily
import nl.sbase.resume.pdf.CvPdf

/** "Opmaak": the name, the colour, the fonts and the columns. */
@Composable
internal fun LookCard(resume: Resume, edits: CvEdits) {
    val navigate = LocalNavigate.current
    var choosing by remember { mutableStateOf(false) }
    val name = rememberDraft(resume.name) { if (it.isNotBlank()) edits.settings("name" to it.trim()) }
    Block(title = t("Opmaak"), gap = 20.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Entry(
                name.value, { name.set(it.take(100)) }, t("Naam van dit CV"), Modifier.weight(1f),
                error = if (name.value.isBlank()) t("resume.nameRequired") else null,
                keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(t("Accentkleur"))
                Box(
                    Modifier.size(56.dp, 44.dp).tap(shape = Small) { choosing = true }.background(Tw.zinc950).border(1.dp, Edge, Small)
                        .semantics { contentDescription = t("Accentkleur") }.padding(7.dp).background(hex(resume.accentColor), RoundedCornerShape(3.dp)),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Line()
            FontPicker(t("Lettertype titels"), resume.titleFont, Modifier.padding(top = 8.dp)) { edits.settings("titleFont" to it) }
            StepSlider(t("Grootte titels"), FONT_SCALE, resume.titleScalePct, { "$it%" }) { edits.settings("titleScalePct" to it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Line()
            FontPicker(t("Lettertype tekst"), resume.textFont, Modifier.padding(top = 8.dp)) { edits.settings("textFont" to it) }
            StepSlider(t("Grootte tekst"), FONT_SCALE, resume.textScalePct, { "$it%" }) { edits.settings("textScalePct" to it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Line()
            Box(Modifier.padding(top = 8.dp)) {
                StepSlider(
                    t("Kolombreedte"), COLUMN_WIDTH, resume.leftWidthPct, { if (resume.swapColumns) "${100 - it} / $it" else "$it / ${100 - it}" },
                    mirrored = resume.swapColumns,
                ) { edits.settings("leftWidthPct" to it) }
            }
            TickRow(t("Kolommen omwisselen"), resume.swapColumns, { edits.settings("swapColumns" to it) }, 20.dp, Sb.type.text, 12.dp)
        }
        Text(
            linked(t("Foto, persoonsgegevens, vaardigheden, talen en hobby's beheer je op de") + " ", t("profielpagina"), ".") { navigate("/resume/profile") },
            style = Sb.type.small, color = Tw.zinc500,
        )
    }
    if (choosing) ColorSheet(resume.accentColor, { choosing = false }) { edits.settings("accentColor" to it) }
}

private const val GOOGLE = "__google"

/** One of the fonts of the app, or the name of a Google Font: `[id]/font-picker.tsx`. */
@Composable
private fun FontPicker(label: String, value: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val core = LocalCore.current
    val actions = rememberActions()
    val isGoogle = value.startsWith(GOOGLE_PREFIX)
    var typing by rememberSaveable { mutableStateOf(isGoogle) }
    var family by rememberSaveable { mutableStateOf(if (isGoogle) value.removePrefix(GOOGLE_PREFIX) else "") }
    var busy by remember { mutableStateOf(false) }
    fun load() {
        val name = family.trim()
        if (busy || name.isEmpty()) return
        busy = true
        actions.live({ busy = false }) {
            if (!isGoogleFamily(name)) throw ApiException("resume.invalidFontFamily", 400)
            CvPdf.of(core).fonts.get(GOOGLE_PREFIX + name)
            onPick(GOOGLE_PREFIX + name)
        }
    }
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Choice(
            if (typing) GOOGLE else value, CURATED_FONTS.map { it.id to it.label } + (GOOGLE to t("Google Font...")),
            {
                typing = it == GOOGLE
                if (!typing && it != value) onPick(it)
            },
            label,
        )
        if (typing) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Entry(
                family, { family = it.take(60) }, t("Naam van de Google Font"), Modifier.weight(1f), showLabel = false, placeholder = t("bijv. Open Sans"),
                hint = t("resume.app.googleHint").takeIf { !isGoogle || family != value.removePrefix(GOOGLE_PREFIX) },
                keyboard = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Go),
                actions = KeyboardActions { load() },
            )
            EdgeButton(
                t(if (busy) "Laden..." else "Gebruik"), ::load, enabled = !busy && family.isNotBlank(), ink = Tw.zinc200,
                style = Sb.type.small.copy(fontWeight = FontWeight.SemiBold),
            )
        }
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
