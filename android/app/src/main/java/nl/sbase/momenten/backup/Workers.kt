package nl.sbase.momenten.backup

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import nl.sbase.momenten.app
import nl.sbase.momenten.upload.RunResult
import nl.sbase.momenten.upload.StopReason

fun RunResult?.shouldRetry(): Boolean =
    this != null && (stopped == StopReason.NETWORK || stopped == StopReason.SERVER || stopped == StopReason.PAUSED)

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val throttle = Throttle()
        val result = applicationContext.app.runner.run(
            force = inputData.getBoolean(FORCE, false),
            onWork = ::goForeground,
            onProgress = { if (throttle.ready()) Notifications.update(applicationContext, it) },
        )
        applicationContext.app.scheduler.followUpVideos()
        if (result?.stopped == StopReason.PAUSED) applicationContext.app.scheduler.followUpPowerSave()
        return if (result.shouldRetry()) Result.retry() else Result.success()
    }

    /**
     * Android may refuse a foreground service started from the background. The run then continues as a plain job;
     * when the system stops it, uploads resume where they were next time.
     */
    private suspend fun goForeground() {
        try {
            setForeground(getForegroundInfo())
        } catch (_: IllegalStateException) {
        }
    }

    override suspend fun getForegroundInfo() = ForegroundInfo(
        Notifications.PROGRESS_ID,
        Notifications.progress(applicationContext, applicationContext.app.runner.progress.value),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )

    companion object {
        /** Input: the owner pressed the button, so battery saver does not hold the run. */
        const val FORCE = "force"
    }
}

/** Hand-picked files when a user-initiated job is not available. */
class ManualWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val throttle = Throttle()
        val result = applicationContext.app.runner.run(
            manualOnly = true,
            onProgress = { if (throttle.ready()) Notifications.update(applicationContext, it) },
        )
        if (result.shouldRetry()) return Result.retry()
        return Result.success()
    }

    override suspend fun getForegroundInfo() = ForegroundInfo(
        Notifications.PROGRESS_ID,
        Notifications.progress(applicationContext, applicationContext.app.runner.progress.value),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
    )
}

/** Woken by MediaStore changes. A content trigger fires once, so it arms the next one itself. */
class NewMediaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val scheduler = applicationContext.app.scheduler
        scheduler.watchMedia(rearm = true)
        scheduler.backupSoon()
        return Result.success()
    }
}
