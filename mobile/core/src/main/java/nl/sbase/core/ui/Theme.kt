package nl.sbase.core.ui

import android.provider.Settings
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
    /** What went well or is on: green whatever the accent is. */
    val positive: Color = Color(0xFF00E3A4),
    /** Finance and Cashflow use tonal layers only; the rest draws a thin edge around cards. */
    val cardEdge: Color,
    val cardRadius: Dp,
    val controlRadius: Dp,
    /** The bar at the top and the line under it. */
    val bar: Color = TwDark.zinc950,
    val barLine: Color = Color(0x1AFFFFFF),
    /** Behind a sheet or a question. */
    val backdrop: Color = Color(0x99000000),
    /** The edge of a field that has the focus. */
    val focus: Color = Color(0xFF737373),
    val isLight: Boolean = false,
    /** Finance, Cashflow or Filmavond, which have shapes and motion of their own. */
    val isFin: Boolean = false,
)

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

private val LocalPalette = staticCompositionLocalOf { SignalDark }

/** The module whose accent applies, by id. The app gives it from the route, because a dialog cannot see that. */
val LocalAccentModule = staticCompositionLocalOf<String?> { null }
private val LocalType = staticCompositionLocalOf { SignalType }
private val LocalCalm = staticCompositionLocalOf { false }

/** Tokens of the design system around the caller. */
object Sb {
    val colors: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
    val type: Type @Composable @ReadOnlyComposable get() = LocalType.current

    /** Finance, Cashflow or Filmavond, which have shapes and motion of their own. */
    val isFin: Boolean @Composable @ReadOnlyComposable get() = LocalPalette.current.isFin

    /** The user asked Android for less motion: replace movement by a fade or nothing. */
    val reducedMotion: Boolean @Composable @ReadOnlyComposable get() = LocalCalm.current
}

/**
 * Wraps the app, and once more the modules that have their own palette. The accent is the one the user chose for the
 * module around it. What stays dark in both themes, such as a photo viewer, is wrapped in [SignalDark] or [FinDark].
 */
@Composable
fun SbTheme(palette: Palette = SignalPalette, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val type = if (palette.isFin) FinType else SignalType
    val calm = remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val accent = Look.accent(LocalAccentModule.current ?: LocalModule.current?.id, palette.isLight)
    val colors = remember(palette, accent) { palette.copy(accent = accent) }
    val scheme = remember(colors) { scheme(colors) }
    val typography = remember(type) {
        Typography(
            displaySmall = type.display, headlineSmall = type.heading, titleLarge = type.heading, titleMedium = type.title,
            titleSmall = type.label, bodyLarge = type.text, bodyMedium = type.text, bodySmall = type.small,
            labelLarge = type.label, labelMedium = type.label, labelSmall = type.tiny,
        )
    }
    MaterialTheme(colorScheme = scheme, typography = typography) {
        CompositionLocalProvider(
            LocalPalette provides colors,
            LocalType provides type,
            LocalCalm provides calm,
            LocalContentColor provides colors.text,
            LocalTextStyle provides type.text,
            LocalTextSelectionColors provides TextSelectionColors(accent, accent.copy(alpha = 0.35f)),
            content = content,
        )
    }
}

private fun scheme(colors: Palette) = (if (colors.isLight) lightColorScheme() else darkColorScheme()).copy(
    primary = colors.accent,
    onPrimary = colors.onAccent,
    primaryContainer = colors.raised,
    onPrimaryContainer = colors.text,
    secondary = colors.text,
    onSecondary = colors.background,
    secondaryContainer = colors.raised,
    onSecondaryContainer = colors.text,
    tertiary = colors.accent,
    background = colors.background,
    onBackground = colors.text,
    surface = colors.surface,
    onSurface = colors.text,
    surfaceVariant = colors.raised,
    onSurfaceVariant = colors.muted,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = colors.background,
    surfaceContainerLow = colors.surface,
    surfaceContainer = colors.surface,
    surfaceContainerHigh = colors.surface,
    surfaceContainerHighest = colors.raised,
    outline = colors.line,
    outlineVariant = colors.line,
    error = colors.danger,
    onError = colors.background,
    scrim = Color.Black,
)

/** Parses `#rrggbb`. */
fun hex(value: String?, fallback: Color = Color(0xFF94A3B8)): Color =
    value?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) } ?: fallback
