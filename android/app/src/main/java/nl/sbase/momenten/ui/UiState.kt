package nl.sbase.momenten.ui

import nl.sbase.momenten.backup.heldByPowerSave
import nl.sbase.momenten.core.ManualSummary
import nl.sbase.momenten.data.Counts
import nl.sbase.momenten.data.MediaAccess
import nl.sbase.momenten.data.Settings
import nl.sbase.momenten.upload.Progress
import nl.sbase.momenten.upload.StopReason

data class Thumb(val uri: String, val name: String)

data class Failure(val name: String, val error: String)

data class FolderUi(
    val id: Long,
    val name: String,
    val count: Int,
    val bytes: Long,
    val cover: String?,
    val camera: Boolean,
    val enabled: Boolean,
    val sinceSeconds: Long,
    val isNew: Boolean,
)

data class Device(
    val access: MediaAccess = MediaAccess.NONE,
    val location: Boolean = false,
    val notifications: Boolean = false,
    val batteryExempt: Boolean = false,
    val online: Boolean = true,
    val unmetered: Boolean = true,
    val charging: Boolean = false,
    val powerSave: Boolean = false,
)

data class UiState(
    val loading: Boolean = false,
    val settings: Settings = Settings(),
    val counts: Counts = Counts(0, 0, 0, 0),
    val folders: List<FolderUi> = emptyList(),
    val latest: List<Thumb> = emptyList(),
    val failures: List<Failure> = emptyList(),
    val progress: Progress? = null,
    val manual: ManualSummary = ManualSummary(),
    val device: Device = Device(),
)

enum class Headline {
    REPAIR, NO_ACCESS, NO_FOLDER, RUNNING, OFFLINE, WAITING_WIFI, WAITING_CHARGER, WAITING_POWER_SAVE,
    ACCESS_LOGIN, INSECURE, STORAGE_FULL, STORAGE_UNAVAILABLE, UNREACHABLE, FAILED, PENDING, SAFE
}

/** The one thing the home screen says first: what is happening, or why nothing is. */
fun headline(state: UiState): Headline {
    val settings = state.settings
    val device = state.device
    val waiting = state.counts.pending > 0
    return when {
        settings.needsPairing || !settings.paired -> Headline.REPAIR
        device.access == MediaAccess.NONE -> Headline.NO_ACCESS
        state.progress != null -> Headline.RUNNING
        state.folders.isNotEmpty() && state.folders.none { it.enabled } -> Headline.NO_FOLDER
        settings.lastProblem == StopReason.STORAGE_FULL.name -> Headline.STORAGE_FULL
        settings.lastProblem == StopReason.STORAGE_UNAVAILABLE.name -> Headline.STORAGE_UNAVAILABLE
        settings.lastProblem == StopReason.ACCESS.name -> Headline.ACCESS_LOGIN
        settings.lastProblem == StopReason.INSECURE.name -> Headline.INSECURE
        waiting && !device.online -> Headline.OFFLINE
        waiting && !device.unmetered && waitsForWifi(state) -> Headline.WAITING_WIFI
        waiting && settings.chargingOnly && !device.charging -> Headline.WAITING_CHARGER
        waiting && heldByPowerSave(settings, device.powerSave) -> Headline.WAITING_POWER_SAVE
        settings.lastProblem == StopReason.NETWORK.name || settings.lastProblem == StopReason.SERVER.name ->
            Headline.UNREACHABLE
        waiting -> Headline.PENDING
        state.counts.failed > 0 -> Headline.FAILED
        else -> Headline.SAFE
    }
}

private fun waitsForWifi(state: UiState): Boolean =
    state.settings.wifiOnly || (!state.settings.videosOnMobile && state.counts.pending == state.counts.pendingVideos)
