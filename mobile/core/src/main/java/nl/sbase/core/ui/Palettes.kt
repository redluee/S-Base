package nl.sbase.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** "The Signal Panel", see `DESIGN.md`. */
val SignalDark = Palette(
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

/** The values of `theme.css`: a light grey page with white cards. */
val SignalLight = SignalDark.copy(
    background = Color(0xFFF3F3F5),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFEBEBED),
    sheet = Color(0xFFFFFFFF),
    inset = Color(0x0B14141E),
    line = Color(0x1F14141E),
    field = Color(0x3314141E),
    text = Color(0xFF111113),
    muted = Color(0xFF52525C),
    subtle = Color(0xFF5F5F69),
    accent = Color(0xFF007653),
    onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFBE0A14),
    dangerSurface = Color(0xFFFDECEC),
    warning = Color(0xFF8A4B00),
    positive = Color(0xFF007653),
    cardEdge = Color(0x1A14141E),
    bar = Color(0xFFF8F8F8),
    barLine = Color(0x1F14141E),
    backdrop = Color(0x7314141E),
    isLight = true,
)

/** Finance, Cashflow and Filmavond, see `frontend/src/app/finance/DESIGN.md`. */
val FinDark = Palette(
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
    backdrop = Color(0xB8040706),
    isFin = true,
)

val FinLight = FinDark.copy(
    background = Color(0xFFF1F4F3),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFE6ECEA),
    sheet = Color(0xFFFAFCFB),
    inset = Color(0xFFEFF3F2),
    line = Color(0xFFCFD9D6),
    text = Color(0xFF17201D),
    muted = Color(0xFF53615D),
    subtle = Color(0xFF465450),
    accent = Color(0xFF007653),
    onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFAE2F1C),
    dangerSurface = Color(0xFFFDECE8),
    warning = Color(0xFF8A4B00),
    positive = Color(0xFF007653),
    bar = Color(0xFFF8F8F8),
    barLine = Color(0x1F14141E),
    backdrop = Color(0x73121C19),
    isLight = true,
)

/** The palettes of the theme that is on now, as [Tw]. */
val SignalPalette: Palette get() = if (Look.isLight) SignalLight else SignalDark
val FinPalette: Palette get() = if (Look.isLight) FinLight else FinDark

/** Colours of `finance.css` and `movies.css` that go with [FinPalette]. */
class FinScale internal constructor(
    val strong: Color,
    val soft: Color,
    val seg: Color,
    val label: Color,
    val ring: Color,
    val dangerRaised: Color,
    val dangerText: Color,
    val dangerInk: Color,
    val hairline: Color,
    val grid: Color,
    val divider: Color,
    val dash: Color,
    val cursor: Color,
    val glass: Color,
    val tooltip: Color,
    /** Money that comes in stays green, whatever the accent is. */
    val income: Color,
)

val FinColorsDark = FinScale(
    strong = Color(0xFFF1F5F4),
    soft = Color(0xFFC9D1CF),
    seg = Color(0xFFB4BEBB),
    label = Color(0xFF9FB0AB),
    ring = Color(0xFF4A5552),
    dangerRaised = Color(0xFF3A2826),
    dangerText = Color(0xFFF2D4CF),
    dangerInk = Color(0xFF2A0C07),
    hairline = Color(0x14E6EBEA),
    grid = Color(0x12E6EBEA),
    divider = Color(0x0FE6EBEA),
    dash = Color(0x29E6EBEA),
    cursor = Color(0x59E6EBEA),
    glass = Color(0xEB161C1B),
    tooltip = Color(0xF0141A19),
    income = Color(0xFF00E3A4),
)

val FinColorsLight = FinScale(
    strong = Color(0xFF0B1210),
    soft = Color(0xFF33403C),
    seg = Color(0xFF465450),
    label = Color(0xFF4A5A55),
    ring = Color(0xFF8D9C97),
    dangerRaised = Color(0xFFF9DAD4),
    dangerText = Color(0xFF6D1C10),
    dangerInk = Color(0xFFFFFFFF),
    hairline = Color(0x1C12201C),
    grid = Color(0x1712201C),
    divider = Color(0x1412201C),
    dash = Color(0x3812201C),
    cursor = Color(0x6612201C),
    glass = Color(0xEBFFFFFF),
    tooltip = Color(0xF5FFFFFF),
    income = Color(0xFF007F5C),
)

val FinColors: FinScale get() = if (Look.isLight) FinColorsLight else FinColorsDark
