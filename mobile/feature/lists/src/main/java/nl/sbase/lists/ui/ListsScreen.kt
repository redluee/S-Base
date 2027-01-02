package nl.sbase.lists.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.doc
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.lists.ListsActions
import nl.sbase.lists.ListsDocs
import nl.sbase.lists.ListsIndex
import nl.sbase.lists.SList
import nl.sbase.lists.parseShared

/** The wall with lists and the page of the one that is open, which grows out of its tile. */
@Composable
fun ListsScreen(list: String? = null, share: String? = null) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val refresh = rememberActions()
    val doc by rememberDoc(ListsDocs.snapshot)
    val actions = remember(core, notices) { ListsActions(core, notices) }
    val ui = rememberSaveable(saver = ListsUi.saver) { ListsUi(list) }
    val asked by actions.busy.collectAsStateWithLifecycle()
    val pending by core.store.pending.collectAsStateWithLifecycle()
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    val busy = remember(asked, pending, online) {
        if (!online) asked
        else asked + pending.filter { it.change.module == ListsDocs.MODULE && it.change.kind.endsWith(".preview") }.map { it.change.path.split('/')[3] }
    }
    val day = rememberToday()
    val data = doc.data
    if (data == null) {
        SbScreen(t("lists.title")) {
            Loaded(
                doc, { refresh.refresh(ListsDocs.snapshot) },
                skeleton = { Text(t("lists.loading"), Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 32.dp), style = Sb.type.text, color = Sb.colors.muted) },
            ) {}
        }
        return
    }
    val index = remember(data) { ListsIndex(data) }
    val here = remember(index, actions, ui, day, busy) { Here(index, actions, ui, day, busy) }
    CompositionLocalProvider(LocalHere provides here) { Everything(list, share) }
}

@Composable
private fun Everything(direct: String?, shared: String?) {
    val here = LocalHere.current
    val ui = here.ui
    val leave = LocalBack.current
    val work = rememberCoroutineScope()
    val calm = Sb.reducedMotion
    val card = remember(ui.item) { CardMotion(work, calm) }
    val corner = remember { arrayOf(Offset.Zero) }
    val open = ui.list?.takeIf { here.index.list(it) != null }
    val page = rememberPageMotion(open)
    var share by rememberSaveable { mutableStateOf(shared?.takeIf { it.isNotBlank() }) }
    val lists = here.index.lists
    val fits = ui.searching || ui.reading != null || ui.item != null
    // A list that was opened from elsewhere goes back to there.
    BackHandler(open != null && !fits) { if (direct != null && open == direct && leave != null) leave() else ui.list = null }
    // A list that is gone, here or on another device, closes its page.
    LaunchedEffect(open, lists.size) { if (open == null && page.shown == ui.list) ui.list = null }

    Box(Modifier.fillMaxSize().background(Sb.colors.background).onGloballyPositioned { corner[0] = it.positionInWindow() }) {
        SbScreen(
            t("lists.title"),
            Modifier.graphicsLayer {
                val blur = if (ui.item == null) 0f else 20.dp.toPx() * card.veil
                renderEffect = if (blur > 0.5f) BlurEffect(blur, blur) else null
            }.then(if (fits) Modifier.clearAndSetSemantics { } else Modifier),
            actions = {
                if (page.shown == null && lists.isNotEmpty()) SbIconButton(Lucide.Search, t("lists.search.title"), { ui.searching = true }, tint = Sb.colors.muted, size = 44.dp, iconSize = 20.dp)
            },
            maxWidth = 4_000.dp,
        ) {
            Box(if (page.shown != null) Modifier.clearAndSetSemantics { } else Modifier) { ListsWall() }
            ListHost(page)
        }
        BurstLayer(ui.bursts) { corner[0] }
        if (ui.searching) SearchPage { ui.searching = false }
        ui.reading?.let { QuoteReader(it, { ui.reading = null }) { id -> ui.item = id } }
        ui.item?.let { id -> key(id) { OpenItem(id, card, { corner[0] }) { if (ui.item == id) ui.item = null } } }
    }
    Sheets(share) { share = it }
}

@Composable
private fun Sheets(share: String?, onShare: (String?) -> Unit) {
    val here = LocalHere.current
    val ui = here.ui
    val notices = LocalNotices.current
    val addShared = { list: SList ->
        val inputs = parseShared(list, share.orEmpty())
        onShare(null)
        if (inputs.isEmpty()) notices.say(t("lists.app.share.empty"))
        else {
            here.actions.createItems(list.id, inputs)
            notices.say(t("lists.app.share.added", "name" to list.name))
            ui.list = list.id
        }
    }
    share?.let { text -> ShareSheet(text, { onShare(null) }, { ui.create() }, addShared) }
    ui.adding?.let { QuickAddSheet(it, ui.origin) { ui.adding = null } }
    ui.groups?.let { GroupsSheet(it) { ui.groups = null } }
    ui.sheet?.let { id ->
        ListSheet(id.ifEmpty { null }, ui.newKind, ui.origin.takeIf { id.isEmpty() }, { ui.sheet = null }) { made -> if (share != null) addShared(made) else ui.list = made.id }
    }
}
