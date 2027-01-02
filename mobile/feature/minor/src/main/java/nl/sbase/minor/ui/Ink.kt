package nl.sbase.minor.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.Palette
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.SignalPalette
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.hex
import nl.sbase.minor.StoryType

/** The colours of `data-minor-theme` in `globals.css`: the light theme turns the grey scale around. */
@Immutable
internal class Ink(
    val isLight: Boolean,
    val background: Color,
    val white: Color,
    val zinc200: Color,
    val zinc300: Color,
    val zinc400: Color,
    val zinc500: Color,
    val zinc600: Color,
    val zinc800: Color,
    val zinc900: Color,
    val zinc950: Color,
    val brand: Color,
    val emerald300: Color,
    val emerald400: Color,
    val emerald950: Color,
    val amber300: Color,
    val amber400: Color,
    val red400: Color,
    val orange400: Color,
    val sky400: Color,
    val purple300: Color,
    val purple400: Color,
) {
    /** `white/10` and `white/5`. */
    val edge = white.copy(alpha = 0.1f)
    val faint = white.copy(alpha = 0.05f)
}

internal val DarkInk = Ink(
    false, Color.Black, Color.White, Tw.zinc200, Tw.zinc300, Tw.zinc400, Tw.zinc500, Tw.zinc600, Tw.zinc800, Tw.zinc900, Tw.zinc950,
    Color(0xFF00E3A4), Tw.emerald300, Tw.emerald400, Tw.emerald950, Tw.amber300, Tw.amber400, Tw.red400, Tw.orange400, Tw.sky400, Tw.purple300, Tw.purple400,
)

internal val LightInk = Ink(
    true, Color(0xFFFCFCFC), Color(0xFF0A0A0A), Color(0xFF27272A), Color(0xFF3F3F46), Color(0xFF52525C), Color(0xFF62626C), Color(0xFF71717B),
    Color(0xFFE4E4E7), Color(0xFFF0F0F1), Color(0xFFF7F7F7), Color(0xFF006748), Color(0xFF006D4C), Color(0xFF006D4C), Color(0xFFECFDF5),
    Color(0xFFA24100), Color(0xFFA24100), Color(0xFFB30009), Color(0xFFB02D00), Color(0xFF00609B), Color(0xFF8200DB), Color(0xFF8200DB),
)

internal val Orange500 = Color(0xFFFF6900)
internal val Purple500 = Color(0xFFAD46FF)

private val LightPalette: Palette = SignalPalette.copy(
    background = LightInk.background, surface = Color.White, raised = Color(0xFFEEEEEE), sheet = Color.White, inset = Color(0x0A000000),
    line = Color(0x1A000000), field = Color(0x1F000000), text = LightInk.white, muted = LightInk.zinc400, subtle = LightInk.zinc500,
    accent = LightInk.brand, onAccent = LightInk.zinc950, danger = Color(0xFFE7000B), dangerSurface = Color(0xFFFDECEC),
    warning = LightInk.amber400, cardEdge = Color(0x1A000000), bar = LightInk.zinc950, barLine = Color(0x1F000000),
)

internal val LocalInk = staticCompositionLocalOf { DarkInk }

/** The choice of theme, kept on this phone as the web keeps it in a cookie. */
internal object MinorTheme {
    private const val KEY = "light"
    private var chosen by mutableStateOf<Boolean?>(null)

    private fun saved(context: Context) = context.getSharedPreferences("minor-theme", Context.MODE_PRIVATE)
    fun isLight(context: Context) = chosen ?: saved(context).getBoolean(KEY, false)
    fun set(context: Context, light: Boolean) {
        chosen = light
        saved(context).edit().putBoolean(KEY, light).apply()
    }
}

/** Puts a page of this module in the theme that was chosen. */
@Composable
internal fun Themed(light: Boolean = MinorTheme.isLight(LocalContext.current), content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalInk provides if (light) LightInk else DarkInk) { SbTheme(if (light) LightPalette else SignalPalette, content) }

/** A Tailwind text size in sp with its line height and weight. */
@Composable
internal fun type(size: Number, weight: Int = 400, line: Number = lineOf(size), family: FontFamily = Fonts.epilogue, spacing: Float = 0f): TextStyle =
    Sb.type.text.copy(
        fontSize = size.toFloat().sp, lineHeight = line.toFloat().sp, fontWeight = FontWeight(weight), fontFamily = family, letterSpacing = spacing.em,
    )

@Composable
internal fun mono(size: Number, weight: Int = 400, line: Number = lineOf(size)): TextStyle = type(size, weight, line, Fonts.mono)

private fun lineOf(size: Number): Float = when (size.toFloat()) {
    12f -> 16f
    14f -> 20f
    16f -> 24f
    18f -> 28f
    20f -> 28f
    24f -> 32f
    30f -> 36f
    36f -> 40f
    else -> size.toFloat() * 1.5f
}

private val Brand = Color(0xFF00E3A4)

/** The plain colour of a story type. */
internal fun typeColor(type: StoryType): Color = if (type.color == "brand") Brand else hex(type.color, Color(0xFF71717A))

/** `readableTypeColor`: moved towards the text colour until it can be read on its own tint. */
internal fun Ink.readable(color: Color): Color {
    val mixed = lerp(if (isLight) white else Color.White, color, if (isLight) 0.6f else 0.78f).convert(ColorSpaces.Oklab)
    return Color(mixed.red.coerceIn(if (isLight) 0f else 0.7f, if (isLight) 0.48f else 1f), mixed.green, mixed.blue, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}
