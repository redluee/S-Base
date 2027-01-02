package nl.sbase.lists.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.error
import java.time.LocalDate
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Origin
import nl.sbase.lists.ListsActions
import nl.sbase.lists.ListsIndex
import nl.sbase.lists.Status

/** Where something new goes. */
data class AddRequest(val listId: String, val groupId: String? = null, val status: String = Status.OPEN)

/** What is open on top of the page. */
@Stable
class ListsUi(list: String? = null) {
    var list by mutableStateOf(list)
    var item by mutableStateOf<String?>(null)
    var adding by mutableStateOf<AddRequest?>(null)
    /** What the sheet to add, or the one of a list, grows out of. */
    var origin by mutableStateOf<Origin?>(null)
    /** An id to edit that list, an empty text for a new one. */
    var sheet by mutableStateOf<String?>(null)
    var newKind by mutableStateOf<String?>(null)
    var groups by mutableStateOf<String?>(null)
    var searching by mutableStateOf(false)
    var reading by mutableStateOf<Reading?>(null)

    /** Where rows and tiles are in the window, by their id. */
    internal val places = HashMap<String, Rect>()
    internal var page = Rect.Zero
    internal val bursts = Bursts()
    private var opened = 0L

    /** Whether the list is open for long enough to show new rows coming in. */
    internal val isSettled get() = opened > 0 && SystemClock.uptimeMillis() - opened > SETTLE

    internal fun markOpened() {
        opened = SystemClock.uptimeMillis()
    }

    fun create(kind: String? = null, from: Origin? = null) {
        newKind = kind
        origin = from
        sheet = ""
    }

    fun add(request: AddRequest, from: Origin? = null) {
        origin = from
        adding = request
    }

    companion object {
        private const val SETTLE = 700

        val saver: Saver<ListsUi, Any> = listSaver(
            save = { listOf(it.list, it.item, it.searching.toString()) },
            restore = { saved -> ListsUi(saved[0]).apply { item = saved[1]; searching = saved[2] == "true" } },
        )
    }
}

/** The quotes that can be paged through, and where to begin. */
data class Reading(val ids: List<String>, val start: String)

/** What every part of the module needs. */
@Immutable
data class Here(val index: ListsIndex, val actions: ListsActions, val ui: ListsUi, val day: LocalDate, val busy: Set<String> = emptySet())

val LocalHere = compositionLocalOf<Here> { error("No lists provided") }

/** Today, also when the app stays open past midnight. */
@Composable
fun rememberToday(): LocalDate {
    val day by produceState(Dates.today()) {
        while (true) {
            delay(20_000)
            value = Dates.today()
        }
    }
    return day
}

/** Puts a text on the clipboard and tells whether that worked. */
@Composable
fun rememberCopy(): (String) -> Boolean {
    val context = LocalContext.current
    return remember(context) {
        { text: String -> runCatching { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text)) }.isSuccess }
    }
}

@Composable
fun rememberBrowse(): (String) -> Unit {
    val core = LocalCore.current
    val context = LocalContext.current
    return remember(core, context) { { url: String -> core.files.browse(context, url) } }
}
