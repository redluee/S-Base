package nl.sbase.finance

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.composables.icons.lucide.ChartLine
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Upload
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.FailureState
import nl.sbase.core.ui.ListSkeleton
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

/** Everything a tab needs. */
@Stable
internal class Scene(
    val data: FinanceData,
    val subscriptions: Subscriptions?,
    val book: Book?,
    val ledger: Ledger.State,
    val today: LocalDate,
    val hub: Hub,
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

internal val NAV_ROOM = 84.dp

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
        notices.room = NAV_ROOM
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

    SbScreen(t("finance.shell.title"), large = true, maxWidth = 1080.dp) { padding ->
        Box(Modifier.fillMaxSize()) {
            PullRefresh(pulling, ::refresh, Modifier.fillMaxSize()) {
                Loaded(data, ::refresh, skeleton = { ListSkeleton(5, 96.dp) }) { value ->
                    val scene = remember(value, subscriptions.data, ledger, today, hub) {
                        Scene(value, subscriptions.data, ledger.book, ledger, today, hub) { tab = it }
                    }
                    Tabs(tab, scene, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + NAV_ROOM), ::refresh)
                }
            }
            NavPill(
                tab,
                {
                    if (it != tab) haptics.tick()
                    tab = it
                },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp, start = 12.dp, end = 12.dp),
            )
        }
    }
}

@Composable
private fun Tabs(tab: FinanceTab, scene: Scene, padding: PaddingValues, onRetry: () -> Unit) {
    val holder = rememberSaveableStateHolder()
    val calm = Sb.reducedMotion
    AnimatedContent(
        tab, Modifier.fillMaxSize(), label = "tab",
        transitionSpec = {
            val side = if (targetState.ordinal > initialState.ordinal) 1 else -1
            if (calm) fadeIn() togetherWith fadeOut()
            else (slideInHorizontally { side * it / 6 } + fadeIn()) togetherWith (slideOutHorizontally { -side * it / 6 } + fadeOut())
        },
    ) { shown ->
        holder.SaveableStateProvider(shown) {
            val isEmpty = scene.data.accounts.isEmpty()
            when {
                shown == FinanceTab.Settings -> SettingsTab(scene, padding)
                isEmpty -> Empty(scene, padding)
                shown == FinanceTab.Subscriptions -> SubscriptionsTab(scene, padding)
                scene.book == null && scene.ledger.error != null && !scene.ledger.busy ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) { FailureState(scene.ledger.error, onRetry) }
                scene.book == null -> ListSkeleton(6, 88.dp)
                shown == FinanceTab.Overview -> OverviewTab(scene, padding)
                shown == FinanceTab.Activity -> ActivityTab(scene, padding)
                else -> AccountsTab(scene, padding)
            }
        }
    }
}

@Composable
private fun Empty(scene: Scene, padding: PaddingValues) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
        EmptyState(t("finance.empty.title"), text = t("finance.empty.help"), icon = Lucide.ChartLine) {
            SbButton(t("finance.empty.action"), { scene.go(FinanceTab.Settings) }, kind = ButtonKind.Primary, icon = Lucide.Upload)
        }
    }
}
