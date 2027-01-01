package nl.sbase.momenten.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sbase.momenten.R
import nl.sbase.momenten.backup.manualText
import nl.sbase.momenten.data.MediaAccess
import java.text.NumberFormat
import java.util.Locale

data class HomeActions(
    val backupNow: () -> Unit = {},
    val stop: () -> Unit = {},
    val folders: () -> Unit = {},
    val pair: () -> Unit = {},
    val permissions: () -> Unit = {},
    val retryFailed: () -> Unit = {},
    val battery: () -> Unit = {},
    val openWeb: () -> Unit = {},
    val pick: () -> Unit = {},
    val clearUpload: () -> Unit = {},
    val retryUpload: () -> Unit = {},
    val useMobile: () -> Unit = {},
)

private val dutch = Locale.forLanguageTag("nl-NL")

fun number(value: Int): String = NumberFormat.getIntegerInstance(dutch).format(value)

@Composable
fun HomeScreen(state: UiState, actions: HomeActions, modifier: Modifier = Modifier) {
    Page(stringResource(R.string.tab_backup), modifier, header = { Brand("S-Base", 52.dp) }) {
        Hero(state, actions)
        BigButton(stringResource(R.string.pick_button), actions.pick, colors = tonalColors())
        if (state.manual.total > 0) ManualCard(state, actions)
        Notices(state, actions)
        if (state.latest.isNotEmpty()) Latest(state.latest)
        Folders(state, actions.folders)
        BigButton(stringResource(R.string.open_web), actions.openWeb, colors = tonalColors())
    }
}

@Composable
private fun Hero(state: UiState, actions: HomeActions) {
    val headline = headline(state)
    val colors = MaterialTheme.colorScheme
    Card(color = colors.primaryContainer, padding = PaddingValues(24.dp), shape = RoundedCornerShape(32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Surface(
                Modifier.size(76.dp),
                shape = RoundedCornerShape(28.dp, 28.dp, 28.dp, 8.dp),
                color = colors.primary,
                contentColor = colors.onPrimary,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(heroIcon(headline), null, Modifier.size(40.dp))
                }
            }
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    stringResource(title(headline)),
                    Modifier.semantics { heading() },
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(subtitle(headline, state), Modifier.padding(top = 4.dp), fontSize = 15.sp, lineHeight = 21.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        ProgressBar(state, headline)
        if (!state.progress?.uri.isNullOrEmpty()) CurrentFile(state)
        Spacer(Modifier.height(20.dp))
        val (label, action) = when (headline) {
            Headline.RUNNING -> R.string.action_stop to actions.stop
            Headline.REPAIR -> R.string.action_repair to actions.pair
            Headline.NO_ACCESS -> R.string.action_allow to actions.permissions
            Headline.NO_FOLDER -> R.string.action_choose_folders to actions.folders
            Headline.SAFE -> R.string.action_check to actions.backupNow
            else -> R.string.action_backup to actions.backupNow
        }
        BigButton(stringResource(label), action)
    }
}

@Composable
private fun ProgressBar(state: UiState, headline: Headline) {
    val colors = MaterialTheme.colorScheme
    val progress = state.progress
    val total = state.counts.safe + state.counts.pending + state.counts.failed
    val value = when {
        progress != null && progress.total > 0 -> {
            val part = if (progress.size > 0) progress.sent.toFloat() / progress.size else 0f
            (progress.done + part) / progress.total
        }
        total > 0 -> state.counts.safe.toFloat() / total
        headline == Headline.SAFE -> 1f
        else -> 0f
    }
    LinearProgressIndicator(
        progress = { value.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(12.dp),
        color = colors.primary,
        trackColor = colors.onPrimary,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
private fun CurrentFile(state: UiState) {
    val progress = state.progress ?: return
    Row(
        Modifier.padding(top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Thumbnail(progress.uri, null, RoundedCornerShape(16.dp), Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Text(progress.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.Medium)
            if (progress.size > 0) {
                Text(stringResource(R.string.percent, (progress.sent * 100 / progress.size).toInt()), fontSize = 14.sp)
            }
        }
    }
}

private fun heroIcon(headline: Headline) = when (headline) {
    Headline.SAFE -> Icons.cloudDone
    Headline.RUNNING, Headline.PENDING -> Icons.cloudUp
    Headline.WAITING_WIFI, Headline.WAITING_CHARGER, Headline.WAITING_POWER_SAVE, Headline.OFFLINE,
    Headline.NO_FOLDER -> Icons.cloudPause
    else -> Icons.cloudAlert
}

private fun title(headline: Headline) = when (headline) {
    Headline.REPAIR -> R.string.status_repair
    Headline.NO_ACCESS -> R.string.status_no_access
    Headline.NO_FOLDER -> R.string.status_no_folder
    Headline.RUNNING -> R.string.status_running
    Headline.OFFLINE -> R.string.status_offline
    Headline.WAITING_WIFI -> R.string.status_wifi
    Headline.WAITING_CHARGER -> R.string.status_charger
    Headline.WAITING_POWER_SAVE -> R.string.status_power_save
    Headline.ACCESS_LOGIN -> R.string.status_access_login
    Headline.INSECURE -> R.string.status_insecure
    Headline.STORAGE_FULL -> R.string.status_storage_full
    Headline.STORAGE_UNAVAILABLE -> R.string.status_storage_unavailable
    Headline.UNREACHABLE -> R.string.status_unreachable
    Headline.FAILED -> R.string.status_failed
    Headline.PENDING -> R.string.status_pending
    Headline.SAFE -> R.string.status_safe
}

@Composable
private fun subtitle(headline: Headline, state: UiState): String = when (headline) {
    Headline.REPAIR -> stringResource(R.string.problem_auth)
    Headline.NO_ACCESS -> stringResource(R.string.detail_no_access)
    Headline.NO_FOLDER -> stringResource(R.string.detail_no_folder)
    Headline.RUNNING -> state.progress?.let {
        stringResource(R.string.detail_running, number(it.done), number(it.total))
    }.orEmpty()
    Headline.SAFE -> pluralStringResource(R.plurals.safe, state.counts.safe, number(state.counts.safe)) +
        lastBackup(state.settings.lastBackupAt)
    Headline.ACCESS_LOGIN -> stringResource(R.string.problem_access)
    Headline.INSECURE -> stringResource(R.string.pair_error_insecure)
    Headline.STORAGE_FULL -> stringResource(R.string.problem_storage_full)
    Headline.STORAGE_UNAVAILABLE -> stringResource(R.string.problem_storage_unavailable)
    Headline.FAILED -> pluralStringResource(R.plurals.failed, state.counts.failed, number(state.counts.failed))
    else -> pluralStringResource(R.plurals.waiting, state.counts.pending, number(state.counts.pending)) +
        lastBackup(state.settings.lastBackupAt)
}

@Composable
private fun lastBackup(at: Long): String {
    if (at <= 0) return ""
    val now = System.currentTimeMillis()
    val relative = if (now - at < DateUtils.MINUTE_IN_MILLIS) {
        stringResource(R.string.just_now)
    } else {
        DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
    return "\n" + stringResource(R.string.last_backup, relative)
}

@Composable
private fun ManualCard(state: UiState, actions: HomeActions) {
    val summary = state.manual
    val context = LocalContext.current
    Card(padding = PaddingValues(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 6.dp)) {
        val waiting = summary.pending > 0
        val onlyWifi = waiting && !state.device.unmetered && summary.pendingWifi == summary.pending
        val title = when {
            onlyWifi -> R.string.manual_wifi
            waiting -> R.string.manual_busy
            else -> R.string.manual_done
        }
        Text(
            stringResource(title),
            Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
            fontWeight = FontWeight.Medium,
        )
        Text(
            if (waiting) {
                stringResource(R.string.manual_progress, summary.total - summary.pending, summary.total)
            } else {
                manualText(context, summary)
            },
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.align(Alignment.End)) {
            if (onlyWifi) TextButton(actions.useMobile, Modifier.height(48.dp)) { Text(stringResource(R.string.mobile_now)) }
            if (!waiting && summary.failed > 0) {
                TextButton(actions.retryUpload, Modifier.height(48.dp)) { Text(stringResource(R.string.action_retry)) }
            }
            TextButton(actions.clearUpload, Modifier.height(48.dp)) {
                Text(stringResource(if (waiting) R.string.cancel else R.string.ok))
            }
        }
    }
}

@Composable
private fun Notices(state: UiState, actions: HomeActions) {
    if (state.device.access == MediaAccess.PARTIAL) {
        Notice(R.string.notice_partial_title, stringResource(R.string.notice_partial), R.string.action_allow_all, actions.permissions)
    } else if (state.device.access == MediaAccess.FULL && !state.device.location) {
        Notice(R.string.notice_location_title, stringResource(R.string.notice_location), R.string.action_allow, actions.permissions)
    }
    val added = state.folders.filter { it.isNew }
    if (added.isNotEmpty()) {
        Notice(
            R.string.notice_new_folder_title,
            stringResource(R.string.notice_new_folder, added.joinToString { it.name }),
            R.string.action_view,
            actions.folders,
        )
    }
    if (state.failures.isNotEmpty()) {
        val lines = state.failures.map { "${it.name}: ${failureText(it.error)}" }
        Notice(R.string.notice_failed_title, lines.joinToString("\n"), R.string.action_retry, actions.retryFailed)
    }
    if (!state.device.batteryExempt) {
        Notice(R.string.notice_battery_title, stringResource(R.string.notice_battery), R.string.action_allow, actions.battery)
    }
}

@Composable
private fun failureText(error: String): String = stringResource(
    when {
        error == "changed" -> R.string.failure_changed
        error == "file" -> R.string.failure_file
        error == "http413" || "tooLarge" in error -> R.string.failure_too_large
        "Type" in error || "xtension" in error || "nsupported" in error || error == "http415" -> R.string.failure_type
        else -> R.string.failure_server
    },
)

@Composable
private fun Notice(title: Int, text: String, action: Int, onClick: () -> Unit) {
    Card(padding = PaddingValues(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 6.dp)) {
        Text(stringResource(title), Modifier.semantics { heading() }, fontWeight = FontWeight.Medium)
        Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick, Modifier.align(Alignment.End).height(48.dp)) { Text(stringResource(action)) }
    }
}

@Composable
private fun Latest(items: List<Thumb>) {
    Card(padding = PaddingValues(horizontal = 16.dp, vertical = 18.dp)) {
        Text(
            stringResource(R.string.latest),
            Modifier.padding(start = 4.dp, bottom = 12.dp).semantics { heading() },
            fontWeight = FontWeight.Medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { index ->
                val start = if (index == 0) 28.dp else 8.dp
                val end = if (index == 3) 28.dp else 8.dp
                val item = items.getOrNull(index)
                if (item == null) {
                    Spacer(Modifier.weight(1f))
                } else {
                    Thumbnail(item.uri, item.name, RoundedCornerShape(start, end, end, start), Modifier.weight(1f).height(92.dp))
                }
            }
        }
    }
}

@Composable
private fun Folders(state: UiState, onClick: () -> Unit) {
    val chosen = state.folders.filter { it.enabled }
    Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.folder, null)
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(R.plurals.folders_chosen, chosen.size, chosen.size), fontWeight = FontWeight.Medium)
                Text(
                    chosen.joinToString { it.name }.ifEmpty { stringResource(R.string.nothing_saved) },
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.chevron, null, Modifier.size(20.dp))
        }
    }
}
