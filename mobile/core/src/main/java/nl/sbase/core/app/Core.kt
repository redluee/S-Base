package nl.sbase.core.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavGraphBuilder
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import nl.sbase.core.net.Api
import nl.sbase.core.net.KeystoreSealer
import nl.sbase.core.net.Sealer
import nl.sbase.core.net.Session
import nl.sbase.core.store.Doc
import nl.sbase.core.store.DocFiles
import nl.sbase.core.store.LocalFile
import nl.sbase.core.store.Outbox
import nl.sbase.core.store.OutboxDb
import nl.sbase.core.store.Store
import nl.sbase.core.text.Lang
import nl.sbase.core.ui.Look

/** One module of the app. Routes are the paths of the web app, so a link from there opens the same thing here. */
interface Feature {
    /** An id of `Modules`. */
    val id: String

    /** Adds the screens. Every route starts with the href of the module. */
    fun NavGraphBuilder.screens(core: Core)

    /** What has to be on the phone to use the module without a connection. */
    fun prefetch(): List<Doc<*>> = emptyList()

    /** Documents that follow from the ones of [prefetch], such as the details of a list. Give only what [store] does not have yet. */
    suspend fun prefetchDetails(store: Store): List<Doc<*>> = emptyList()
}

/** Everything that lives as long as the process. */
class Core(
    val context: Context,
    sealer: Sealer = KeystoreSealer(),
    db: OutboxDb = Room.databaseBuilder(context, OutboxDb::class.java, "outbox.db").build(),
    val features: List<Feature> = emptyList(),
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val session = Session(context.getSharedPreferences("session", Context.MODE_PRIVATE), sealer)
    val api = Api(session)
    val online = Online(context)
    val store = Store(
        api,
        db.outbox(),
        DocFiles(File(context.filesDir, "docs")),
        File(context.filesDir, "uploads").apply { mkdirs() },
        scope,
    )
    private val outbox = Outbox(api, store)
    val sync = Sync(context, scope, store, outbox, session, online, ::neededDocs, ::neededDetails)
    val files = Files(this)
    private val opened = CompletableDeferred<Unit>()

    /** Background work found out that the user has to log in. */
    var onBlocked: () -> Unit = {}

    fun start() {
        Look.start(context)
        Lang.load(context)
        scope.launch {
            session.credentials.map { session.owner }.distinctUntilChanged().collect { owner ->
                store.open(owner)
                opened.complete(Unit)
                if (owner != null) sync.now()
            }
        }
        Look.follow(store, scope)
        sync.start()
        scope.launch(Dispatchers.IO) { files.sweep() }
    }

    /** Waits until the stored data of the user is available. */
    suspend fun ready() = opened.await()

    private fun openFeatures(): List<Feature> {
        val account = session.account ?: return emptyList()
        return features.filter { Modules.byId(it.id)?.isOpenTo(account) ?: true }
    }

    private fun neededDocs(): List<Doc<*>> = listOf(Look.document) + openFeatures().flatMap { it.prefetch() }

    private suspend fun neededDetails(): List<Doc<*>> = openFeatures().flatMap { it.prefetchDetails(store) }

    /** What an image loader needs for an address in the data: a local copy, or the full address. */
    fun media(url: String?): Any? = when {
        url.isNullOrBlank() -> null
        url.startsWith(LocalFile.PREFIX) -> File(store.uploads, url.removePrefix(LocalFile.PREFIX))
        url.startsWith("/") -> session.current.server?.let { it + url }
        else -> url
    }
}

interface HasCore {
    val core: Core
}

val Context.core: Core get() = (applicationContext as HasCore).core

abstract class CoreApplication : Application(), HasCore

val LocalCore = staticCompositionLocalOf<Core> { error("No Core provided") }
