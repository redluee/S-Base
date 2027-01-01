package nl.sbase.momenten.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sbase.momenten.BuildConfig
import nl.sbase.momenten.R

data class SettingsActions(
    val wifiOnly: (Boolean) -> Unit = {},
    val videosOnMobile: (Boolean) -> Unit = {},
    val chargingOnly: (Boolean) -> Unit = {},
    val pauseOnPowerSave: (Boolean) -> Unit = {},
    val includeVideos: (Boolean) -> Unit = {},
    val location: () -> Unit = {},
    val notifications: () -> Unit = {},
    val battery: () -> Unit = {},
    val pair: () -> Unit = {},
    val unpair: () -> Unit = {},
)

@Composable
fun SettingsScreen(state: UiState, actions: SettingsActions, modifier: Modifier = Modifier) {
    val settings = state.settings
    var confirm by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.tab_settings), modifier) {
        Group {
            SwitchRow(
                stringResource(R.string.wifi_only),
                stringResource(if (settings.wifiOnly) R.string.wifi_only_on else R.string.wifi_only_off),
                settings.wifiOnly,
                onChange = actions.wifiOnly,
            )
            if (!settings.wifiOnly) {
                SwitchRow(
                    stringResource(R.string.videos_mobile),
                    stringResource(R.string.videos_mobile_detail),
                    settings.videosOnMobile,
                    enabled = settings.includeVideos,
                    onChange = actions.videosOnMobile,
                )
            }
            SwitchRow(
                stringResource(R.string.charging_only),
                stringResource(R.string.charging_only_detail),
                settings.chargingOnly,
                onChange = actions.chargingOnly,
            )
            SwitchRow(
                stringResource(R.string.pause_power_save),
                stringResource(R.string.pause_power_save_detail),
                settings.pauseOnPowerSave,
                onChange = actions.pauseOnPowerSave,
            )
            SwitchRow(
                stringResource(R.string.include_videos),
                stringResource(R.string.include_videos_detail),
                settings.includeVideos,
                onChange = actions.includeVideos,
            )
            SwitchRow(
                stringResource(R.string.keep_location),
                stringResource(if (state.device.location) R.string.keep_location_on else R.string.keep_location_off),
                state.device.location,
                onChange = { actions.location() },
            )
        }
        Group {
            SwitchRow(
                stringResource(R.string.notifications),
                stringResource(R.string.notifications_detail),
                state.device.notifications,
                onChange = { actions.notifications() },
            )
            GroupRow(
                stringResource(R.string.battery),
                stringResource(if (state.device.batteryExempt) R.string.battery_on else R.string.battery_off),
                onClick = actions.battery,
                trailing = { Icon(Icons.chevron, null) },
            )
        }
        Card {
            Text(
                stringResource(if (settings.paired) R.string.connected else R.string.not_connected),
                Modifier.semantics { heading() },
                fontWeight = FontWeight.Medium,
            )
            settings.origin?.let {
                Text(
                    stringResource(R.string.connected_detail, settings.username, it),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.connected_hint),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(actions.pair) { Text(stringResource(R.string.action_repair)) }
            if (settings.paired) TextButton({ confirm = true }) { Text(stringResource(R.string.unpair)) }
        }
        Card {
            Text(stringResource(R.string.about), Modifier.semantics { heading() }, fontWeight = FontWeight.Medium)
            Brand("S-Base Momenten", 56.dp, Modifier.padding(top = 12.dp, bottom = 8.dp))
            Text(
                stringResource(R.string.version, BuildConfig.VERSION_NAME),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.unpair)) },
            text = { Text(stringResource(R.string.unpair_detail)) },
            confirmButton = {
                TextButton({
                    confirm = false
                    actions.unpair()
                }) { Text(stringResource(R.string.unpair)) }
            },
            dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
