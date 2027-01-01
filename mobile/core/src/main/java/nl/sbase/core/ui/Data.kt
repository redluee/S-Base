package nl.sbase.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import nl.sbase.core.app.Core
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.userMessage
import nl.sbase.core.store.Change
import nl.sbase.core.store.Doc
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t

/** A document on the screen: `val rows by rememberDoc(Docs.rows)`. Keeps itself up to date while it is visible. */
@Composable
fun <T : Any> rememberDoc(doc: Doc<T>): androidx.compose.runtime.State<DocState<T>> {
    val store = LocalCore.current.store
    return remember(store, doc.path) { store.watch(doc) }.collectAsStateWithLifecycle(DocState())
}

/** Same for a row that may still have a temporary id. */
@Composable
fun <T : Any> rememberDocById(id: Long, docFor: (Long) -> Doc<T>): androidx.compose.runtime.State<DocState<T>> {
    val store = LocalCore.current.store
    return remember(store, id) { store.watchById(id, docFor) }.collectAsStateWithLifecycle(DocState())
}

/** Does work that has to finish even when the user leaves the screen, and tells when it failed. */
@Stable
class Actions(private val core: Core, private val notices: Notices) {
    /** Saves changes on the phone, in this order, and sends them when possible. */
    fun submit(vararg changes: Change) {
        core.scope.launch { changes.forEach { core.store.submit(it) } }
    }

    /** Submits with an offer to undo: takes the change back when it was not sent yet, else submits [inverse]. */
    fun submitWithUndo(change: Change, text: String, inverse: (() -> Change)?) {
        core.scope.launch {
            val saved = core.store.submit(change)
            if (inverse != null) notices.undo(text) {
                if (!core.store.withdraw(saved.key)) core.store.submit(inverse())
            }
        }
    }

    /** For actions that need the live server. Shows the failure and gives null when it did not work. */
    fun live(onDone: () -> Unit = {}, block: suspend () -> Unit) {
        core.scope.launch {
            try {
                block()
            } catch (error: ApiException) {
                notices.error(if (error.isOffline) t("app.needsConnection") else error.userMessage())
            } finally {
                onDone()
            }
        }
    }

    fun refresh(vararg docs: Doc<*>) {
        for (doc in docs) core.scope.launch {
            core.store.refresh(doc)?.let { notices.error(it.userMessage()) }
        }
    }
}

@Composable
fun rememberActions(): Actions {
    val core = LocalCore.current
    val notices = LocalNotices.current
    return remember(core, notices) { Actions(core, notices) }
}
