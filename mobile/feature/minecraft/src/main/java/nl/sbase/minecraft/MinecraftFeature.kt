package nl.sbase.minecraft

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.minecraft.ui.FilesScreen
import nl.sbase.minecraft.ui.ImportScreen
import nl.sbase.minecraft.ui.MapScreen
import nl.sbase.minecraft.ui.NewServerScreen
import nl.sbase.minecraft.ui.NewTemplateScreen
import nl.sbase.minecraft.ui.PropertiesScreen
import nl.sbase.minecraft.ui.ServerScreen
import nl.sbase.minecraft.ui.ServersScreen
import nl.sbase.minecraft.ui.TemplatesScreen

class MinecraftFeature : Feature {
    override val id = MODULE

    override fun NavGraphBuilder.screens(core: Core) {
        composable(HOME) { ServersScreen() }
        composable("$HOME/new") { NewServerScreen() }
        composable("$HOME/import") { ImportScreen() }
        composable("$HOME/templates") { TemplatesScreen() }
        composable("$HOME/templates/new") { NewTemplateScreen() }
        composable("$HOME/{slug}") { ServerScreen(it.slug) }
        composable("$HOME/{slug}/properties") { PropertiesScreen(it.slug) }
        composable("$HOME/{slug}/files") { FilesScreen(it.slug) }
        composable("$HOME/{slug}/map") { MapScreen(it.slug) }
    }

    override fun prefetch(): List<Doc<*>> = listOf(MinecraftDocs.servers)
}

const val HOME = "/games/minecraft"

/** Only a real server id ends up in an address. */
private val NavBackStackEntry.slug get() = arguments?.getString("slug").orEmpty().let(::cleanTypedSlug)
