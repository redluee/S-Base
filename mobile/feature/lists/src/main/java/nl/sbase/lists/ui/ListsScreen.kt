package nl.sbase.lists.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalBack
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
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
        SbScreen(t("lists.title"), large = true) { Loaded(doc, { refresh.refresh(ListsDocs.snapshot) }) {} }
        return
    }
    val index = remember(data) { ListsIndex(data) }
    val here = remember(index, actions, ui, day, busy) { Here(index, actions, ui, day, busy) }
    CompositionLocalProvider(LocalHere provides here) {
        Box(Modifier.fillMaxSize().background(Sb.colors.background)) {
            Pages(list)
            Overlays(share)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Pages(direct: String?) {
    val here = LocalHere.current
    val ui = here.ui
    val leave = LocalBack.current
    val calm = Sb.reducedMotion
    val grid = rememberLazyStaggeredGridState()
    val kept = rememberSaveableStateHolder()
    // A list that was opened from elsewhere goes back to there.
    val close = { if (direct != null && ui.list == direct && leave != null) leave() else ui.list = null }
    // A list that is gone, here or on another device, closes its page.
    val open = ui.list?.takeIf { here.index.list(it) != null }
    var last by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(open) { if (open != null) last = open else if (ui.list == last) ui.list = null }
    BackHandler(open != null && !(direct != null && open == direct), close)
    SharedTransitionLayout {
        AnimatedContent(
            open, Modifier.fillMaxSize(), label = "list",
            transitionSpec = {
                if (calm) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(200)) togetherWith fadeOut(tween(200))
            },
        ) { id ->
            val scope = this
            val grows: @Composable (String) -> Modifier = { key ->
                if (calm) Modifier
                else Modifier.sharedBounds(
                    rememberSharedContentState(key), scope,
                    clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(Sb.colors.cardRadius)),
                )
            }
            if (id == null) ListsWall(grid, grows)
            else {
                // The last version stays on screen while the page of a removed list fades out.
                var shown by remember { mutableStateOf<SList?>(null) }
                val list = here.index.list(id) ?: shown
                LaunchedEffect(list) { shown = list }
                if (list != null) Box(grows(id).fillMaxSize()) { kept.SaveableStateProvider(id) { ListPage(list, close) } }
            }
        }
    }
}

@Composable
private fun Overlays(shared: String?) {
    val here = LocalHere.current
    val ui = here.ui
    val calm = Sb.reducedMotion
    var share by rememberSaveable { mutableStateOf(shared?.takeIf { it.isNotBlank() }) }
    val notices = LocalNotices.current
    val addShared = { list: SList ->
        val inputs = parseShared(list, share.orEmpty())
        share = null
        if (inputs.isEmpty()) notices.say(t("lists.app.share.empty"))
        else {
            here.actions.createItems(list.id, inputs)
            notices.say(t("lists.app.share.added", "name" to list.name))
            ui.list = list.id
        }
    }

    AnimatedVisibility(
        ui.searching, enter = if (calm) EnterTransition.None else fadeIn() + slideInVertically { it / 12 },
        exit = if (calm) ExitTransition.None else fadeOut() + slideOutVertically { it / 12 },
    ) { SearchPage { ui.searching = false } }
    var reading by remember { mutableStateOf<Reading?>(null) }
    LaunchedEffect(ui.reading) { ui.reading?.let { reading = it } }
    AnimatedVisibility(
        ui.reading != null, enter = if (calm) EnterTransition.None else fadeIn() + scaleIn(initialScale = 0.94f),
        exit = if (calm) ExitTransition.None else fadeOut() + scaleOut(targetScale = 0.94f),
    ) { (ui.reading ?: reading)?.let { QuoteReader(it, { ui.reading = null }) { id -> ui.item = id } } }

    share?.let { text -> ShareSheet(text, { share = null }, { ui.create() }, addShared) }
    ui.item?.let { ItemSheet(it) { ui.item = null } }
    ui.adding?.let { QuickAddSheet(it) { ui.adding = null } }
    ui.groups?.let { GroupsSheet(it) { ui.groups = null } }
    ui.sheet?.let { id ->
        ListSheet(id.ifEmpty { null }, ui.newKind, { ui.sheet = null }) { made -> if (share != null) addShared(made) else ui.list = made.id }
    }
}
