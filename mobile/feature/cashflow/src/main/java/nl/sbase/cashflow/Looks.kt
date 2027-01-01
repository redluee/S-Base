package nl.sbase.cashflow

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Armchair
import com.composables.icons.lucide.BadgePercent
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.Building2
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
import com.composables.icons.lucide.Megaphone
import com.composables.icons.lucide.Package
import com.composables.icons.lucide.PencilLine
import com.composables.icons.lucide.Percent
import com.composables.icons.lucide.ReceiptEuro
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Tag
import com.composables.icons.lucide.TrainFront
import com.composables.icons.lucide.Users

/** The colours of cashflow, see `hues.ts`. They are for icons, bars and marks, never for text. */
enum class Hue(val color: Color, private val strength: Float = 0.16f) {
    Green(Color(0xFF00E3A4)),
    Lime(Color(0xFFA8EB3C)),
    Yellow(Color(0xFFFFD84A)),
    Pink(Color(0xFFFF5FB0), 0.18f),
    Violet(Color(0xFFA07CFF), 0.2f),
    Cyan(Color(0xFF2ED3F0)),
    Sand(Color(0xFFD9CBB0)),
    Grey(Color(0xFFB4BEBB)),
    Danger(Color(0xFFFF8A7A), 0.18f);

    val tint get() = if (this == Grey) Color(0xFF1F2725) else color.copy(alpha = strength)
}

val INCOME = Color(0xFF00B884)
val BAND = Color(0xFF10231E)
val BAND_TRACK = Color(0xFF1C3630)
val BAND_NOTE = Color(0xFFA3BAB3)
val STRONG = Color(0xFFF1F5F4)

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
