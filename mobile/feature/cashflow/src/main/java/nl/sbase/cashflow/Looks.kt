package nl.sbase.cashflow

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Armchair
import com.composables.icons.lucide.BadgePercent
import com.composables.icons.lucide.Briefcase
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.FinDark
import nl.sbase.core.ui.FinPalette
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.icons.Building2
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.CircleCheckBig
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Laptop
import com.composables.icons.lucide.LayoutDashboard
import com.composables.icons.lucide.Lucide
import nl.sbase.core.ui.icons.Megaphone
import com.composables.icons.lucide.Package
import nl.sbase.core.ui.icons.PencilLine
import com.composables.icons.lucide.Percent
import nl.sbase.core.ui.icons.ReceiptEuro
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Tag
import com.composables.icons.lucide.TrainFront
import com.composables.icons.lucide.Users

/** The colours of cashflow, see `hues.ts`. They are for icons, bars and marks, never for text. */
enum class Hue(private val dark: Long, private val light: Long, private val strength: Float = 0.16f) {
    Green(0xFF00E3A4, 0xFF007F5C),
    Lime(0xFFA8EB3C, 0xFF507B00),
    Yellow(0xFFFFD84A, 0xFF8E6A00),
    Pink(0xFFFF5FB0, 0xFFCB2B80, 0.18f),
    Violet(0xFFA07CFF, 0xFF7449E6, 0.2f),
    Cyan(0xFF2ED3F0, 0xFF007A92),
    Sand(0xFFD9CBB0, 0xFF75581D),
    Grey(0xFFB4BEBB, 0xFF465450),
    Danger(0xFFFF8A7A, 0xFFAE2F1C, 0.18f);

    val color get() = Color(if (FinPalette.isLight) light else dark)
    val tint get() = if (this == Grey) FinPalette.raised else color.copy(alpha = strength)

    /** What is drawn on the colour itself. */
    val ink get() = if (FinPalette.isLight) Color.White else Color(0xFF04231A)
}

/** The green of money that came in, a step deeper for bars. */
val INCOME get() = if (FinPalette.isLight) Color(0xFF006649) else Color(0xFF00B884)

/** The band with the figures wears a tint of the accent. The standard dark one has the values of the design. */
private val isStandard @Composable get() = !Sb.colors.isLight && Sb.colors.accent == FinDark.accent
val BAND @Composable get() = if (isStandard) Color(0xFF10231E) else lerp(Sb.colors.surface, Sb.colors.accent, 0.09f)
val BAND_NOTE @Composable get() = if (isStandard) Color(0xFFA3BAB3) else lerp(FinColors.soft, Sb.colors.accent, 0.14f)

data class Look(val icon: ImageVector, val hue: Hue)

object Looks {
    val overview = Look(Lucide.LayoutDashboard, Hue.Lime)
    val invoices = Look(Lucide.FileText, Hue.Green)
    val expenses = Look(Lucide.ReceiptEuro, Hue.Violet)
    val clients = Look(Lucide.Users, Hue.Pink)
    val projects = Look(Lucide.FolderOpen, Hue.Cyan)
    val business = Look(Lucide.Building2, Hue.Sand)
    val kor = Look(Lucide.BadgePercent, Hue.Lime)

    fun status(status: String) = when (status) {
        Status.DRAFT -> Look(Lucide.PencilLine, Hue.Cyan)
        Status.OVERDUE -> Look(Lucide.CircleAlert, Hue.Danger)
        Status.PAID -> Look(Lucide.CircleCheckBig, Hue.Green)
        else -> Look(Lucide.Hourglass, Hue.Yellow)
    }

    fun line(type: String) = when (type) {
        LineType.HOURS -> Look(Lucide.Clock, Hue.Violet)
        LineType.SERVICE -> Look(Lucide.Briefcase, Hue.Cyan)
        LineType.TRAVEL -> Look(Lucide.Car, Hue.Lime)
        else -> Look(Lucide.Percent, Hue.Pink)
    }
}

val CATEGORIES = listOf(
    "Software & Abonnementen", "Hardware & Apparatuur", "Kantoor & Werkplek", "Reiskosten", "Marketing & Verkoop",
    "Administratie & Verzekeringen", DEFAULT_CATEGORY,
)

private val CATEGORY_LOOKS = CATEGORIES.zip(
    listOf(
        Look(Lucide.AppWindow, Hue.Violet), Look(Lucide.Laptop, Hue.Cyan), Look(Lucide.Armchair, Hue.Yellow),
        Look(Lucide.TrainFront, Hue.Lime), Look(Lucide.Megaphone, Hue.Pink), Look(Lucide.ShieldCheck, Hue.Sand),
        Look(Lucide.Package, Hue.Grey),
    ),
).toMap()
private val OWN_HUES = listOf(Hue.Pink, Hue.Yellow, Hue.Violet, Hue.Cyan, Hue.Lime, Hue.Sand)

/** The look of every category in use. One of the user's own gets a colour that none of the others has, while there are any. */
fun categoryLooks(categories: Collection<String>): (String) -> Look {
    val taken = categories.mapNotNull { CATEGORY_LOOKS[it]?.hue }.toSet()
    val hues = OWN_HUES.filterNot { it in taken }.ifEmpty { OWN_HUES }
    val own = categories.filterNot { it in CATEGORY_LOOKS }.sorted()
    return { category -> CATEGORY_LOOKS[category] ?: Look(Lucide.Tag, hues[maxOf(own.indexOf(category), 0) % hues.size]) }
}

private val CLIENT_HUES = listOf(Hue.Pink, Hue.Cyan, Hue.Yellow, Hue.Violet, Hue.Lime, Hue.Sand)

/** A client keeps its colour, wherever it is in the list. */
fun clientHue(id: Long) = CLIENT_HUES[Math.floorMod(id, CLIENT_HUES.size.toLong()).toInt()]

private val SMALL_WORDS = setOf("de", "het", "een", "en", "van")

/** "BK" for "Bakkerij De Korenbloem": the first letters of the first and the last word that count. */
fun initials(name: String): String {
    val words = name.split(Regex("""[^\p{L}\p{N}]+""")).filter(String::isNotEmpty)
    val telling = words.filter { (it[0].isUpperCase() || it[0].isDigit()) && it.lowercase() !in SMALL_WORDS }.ifEmpty { words }
    val first = telling.firstOrNull()?.take(1) ?: "?"
    return (first + (if (telling.size > 1) telling.last().take(1) else "")).uppercase()
}
