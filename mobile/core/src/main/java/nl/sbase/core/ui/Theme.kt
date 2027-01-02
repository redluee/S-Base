package nl.sbase.core.ui

import android.provider.Settings
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import nl.sbase.core.R

/** The colours of one design system. */
@Immutable
data class Palette(
    val background: Color,
    /** Cards, sheets and other raised surfaces. */
    val surface: Color,
    /** One step lighter: selected, pressed, fields. */
    val raised: Color,
    val sheet: Color,
    val inset: Color,
    val line: Color,
    /** The edge of a field. */
    val field: Color,
    val text: Color,
    val muted: Color,
    val subtle: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val dangerSurface: Color,
    val warning: Color = Color(0xFFFFD166),
    /** Finance and Cashflow use tonal layers only; the rest draws a thin edge around cards. */
    val cardEdge: Color,
    val cardRadius: Dp,
    val controlRadius: Dp,
    /** The bar at the top and the line under it. */
    val bar: Color = Tw.zinc950,
    val barLine: Color = Color(0x1AFFFFFF),
) {
    val isLight get() = background.luminance() > 0.5f
}

/** "The Signal Panel", see `DESIGN.md`. */
val SignalPalette = Palette(
    background = Color(0xFF000000),
    surface = Color(0xFF171717),
    raised = Color(0xFF262626),
    sheet = Color(0xFF171717),
    inset = Color(0x0BFFFFFF),
    line = Color(0x1AFFFFFF),
    field = Color(0x26FFFFFF),
    text = Color(0xFFFAFAFA),
    muted = Color(0xFFA1A1AA),
    subtle = Color(0xFF8B8B95),
    accent = Color(0xFF00E3A4),
    onAccent = Color(0xFF111111),
    danger = Color(0xFFFF6467),
    dangerSurface = Color(0xFF2A1414),
    cardEdge = Color(0x1AFFFFFF),
    cardRadius = 14.dp,
    controlRadius = 10.dp,
)

/** Finance, Cashflow and Filmavond, see `frontend/src/app/finance/DESIGN.md`. */
val FinPalette = Palette(
    background = Color(0xFF0E1211),
    surface = Color(0xFF161C1B),
    raised = Color(0xFF1F2725),
    sheet = Color(0xFF141A19),
    inset = Color(0xFF1B2221),
    line = Color(0xFF2C3634),
    field = Color.Transparent,
    text = Color(0xFFE6EBEA),
    muted = Color(0xFF8A9491),
    subtle = Color(0xFFA3ADAA),
    accent = Color(0xFF00E3A4),
    onAccent = Color(0xFF04231A),
    danger = Color(0xFFFF8A7A),
    dangerSurface = Color(0xFF2A1C1A),
    cardEdge = Color.Transparent,
    cardRadius = 24.dp,
    controlRadius = 14.dp,
)

/** Colours of `finance.css` and `movies.css` that go with [FinPalette]. */
object FinColors {
    val strong = Color(0xFFF1F5F4)
    val soft = Color(0xFFC9D1CF)
    val seg = Color(0xFFB4BEBB)
    val label = Color(0xFF9FB0AB)
    val ring = Color(0xFF4A5552)
    val accentDeep = Color(0xFF00B884)
    val dangerRaised = Color(0xFF3A2826)
    val dangerText = Color(0xFFF2D4CF)
    val dangerInk = Color(0xFF2A0C07)
    val hairline = Color(0x14E6EBEA)
    val grid = Color(0x12E6EBEA)
    val divider = Color(0x0FE6EBEA)
    val dash = Color(0x29E6EBEA)
    val cursor = Color(0x59E6EBEA)
    val glass = Color(0xEB161C1B)
    val tooltip = Color(0xF0141A19)
}

/** Tailwind colours as the web app uses them. `zinc500` is the lighter one of `globals.css`. */
object Tw {
    val zinc50 = Color(0xFFFAFAFA)
    val zinc100 = Color(0xFFF4F4F5)
    val zinc200 = Color(0xFFE4E4E7)
    val zinc300 = Color(0xFFD4D4D8)
    val zinc400 = Color(0xFF9F9FA9)
    val zinc500 = Color(0xFF8A8A94)
    val zinc600 = Color(0xFF52525C)
    val zinc700 = Color(0xFF3F3F46)
    val zinc800 = Color(0xFF27272A)
    val zinc900 = Color(0xFF18181B)
    val zinc950 = Color(0xFF09090B)
    val red300 = Color(0xFFFFA2A2)
    val red400 = Color(0xFFFF6467)
    val red500 = Color(0xFFFB2C36)
    val orange400 = Color(0xFFFF8904)
    val amber200 = Color(0xFFFEE685)
    val amber300 = Color(0xFFFFD230)
    val amber400 = Color(0xFFFFB900)
    val amber500 = Color(0xFFFE9A00)
    val yellow400 = Color(0xFFFDC700)
    val emerald300 = Color(0xFF5EE9B5)
    val emerald400 = Color(0xFF00D492)
    val emerald500 = Color(0xFF00BC7D)
    val emerald950 = Color(0xFF002C22)
    val sky300 = Color(0xFF74D4FF)
    val sky400 = Color(0xFF00BCFF)
    val blue400 = Color(0xFF51A2FF)
    val purple300 = Color(0xFFDAB2FF)
    val purple400 = Color(0xFFC27AFF)
    val rose400 = Color(0xFFFF637E)
}

@OptIn(ExperimentalTextApi::class)
private fun variable(resource: Int, vararg weights: Int) = FontFamily(
    weights.map {
        Font(resource, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

object Fonts {
    val display = variable(R.font.space_grotesk, 400, 500, 600, 700)
    val epilogue = variable(R.font.epilogue, 400, 500, 600, 700)
    val inter = variable(R.font.inter, 400, 500, 600, 700)
    val mono = variable(R.font.jetbrains_mono, 400, 500, 700)
}

/** Sizes follow the web app: `fin-*` and `mov-*` for Finance, Cashflow and Filmavond, Tailwind's own for the rest. */
@Immutable
class Type(val body: FontFamily, private val fin: Boolean) {
    private val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    private fun style(size: Float, weight: Int, height: Float, family: FontFamily = body, spacing: Float = 0f) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = (size * height).sp,
        letterSpacing = spacing.em,
        lineHeightStyle = trim,
    )

    private fun sized(tailwind: Float, design: Float) = if (fin) design else tailwind

    /** The title of a page. Once per screen. */
    val display = if (fin) style(34f, 700, 1.05f, Fonts.display, -0.03f) else style(28f, 400, 1.1f, Fonts.display, -0.02f)
    /** The title in the bar at the top. */
    val bar = if (fin) style(22f, 700, 1.15f, Fonts.display, -0.02f) else style(22f, 400, 1.15f, Fonts.display, -0.01f)
    /** The title of a Finance sheet. */
    val sheet = style(24f, 700, 1.1f, Fonts.display, -0.02f)
    /** `text-xl font-semibold`, `text-fin-stat`. */
    val heading = style(20f, 600, 1.3f)
    /** `text-base font-medium`: card titles. */
    val title = style(16f, 500, 1.375f)
    /** `text-sm`, `text-fin-body`. */
    val text = style(sized(14f, 15f), 400, if (fin) 1.5f else 1.43f)
    /** `text-xs`, `text-fin-meta`. */
    val small = style(sized(12f, 13f), 400, sized(1.333f, 1.4f))
    val label = style(13f, 500, 1.35f, spacing = sized(0.01f, 0f))
    val tiny = style(11f, 500, 1.3f)
    /** Numbers: amounts, counters, timers. Digits keep their width. */
    val number = style(16f, 600, 1.2f, Fonts.display, -0.01f).copy(fontFeatureSettings = "tnum")
    val figure = style(34f, 700, 1.05f, Fonts.display, -0.03f).copy(fontFeatureSettings = "tnum")
    val hero = style(56f, 700, 1f, Fonts.display, -0.045f).copy(fontFeatureSettings = "tnum")
    val mono = style(13f, 400, 1.45f, Fonts.mono)
}

private val SignalType = Type(Fonts.epilogue, false)
private val FinType = Type(Fonts.inter, true)

private val LocalPalette = staticCompositionLocalOf { SignalPalette }
private val LocalType = staticCompositionLocalOf { SignalType }
private val LocalCalm = staticCompositionLocalOf { false }

/** Tokens of the design system around the caller. */
object Sb {
    val colors: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
    val type: Type @Composable @ReadOnlyComposable get() = LocalType.current

    /** Finance, Cashflow or Filmavond, which have shapes and motion of their own. */
    val isFin: Boolean @Composable @ReadOnlyComposable get() = LocalPalette.current === FinPalette

    /** The user asked Android for less motion: replace movement by a fade or nothing. */
    val reducedMotion: Boolean @Composable @ReadOnlyComposable get() = LocalCalm.current
}

/** Wraps the app, and once more the modules that have their own palette. Always dark, by design. */
@Composable
fun SbTheme(palette: Palette = SignalPalette, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val type = if (palette === FinPalette) FinType else SignalType
    val calm = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val scheme = remember(palette) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.raised,
            onPrimaryContainer = palette.text,
            secondary = palette.text,
            onSecondary = palette.background,
            secondaryContainer = palette.raised,
            onSecondaryContainer = palette.text,
            tertiary = palette.accent,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.raised,
            onSurfaceVariant = palette.muted,
            surfaceTint = Color.Transparent,
            surfaceContainerLowest = palette.background,
            surfaceContainerLow = palette.surface,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surface,
            surfaceContainerHighest = palette.raised,
            outline = palette.line,
            outlineVariant = palette.line,
            error = palette.danger,
            onError = palette.background,
            scrim = Color.Black,
        )
    }
    val typography = remember(type) {
        Typography(
            displaySmall = type.display, headlineSmall = type.heading, titleLarge = type.heading, titleMedium = type.title,
            titleSmall = type.label, bodyLarge = type.text, bodyMedium = type.text, bodySmall = type.small,
            labelLarge = type.label, labelMedium = type.label, labelSmall = type.tiny,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalType provides type,
            LocalCalm provides calm,
            LocalContentColor provides palette.text,
            LocalTextStyle provides type.text,
            LocalTextSelectionColors provides TextSelectionColors(palette.accent, palette.accent.copy(alpha = 0.35f)),
            content = content,
        )
    }
}

/** Parses `#rrggbb`. */
fun hex(value: String?, fallback: Color = Color(0xFF94A3B8)): Color =
    value?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: fallback
