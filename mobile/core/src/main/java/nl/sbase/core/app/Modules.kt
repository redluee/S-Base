package nl.sbase.core.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.ChefHat
import com.composables.icons.lucide.CircleCheckBig
import com.composables.icons.lucide.Clapperboard
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Heart
import com.composables.icons.lucide.Images
import com.composables.icons.lucide.LayoutList
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.ReceiptEuro
import com.composables.icons.lucide.Wallet
import nl.sbase.core.net.Account
import nl.sbase.core.text.t

/** Mirrors `frontend/src/lib/modules.ts`. */
data class AppModule(
    val id: String,
    private val titleKey: String,
    private val subtitleKey: String,
    val permissions: List<String>,
    /** Identity colour: one hue per module at equal lightness. Never used for text. */
    val color: Color,
    val href: String,
    val icon: ImageVector,
    val external: Boolean = false,
) {
    val title get() = t(titleKey)
    val subtitle get() = t(subtitleKey)
    fun isOpenTo(account: Account) = permissions.any { it in account.modules }
}

object Modules {
    val all = listOf(
        AppModule("todo", "Get Shit Done", "todo.dashboardSubtitle", listOf("todo"), Color(0xFF00E3A4), "/todo", Lucide.CircleCheckBig),
        AppModule("finance", "finance.title", "finance.dashboardSubtitle", listOf("finance"), Color(0xFF1DCEF8), "/finance", Lucide.Wallet),
        AppModule("workout", "Workout Studio", "Kracht & conditie", listOf("workout"), Color(0xFFFEA06E), "/workouts", Lucide.Dumbbell),
        AppModule("lists", "Lijstjes", "lists.dashboardSubtitle", listOf("lists"), Color(0xFFD6BA14), "/lists", Lucide.LayoutList),
        AppModule("photos", "Momenten", "photos.dashboardSubtitle", listOf("photos"), Color(0xFFADC94A), "/photos", Lucide.Images),
        AppModule("movies", "Filmavond", "movies.dashboardSubtitle", listOf("movies"), Color(0xFFFE9B92), "/movies", Lucide.Clapperboard),
        AppModule("cashflow", "Cashflow", "Facturatie & financieel overzicht", listOf("cashflow"), Color(0xFF88BFFC), "/cashflow", Lucide.ReceiptEuro),
        AppModule("recipes", "Taste Tracker", "Recipes & Wines", listOf("recipes"), Color(0xFFF7A921), "/recipes", Lucide.ChefHat),
        AppModule("minor", "Minor Tracker", "Sprints & Log", listOf("minor"), Color(0xFFB3B1FF), "/minor", Lucide.GraduationCap),
        AppModule("minecraft", "Lobby Control", "Game servers", listOf("minecraft", "minecraft:monitor"), Color(0xFF85D269), "/games/minecraft", Lucide.Gamepad2),
        AppModule("resume", "CV Builder", "Resume & PDF", listOf("resume"), Color(0xFFFB8FDE), "/resume", nl.sbase.core.ui.MoreIcons.FileUser),
        AppModule("pulse", "Pulse", "Monitoring & beheer", listOf("pulse"), Color(0xFFC4C8CF), "/pulse", Lucide.Activity),
        AppModule("lyric_quotes", "Lyric Quotes", "Quotes", listOf("lyric_quotes"), Color(0xFFDA9EFE), "https://stevenheijn.nl/lyric_quotes/", Lucide.Music, true),
        AppModule("you", "You", "Persoonlijk", listOf("you"), Color(0xFFFE97B0), "https://stevenheijn.nl/you", Lucide.Heart, true),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The module that a route belongs to. */
    fun forPath(path: String) = path.substringBefore('?').let { at -> all.firstOrNull { !it.external && (at == it.href || at.startsWith(it.href + "/")) } }

    fun openTo(account: Account) = all.filter { it.isOpenTo(account) }
}
