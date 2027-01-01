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
)

/** "The Signal Panel", see `DESIGN.md`. */
val SignalPalette = Palette(
    background = Color(0xFF000000),
    surface = Color(0xFF171717),
    raised = Color(0xFF262626),
    sheet = Color(0xFF171717),
    inset = Color(0x0FFFFFFF),
    line = Color(0x1AFFFFFF),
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

@Immutable
class Type(val body: FontFamily) {
    private val trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    private fun style(size: Float, weight: Int, height: Float, family: FontFamily = body, spacing: Float = 0f) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight(weight),
        fontSize = size.sp,
        lineHeight = (size * height).sp,
        letterSpacing = spacing.em,
        lineHeightStyle = trim,
    )

    /** The title of a page. Once per screen. */
    val display = style(30f, 400, 1.12f, Fonts.display, -0.02f)
    val heading = style(20f, 500, 1.25f)
    val title = style(16f, 500, 1.3f)
    val text = style(15f, 400, 1.45f)
    val small = style(13f, 400, 1.4f)
    val label = style(13f, 500, 1.35f, spacing = 0.01f)
    val tiny = style(11f, 500, 1.3f)
    /** Numbers: amounts, counters, timers. Digits keep their width. */
    val number = style(16f, 600, 1.2f, Fonts.display, -0.01f).copy(fontFeatureSettings = "tnum")
    val figure = style(34f, 700, 1.05f, Fonts.display, -0.03f).copy(fontFeatureSettings = "tnum")
    val hero = style(56f, 700, 1f, Fonts.display, -0.045f).copy(fontFeatureSettings = "tnum")
    val mono = style(13f, 400, 1.45f, Fonts.mono)
}

private val SignalType = Type(Fonts.epilogue)
private val FinType = Type(Fonts.inter)

private val LocalPalette = staticCompositionLocalOf { SignalPalette }
private val LocalType = staticCompositionLocalOf { SignalType }
private val LocalCalm = staticCompositionLocalOf { false }

/** Tokens of the design system around the caller. */
object Sb {
    val colors: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current
    val type: Type @Composable @ReadOnlyComposable get() = LocalType.current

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
