package nl.sbase.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.composables.icons.lucide.CloudOff
import com.composables.icons.lucide.Lucide
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.Doc
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t

/** Whether the phone has a connection, for screens that control something on the live server. */
@Composable
fun rememberOnline(): Boolean {
    val online by LocalCore.current.online.isOnline.collectAsStateWithLifecycle()
    return online
}

/** Asks for [docs] again every [everyMs] while the screen is visible and there is a connection. */
@Composable
fun Poll(everyMs: Long, vararg docs: Doc<*>) {
    val store = LocalCore.current.store
    val online = rememberOnline()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(docs.joinToString { it.path }, everyMs, online) {
        if (online) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(everyMs)
                coroutineScope { docs.map { async { store.refresh(it) } }.awaitAll() }
            }
        }
    }
}

/** Only without a connection: how old the state on the screen is, and [why] the buttons do nothing. */
@Composable
fun LastKnown(state: DocState<*>, why: String, modifier: Modifier = Modifier) {
    if (rememberOnline() && state.error?.isOffline != true) return
    Inset(modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.CloudOff, null, Modifier.size(20.dp), tint = Sb.colors.warning)
            Column {
                state.fetchedAt?.takeIf { it > 0 }?.let { Text(t("app.lastKnown", "time" to momentText(Instant.ofEpochMilli(it))), style = Sb.type.label) }
                Text(why, style = Sb.type.small, color = Sb.colors.muted)
            }
        }
    }
}

/** "14:05" today, "3 jan 14:05" on another day. */
fun momentText(moment: Instant): String {
    val day = moment.atZone(Dates.zone).toLocalDate()
    return if (day == Dates.today()) Dates.time(moment) else Dates.short(day) + " " + Dates.time(moment)
}
