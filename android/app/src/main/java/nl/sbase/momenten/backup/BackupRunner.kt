package nl.sbase.momenten.backup

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.sbase.momenten.app
import nl.sbase.momenten.data.ManualState
import nl.sbase.momenten.data.MediaAccess
import nl.sbase.momenten.data.Settings
import nl.sbase.momenten.data.mediaAccess
import nl.sbase.momenten.data.mediaUri
import nl.sbase.momenten.net.PhotosApi
import nl.sbase.momenten.upload.BackupEngine
import nl.sbase.momenten.upload.ManualQueue
import nl.sbase.momenten.upload.Progress
import nl.sbase.momenten.upload.RunResult
import nl.sbase.momenten.upload.StopReason
import nl.sbase.momenten.upload.Uploader
import nl.sbase.momenten.upload.stoppedBy

fun Context.isUnmetered(): Boolean {
    val manager = getSystemService(ConnectivityManager::class.java)
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

/** What automatic backup may send over the current network. */
fun mayUpload(settings: Settings, unmetered: Boolean, video: Boolean): Boolean {
    if (video && !settings.includeVideos) return false
    if (unmetered) return true
    return !settings.wifiOnly && (!video || settings.videosOnMobile)
}

/**
 * The one place that uploads. Automatic backup and hand-picked files share this lock, so the same file is
 * never being sent twice at the same moment; hand-picked files go first, also in the middle of a long backup.
 */
class BackupRunner(private val context: Context) {
    private val lock = Mutex()
    private val state = MutableStateFlow<Progress?>(null)

    /** Not null while a run is working. */
    val progress = state.asStateFlow()

    /**
     * With [manualOnly] the automatic backup (and its rules) is left alone. With [force] the owner asked for the
     * backup, so it also runs in battery saver. Returns null when not paired.
     */
    suspend fun run(
        manualOnly: Boolean = false,
        force: Boolean = false,
        onWork: suspend () -> Unit = {},
        onProgress: (Progress) -> Unit = {},
    ): RunResult? = lock.withLock {
        try {
            work(manualOnly, force, onWork, onProgress)
        } finally {
            state.value = null
        }
    }

    private suspend fun work(
        manualOnly: Boolean,
        force: Boolean,
        onWork: suspend () -> Unit,
        onProgress: (Progress) -> Unit,
    ): RunResult? {
        val app = context.app
        val settings = app.settings.current()
        if (!settings.paired || settings.needsPairing) return null
        val connection = app.settings.connection()
        if (connection == null) {
            app.settings.setNeedsPairing()
            return null
        }
        val api = PhotosApi(connection)
        val uploader = Uploader(api)
        var announced = false
        suspend fun announce() {
            if (!announced) onWork()
            announced = true
        }
        fun publish(next: Progress) {
            state.value = next
            onProgress(next)
        }
        var manualCounts = 0 to 0
        var handledManual = false
        val manual = ManualQueue(
            store = app.manual,
            files = app.manualSource,
            uploader = uploader,
            allowed = { context.isUnmetered() || it.mobileOk },
            onProgress = { item, sent ->
                handledManual = true
                val uri = item.path ?: mediaUri(item.mediaId!!, item.video, item.generic).toString()
                publish(Progress(manualCounts.first, manualCounts.second, item.name, uri, sent, item.hashedSize))
            },
        )
        suspend fun drainManual() {
            val all = app.manual.all()
            if (all.none { it.state == ManualState.PENDING }) return
            manualCounts = all.count { it.state != ManualState.PENDING } to all.size
            announce()
            manual.drain()
        }

        var result: RunResult
        if (manualOnly) {
            result = RunResult(0, 0, stoppedBy { drainManual() })
        } else if (context.mediaAccess() == MediaAccess.NONE) {
            result = RunResult(0, 0, StopReason.PERMISSION)
        } else {
            app.library.sync()
            app.dao.requeueFailed(MAX_ATTEMPTS)
            val videos = { mayUpload(settings, context.isUnmetered(), video = true) }
            val held = { !force && heldByPowerSave(settings, context.isPowerSave()) }
            val total = app.dao.pendingCount(videos())
            val waits = total > 0 && held()
            if (total > 0 && !waits) {
                state.value = Progress(0, total)
                announce()
            }
            val folders = app.dao.folderList().associate { it.bucketId to it.name }
            val engine = BackupEngine(
                api = api,
                store = app.dao,
                files = app.library,
                folders = folders,
                uploader = uploader,
                includeVideos = videos,
                allowed = { !held() && mayUpload(settings, context.isUnmetered(), it) },
                onProgress = { done, count, item, sent ->
                    publish(Progress(done, count, item.name, mediaUri(item).toString(), sent, item.hashedSize))
                },
                between = ::drainManual,
            )
            result = if (waits) {
                RunResult(0, 0, stoppedBy { drainManual() } ?: StopReason.PAUSED)
            } else {
                engine.run(total)
            }
        }

        // A manual-only run says nothing about the backup, except for problems that block both.
        if (!manualOnly || result.stopped != null) {
            app.settings.setLastRun(
                result.stopped?.name.orEmpty(),
                System.currentTimeMillis().takeIf { result.stopped == null && !manualOnly },
            )
        }
        if (result.stopped == StopReason.AUTH) app.settings.setNeedsPairing()
        Notifications.problem(context, result.stopped)
        if (handledManual) Notifications.manualResult(context, app.manual.all())
        return result
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}
