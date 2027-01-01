package nl.sbase.recipes.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.MenuItem
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbMenu
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Segmented

enum class TasteTab { Recipes, Wines }

/** Recipes and wines next to each other. Both addresses of the web app open here, each on its own side. */
@Composable
fun TasteScreen(start: TasteTab, query: String = "", filter: String? = null) {
    val navigate = LocalNavigate.current
    var tab by rememberSaveable { mutableStateOf(start) }
    val calm = Sb.reducedMotion
    SbScreen(
        t("Taste tracker"),
        large = true,
        maxWidth = 1040.dp,
        fab = {
            if (tab == TasteTab.Recipes) SbFab(Lucide.Plus, t("New Recipe"), { navigate("/recipes/new") })
            else SbFab(Lucide.Plus, t("New Wine"), { navigate("/recipes/wines/new") })
        },
    ) { room ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Segmented(
                listOf(TasteTab.Recipes to t("Recipes"), TasteTab.Wines to t("Wines")), tab, { tab = it },
                Modifier.widthIn(max = 720.dp).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
            val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
            AnimatedContent(
                tab, Modifier.weight(1f),
                transitionSpec = { fadeIn(tween(if (calm) 0 else 180)) togetherWith fadeOut(tween(if (calm) 0 else 90)) },
                label = "taste",
            ) { shown ->
                saved.SaveableStateProvider(shown) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        val own = shown == start
                        when (shown) {
                            TasteTab.Recipes -> RecipeList(room, if (own) query else "", if (own) filter else null)
                            TasteTab.Wines -> WineList(room, if (own) query else "", if (own) filter else null)
                        }
                    }
                }
            }
        }
    }
}

/** How many there are, and the order, which is also the button to change it. Choosing the same order again turns it around. */
@Composable
fun <T> CountAndOrder(count: String, sort: T, descending: Boolean, options: List<Pair<T, String>>, modifier: Modifier = Modifier, onChange: (T, Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(count, Modifier.weight(1f).padding(start = 4.dp), style = Sb.type.small, color = Sb.colors.muted)
        Box {
            val arrow = if (descending) Lucide.ArrowDown else Lucide.ArrowUp
            SbButton(options.first { it.first == sort }.second, { open = true }, kind = ButtonKind.Ghost, icon = arrow, compact = true)
            SbMenu(
                open, { open = false },
                options.map { (option, text) ->
                    MenuItem(text, if (option == sort) arrow else null) { onChange(option, option == sort && !descending) }
                },
            )
        }
    }
}
