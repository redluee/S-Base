package nl.sbase.app.widget

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import nl.sbase.core.app.Core
import nl.sbase.core.app.Modules
import nl.sbase.core.net.Account
import nl.sbase.core.store.Doc

/** What a widget shows. */
sealed interface Face<out T> {
    /** Nobody is logged in, the module is not theirs, or the app lock is on: nothing may be seen or done. */
    data object Closed : Face<Nothing>

    /** There is nothing on the phone yet. */
    data object Waiting : Face<Nothing>

    data class Open<T>(val board: T) : Face<T>
}

internal fun isClosed(account: Account?, locked: Boolean, module: String): Boolean =
    locked || account == null || Modules.byId(module)?.isOpenTo(account) != true

/** The face for every moment: null while [used] is false, and otherwise following the login, the lock, the day and the data. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun <D : Any, B> faces(
    core: Core,
    module: String,
    doc: Doc<D>,
    used: Flow<Boolean>,
    locked: Flow<Boolean>,
    day: Flow<LocalDate>,
    board: (D, LocalDate) -> B,
): Flow<Face<B>?> {
    // The owner is part of it, so another user gets their own data.
    val access = core.session.credentials.map { core.session.owner to it.account }
    return combine(used, locked, access) { on, isLocked, (owner, account) ->
        Triple(on, isClosed(account, isLocked, module), owner)
    }.distinctUntilChanged().flatMapLatest { (on, closed, _) ->
        when {
            !on -> flowOf(null)
            closed -> flowOf(Face.Closed)
            else -> flow<Face<B>?> {
                core.ready()
                // The store may still be at the user before this one.
                core.store.open(core.session.owner)
                emitAll(
                    combine(core.store.watch(doc), day) { state, today ->
                        state.data?.let { Face.Open(board(it, today)) } ?: Face.Waiting
                    },
                )
            }
        }
    }.distinctUntilChanged()
}
