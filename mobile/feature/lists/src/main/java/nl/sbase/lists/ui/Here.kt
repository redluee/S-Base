package nl.sbase.lists.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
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
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LocalNotices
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
    /** An id to edit that list, an empty text for a new one. */
    var sheet by mutableStateOf<String?>(null)
    var newKind by mutableStateOf<String?>(null)
    var groups by mutableStateOf<String?>(null)
    var searching by mutableStateOf(false)
    var reading by mutableStateOf<Reading?>(null)

    fun create(kind: String? = null) {
        newKind = kind
        sheet = ""
    }

    companion object {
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

/** Copies a text; Android shows that by itself from version 13. */
@Composable
fun rememberCopy(): (String) -> Unit {
    val context = LocalContext.current
    val notices = LocalNotices.current
    return remember(context, notices) {
        { text: String ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) notices.say(t("common.copy.copied"))
        }
    }
}

@Composable
fun rememberBrowse(): (String) -> Unit {
    val core = LocalCore.current
    val context = LocalContext.current
    return remember(core, context) { { url: String -> core.files.browse(context, url) } }
}
