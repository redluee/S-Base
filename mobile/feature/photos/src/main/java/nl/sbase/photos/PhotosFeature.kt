package nl.sbase.photos

import android.net.Uri
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.Feature
import nl.sbase.core.store.Doc
import nl.sbase.photos.event.EventScreen
import nl.sbase.photos.map.MapScreen
import nl.sbase.photos.more.DevicesScreen
import nl.sbase.photos.more.SearchScreen
import nl.sbase.photos.more.TrashScreen
import nl.sbase.photos.people.PeopleScreen
import nl.sbase.photos.people.PersonScreen
import nl.sbase.photos.timeline.PhotosScreen
import nl.sbase.photos.upload.PhotoUploads

class PhotosFeature : Feature {
    override val id = PHOTOS

    override fun NavGraphBuilder.screens(core: Core) {
        fun optional(name: String) = navArgument(name) {
            nullable = true
            defaultValue = null
        }
        fun NavBackStackEntry.text(name: String) = arguments?.getString(name)
        composable("/photos?zoom={zoom}&month={month}&upload={upload}", listOf(optional("zoom"), optional("month"), optional("upload"))) {
            PhotosScreen(it.text("zoom"), it.text("month"), it.text("upload") == "1")
        }
        composable("/photos/event/{id}") { EventScreen(it.text("id").orEmpty()) }
        composable("/photos/period?from={from}&to={to}", listOf(optional("from"), optional("to"))) { PeriodScreen(it.text("from").orEmpty(), it.text("to").orEmpty()) }
        composable("/photos/people") { PeopleScreen() }
        composable("/photos/people/{id}") { PersonScreen(it.text("id").orEmpty()) }
        composable("/photos/map") { MapScreen() }
        composable("/photos/map/without") { WithoutPlaceScreen() }
        composable("/photos/map/{id}") { PlaceScreen(it.text("id").orEmpty()) }
        composable("/photos/favorites") { FavoritesScreen() }
        composable("/photos/trash") { TrashScreen() }
        composable("/photos/search?q={q}", listOf(optional("q"))) { SearchScreen(it.text("q").orEmpty()) }
        composable("/photos/devices") { DevicesScreen() }
        // Uploads that were waiting when the app stopped.
        core.scope.launch { resume(core) }
    }

    override fun prefetch(): List<Doc<*>> = listOf(
        PhotoDocs.timeline(), PhotoDocs.flashbacks, PhotoDocs.months, PhotoDocs.years, PhotoDocs.people, PhotoDocs.places, PhotoDocs.assets(AssetQuery(favorite = true)),
    )

    private suspend fun resume(core: Core) {
        core.ready()
        val uploads = PhotoUploads.of(core)
        uploads.queue.ready()
        if (uploads.queue.items.value.any { it.state.isOpen }) uploads.start()
    }

    companion object {
        /**
         * Uploads what another app shared. The permission to read it ends with the activity that received it, so the files
         * are copied at once; show `/photos?upload=1` to let the user follow it. Gives how many could not be read.
         */
        suspend fun upload(core: Core, uris: List<Uri>, eventId: String? = null): Int = PhotoUploads.of(core).take(uris, eventId, shared = true)
    }
}
