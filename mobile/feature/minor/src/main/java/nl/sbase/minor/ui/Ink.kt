package nl.sbase.minor.ui

import nl.sbase.core.ui.TwScale
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import nl.sbase.core.ui.Fonts
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbTheme
import nl.sbase.core.ui.Look
import nl.sbase.core.ui.SignalDark
import nl.sbase.core.ui.SignalLight
import nl.sbase.core.ui.TwDark
import nl.sbase.core.ui.TwLight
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

/** The scale of [Tw] with the accent that was chosen for this module. */
internal fun ink(light: Boolean, brand: Color): Ink = (if (light) TwLight else TwDark).run {
    Ink(
        light, if (light) SignalLight.background else SignalDark.background, white, zinc200, zinc300, zinc400, zinc500, zinc600, zinc800, zinc900, zinc950,
        brand, emerald300, emerald400, emerald950, amber300, amber400, red400, orange400, sky400, purple300, purple400,
    )
}

internal val Orange500 = Color(0xFFFF6900)
internal val Purple500 = Color(0xFFAD46FF)

internal val LocalInk = staticCompositionLocalOf { ink(false, hex(Look.BRAND)) }

/** The Tailwind scale that goes with [LocalInk], so that the presentation is dark all over. */
internal val tw: TwScale @Composable @ReadOnlyComposable get() = if (LocalInk.current.isLight) TwLight else TwDark

/** The tint behind a choice that is on; lighter on a light page, as on the web. */
internal fun Ink.chosen(dark: Float) = brand.copy(alpha = if (isLight) 0.07f else dark)

/** Puts a page of this module in the theme of the app, or in the other one for what always stays the same. */
@Composable
internal fun Themed(light: Boolean = Look.isLight, content: @Composable () -> Unit) {
    val brand = Look.accent("minor", light)
    val ink = remember(light, brand) { ink(light, brand) }
    CompositionLocalProvider(LocalInk provides ink) { SbTheme(if (light) SignalLight else SignalDark, content) }
}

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

/** The plain colour of a story type; `brand` is the accent of the user. */
internal fun Ink.typeColor(type: StoryType): Color = if (type.color == "brand") brand else hex(type.color, Color(0xFF71717A))

/** `readableTypeColor`: moved towards the text colour until it can be read on its own tint. */
internal fun Ink.readable(color: Color): Color {
    val mixed = lerp(if (isLight) white else Color.White, color, if (isLight) 0.6f else 0.78f).convert(ColorSpaces.Oklab)
    return Color(mixed.red.coerceIn(if (isLight) 0f else 0.7f, if (isLight) 0.48f else 1f), mixed.green, mixed.blue, 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}
