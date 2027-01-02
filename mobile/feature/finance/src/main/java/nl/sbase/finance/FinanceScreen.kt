package nl.sbase.finance

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.error
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.X
import java.time.LocalDate
import kotlin.Unit
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Entrance
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.FinColors
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics

enum class FinanceTab(val key: String) {
    Overview("overview"), Activity("activity"), Subscriptions("subscriptions"), Accounts("accounts"), Settings("settings");

    companion object {
        fun of(key: String?): FinanceTab? = when (key) {
            "transactions" -> Activity
            "import" -> Settings
            else -> entries.firstOrNull { it.key == key }
        }
    }
}

@Stable
internal class Shared(period: MutableState<Period>, search: MutableState<Search?>, wiped: MutableState<Boolean>) {
    var period by period
    var search by search
    var wiped by wiped
}

/** Everything a tab needs. */
@Stable
internal class Scene(
    val data: FinanceData,
    val subscriptions: Subscriptions?,
    val book: Book?,
    val ledger: Ledger.State,
    val today: LocalDate,
    val hub: Hub,
    /** What the tabs share: the period goes along from the overview to the activity. */
    val shared: Shared,
    val go: (FinanceTab) -> Unit,
) {
    val earliest = earliestDate(data, today)
    private val accounts: Map<Long, Account> =
        book?.history?.tracks.orEmpty().associate { it.account.id to it.account } + data.accounts.associateBy { it.id }

    /** The name as it is now; a derived account only has a number. */
    fun nameOf(account: Account): String {
        val own = accounts[account.id] ?: account
        return if (!own.inferred) own.name
        else t(if (own.type == "savings") "finance.inferredSavings" else "finance.inferredOwnAccount", "number" to own.name)
    }

    fun nameOf(id: Long): String = accounts[id]?.let(::nameOf) ?: t("finance.activityScreen.unknownAccount")
}

/** The report of [period], made off the main thread. The old one stays until the new one is there. */
@Composable
internal fun Scene.rememberReport(period: Period): State<Report?> = produceState<Report?>(null, book, period, earliest, today) {
    val book = book ?: return@produceState
    value = withContext(Dispatchers.Default) { buildReport(book, period, earliest, today) }
}

internal val NAV_ROOM = 104.dp

@Composable
fun FinanceScreen(start: FinanceTab? = null, import: String? = null) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val hub = remember(core, core.session.owner) { Hub.of(core) }
    var tab by rememberSaveable { mutableStateOf(start ?: if (import != null) FinanceTab.Settings else FinanceTab.Overview) }
    var taken by rememberSaveable { mutableStateOf<String?>(null) }
    val data by rememberDoc(FinanceDocs.data)
    val subscriptions by rememberDoc(FinanceDocs.subscriptions)
    val ledger by hub.ledger.state.collectAsStateWithLifecycle()
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    var pulling by remember { mutableStateOf(false) }
    val today = Dates.today()
    val period = rememberSaveable(stateSaver = Period.Saver) { mutableStateOf(Period.initial(today)) }
    val search = rememberSaveable(stateSaver = searchSaver) { mutableStateOf<Search?>(null) }
    val wiped = rememberSaveable { mutableStateOf(false) }
    val shared = remember(period, search, wiped) { Shared(period, search, wiped) }
    val owner = LocalLifecycleOwner.current

    LaunchedEffect(import) {
        if (import != null && import != taken) {
            taken = import
            hub.importer.pick(Uri.parse(import))
        }
    }
    val imported = data.data?.observations
    LaunchedEffect(online, imported, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hub.importer.resume()
            hub.ledger.sync()
        }
    }
    DisposableEffect(notices) {
        notices.room = 88.dp
        onDispose { notices.room = 0.dp }
    }
    BackHandler(tab != FinanceTab.Overview) { tab = FinanceTab.Overview }

    fun refresh() {
        pulling = true
        scope.launch {
            core.store.refresh(FinanceDocs.subscriptions)
            val failure = core.store.refresh(FinanceDocs.data)
            if (failure == null) hub.ledger.sync(force = true)
            (failure ?: hub.ledger.state.value.error)?.let { notices.error(it.userMessage()) }
            pulling = false
        }
    }

    val title = when (tab) {
        FinanceTab.Overview -> "finance.shell.title"
        FinanceTab.Activity -> "finance.transactions"
        else -> "finance.${tab.key}"
    }
    SbScreen(
        t(title),
        actions = {
            val hasList = tab == FinanceTab.Activity && data.data?.accounts?.isNotEmpty() == true
            if (!hasList && !hasLargeText) Text(Days.full(today), Modifier.padding(horizontal = 4.dp), style = Say.note.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted, maxLines = 1)
            if (hasList && shared.search != null) RoundButton(Lucide.X, t("finance.search.close"), { shared.search = null })
            else if (hasList) RoundButton(Lucide.Search, t("finance.search.open"), { shared.search = Search() })
        },
        maxWidth = 1080.dp,
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            PullRefresh(pulling, ::refresh, Modifier.fillMaxSize()) {
                Loaded(data, ::refresh, skeleton = { FinanceSkeleton(Modifier.padding(horizontal = SIDE, vertical = TOP)) }) { value ->
                    val scene = remember(value, subscriptions.data, ledger, today, hub) {
                        Scene(value, subscriptions.data, ledger.book, ledger, today, hub, shared) { tab = it }
                    }
                    Tabs(tab, scene, PaddingValues(start = SIDE, end = SIDE, top = TOP, bottom = padding.calculateBottomPadding() + NAV_ROOM), ::refresh)
                }
            }
            ProgressLine(ledger.busy, Modifier.align(Alignment.TopCenter))
            NavPill(
                tab,
                {
                    if (it != tab) haptics.tick()
                    tab = it
                },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}

private val SIDE = 20.dp
private val TOP = 12.dp

/** The screen of a tab slides in from the side where its button is; the one before it is gone at once. */
@Composable
private fun Tabs(tab: FinanceTab, scene: Scene, padding: PaddingValues, onRetry: () -> Unit) {
    val holder = rememberSaveableStateHolder()
    val before = remember { mutableStateOf(tab) }
    val side = remember(tab) { (if (tab.ordinal >= before.value.ordinal) 1 else -1).also { before.value = tab } }
    key(tab) {
        Box(Modifier.fillMaxSize().arrive(Entrance.Screen.copy(x = Entrance.Screen.x * side))) {
            holder.SaveableStateProvider(tab) { Tab(tab, scene, padding, onRetry) }
        }
    }
}

@Composable
private fun Tab(tab: FinanceTab, scene: Scene, padding: PaddingValues, onRetry: () -> Unit) = when {
    tab == FinanceTab.Settings -> SettingsTab(scene, padding)
    scene.data.accounts.isEmpty() -> Empty(scene, padding)
    tab == FinanceTab.Subscriptions -> SubscriptionsTab(scene, padding)
    scene.book == null && scene.ledger.error != null && !scene.ledger.busy ->
        Column(Modifier.fillMaxSize().verticalScroll(remember { ScrollState(0) }).padding(padding)) { FailureState(scene.ledger.error, onRetry) }
    scene.book == null -> FinanceSkeleton(Modifier.padding(padding))
    tab == FinanceTab.Overview -> OverviewTab(scene, padding)
    tab == FinanceTab.Activity -> ActivityTab(scene, padding)
    else -> AccountsTab(scene, padding)
}

@Composable
private fun Empty(scene: Scene, padding: PaddingValues) {
    val isWiped = scene.shared.wiped
    Column(
        Modifier.fillMaxSize().verticalScroll(remember { ScrollState(0) }).padding(padding),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 340.dp).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Glyph(Shapes.thinRing, Sb.colors.line, Modifier.size(88.dp))
            Text(t(if (isWiped) "finance.empty.wipedTitle" else "finance.empty.title"), style = Num.figure, color = FinColors.strong, textAlign = TextAlign.Center)
            Text(t(if (isWiped) "finance.empty.wipedHelp" else "finance.empty.help"), style = Sb.type.text, color = Sb.colors.subtle, textAlign = TextAlign.Center)
            SbButton(t("finance.empty.action"), { scene.go(FinanceTab.Settings) })
        }
    }
}
