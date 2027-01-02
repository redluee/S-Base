package nl.sbase.core.app

import androidx.compose.ui.graphics.Color
import nl.sbase.core.ui.Look
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.ChefHat
import com.composables.icons.lucide.CircleCheckBig
import com.composables.icons.lucide.Clapperboard
import nl.sbase.core.ui.icons.Dumbbell
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.GraduationCap
import nl.sbase.core.ui.icons.Heart
import nl.sbase.core.ui.icons.Images
import com.composables.icons.lucide.LayoutList
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import nl.sbase.core.ui.icons.ReceiptEuro
import com.composables.icons.lucide.Wallet
import nl.sbase.core.net.Account
import nl.sbase.core.text.t

/** Mirrors `frontend/src/lib/modules.ts`. */
data class AppModule(
    val id: String,
    private val titleKey: String,
    private val subtitleKey: String,
    val permissions: List<String>,
    /** The standard identity colour: one hue per module at equal lightness. Draw with [color], which the user can change. */
    val identity: String,
    val href: String,
    val icon: ImageVector,
    val external: Boolean = false,
) {
    /** What stands for the module in charts and lines, readable in the theme that is on. */
    val color: Color get() = Look.identity(id)
    val title get() = t(titleKey)
    val subtitle get() = t(subtitleKey)
    fun isOpenTo(account: Account) = permissions.any { it in account.modules }
}

object Modules {
    val all = listOf(
        AppModule("todo", "Get Shit Done", "todo.dashboardSubtitle", listOf("todo"), "#00e3a4", "/todo", Lucide.CircleCheckBig),
        AppModule("finance", "finance.title", "finance.dashboardSubtitle", listOf("finance"), "#1dcef8", "/finance", Lucide.Wallet),
        AppModule("workout", "Workout Studio", "Kracht & conditie", listOf("workout"), "#fea06e", "/workouts", Lucide.Dumbbell),
        AppModule("lists", "Lijstjes", "lists.dashboardSubtitle", listOf("lists"), "#d6ba14", "/lists", Lucide.LayoutList),
        AppModule("photos", "Momenten", "photos.dashboardSubtitle", listOf("photos"), "#adc94a", "/photos", Lucide.Images),
        AppModule("movies", "Filmavond", "movies.dashboardSubtitle", listOf("movies"), "#fe9b92", "/movies", Lucide.Clapperboard),
        AppModule("cashflow", "Cashflow", "Facturatie & financieel overzicht", listOf("cashflow"), "#88bffc", "/cashflow", Lucide.ReceiptEuro),
        AppModule("recipes", "Taste Tracker", "Recipes & Wines", listOf("recipes"), "#f7a921", "/recipes", Lucide.ChefHat),
        AppModule("minor", "Minor Tracker", "Sprints & Log", listOf("minor"), "#b3b1ff", "/minor", Lucide.GraduationCap),
        AppModule("minecraft", "Lobby Control", "Game servers", listOf("minecraft", "minecraft:monitor"), "#85d269", "/games/minecraft", Lucide.Gamepad2),
        AppModule("resume", "CV Builder", "Resume & PDF", listOf("resume"), "#fb8fde", "/resume", nl.sbase.core.ui.MoreIcons.FileUser),
        AppModule("pulse", "Pulse", "Monitoring & beheer", listOf("pulse"), "#c4c8cf", "/pulse", Lucide.Activity),
        AppModule("lyric_quotes", "Lyric Quotes", "Quotes", listOf("lyric_quotes"), "#da9efe", "https://stevenheijn.nl/lyric_quotes/", Lucide.Music, true),
        AppModule("you", "You", "Persoonlijk", listOf("you"), "#fe97b0", "https://stevenheijn.nl/you", Lucide.Heart, true),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The module that a route belongs to. */
    fun forPath(path: String) = path.substringBefore('?').let { at -> all.firstOrNull { !it.external && (at == it.href || at.startsWith(it.href + "/")) } }

    fun openTo(account: Account) = all.filter { it.isOpenTo(account) }
}
