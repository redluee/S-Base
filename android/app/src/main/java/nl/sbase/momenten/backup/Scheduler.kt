package nl.sbase.momenten.backup

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import kotlinx.coroutines.flow.first
import nl.sbase.momenten.app
import nl.sbase.momenten.data.Settings
import java.util.concurrent.TimeUnit

class Scheduler(private val context: Context) {
    private val work get() = WorkManager.getInstance(context)

    private fun constraints(settings: Settings, unmetered: Boolean = settings.wifiOnly) = Constraints.Builder()
        .setRequiredNetworkType(if (unmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresCharging(settings.chargingOnly)
        .build()

    /** Sets up or removes all background work to match the settings. */
    suspend fun apply() {
        val settings = context.app.settings.current()
        if (!settings.paired) {
            stopAll()
            return
        }
        periodic(settings, delayHours = 0)
        watchMedia(rearm = false)
        // Waiting work still carries the old constraints.
        restartWaiting()
    }

    private suspend fun restartWaiting() {
        if (states(AUTO).any { it == WorkInfo.State.ENQUEUED }) work.cancelUniqueWork(AUTO).await()
        backupSoon()
    }

    /** Battery saver went off: start what it held back now, not when the next retry is due. */
    suspend fun powerSaveEnded() {
        val settings = context.app.settings.current()
        if (settings.onboarded && settings.pauseOnPowerSave) restartWaiting()
    }

    private fun periodic(settings: Settings, delayHours: Long) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(constraints(settings))
            .setInitialDelay(delayHours, TimeUnit.HOURS)
            .build()
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun watchMedia(rearm: Boolean) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(20, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(5, TimeUnit.MINUTES)
            .build()
        val request = OneTimeWorkRequestBuilder<NewMediaWorker>().setConstraints(constraints).build()
        val policy = if (rearm) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        work.enqueueUniqueWork(TRIGGER, policy, request)
    }

    /** Back up as soon as the constraints allow it. */
    suspend fun backupSoon() {
        val settings = context.app.settings.current()
        if (!settings.paired || settings.needsPairing) return
        val states = states(AUTO)
        if (WorkInfo.State.ENQUEUED in states || WorkInfo.State.BLOCKED in states) return
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints(settings))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        val policy = if (WorkInfo.State.RUNNING in states) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        work.enqueueUniqueWork(AUTO, policy, request)
    }

    /** Videos skipped on mobile data get their own run for when there is Wi-Fi. */
    suspend fun followUpVideos() {
        val settings = context.app.settings.current()
        if (!settings.paired || !settings.includeVideos || context.isUnmetered()) return
        if (context.app.dao.pendingCount(true) == context.app.dao.pendingCount(false)) return
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints(settings, unmetered = true))
            .build()
        work.enqueueUniqueWork(VIDEOS, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Battery saver is no work constraint, and Android does not wake the app when it goes off. It does go off when
     * the phone is plugged in, so try again then; until that time the retries of the held run cover it.
     */
    suspend fun followUpPowerSave() {
        val settings = context.app.settings.current()
        if (!settings.paired || !heldByPowerSave(settings, context.isPowerSave())) return
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints(settings.copy(chargingOnly = true)))
            .build()
        work.enqueueUniqueWork(POWER_SAVE, ExistingWorkPolicy.KEEP, request)
    }

    /** The button. Starts now (still respecting Wi-Fi only), also when not charging or in battery saver. */
    suspend fun backupNow() {
        val settings = context.app.settings.current()
        // A busy run re-reads the queue, so it takes retried files along.
        if (!settings.paired || context.app.runner.progress.value != null) return
        if (Build.VERSION.SDK_INT >= 34) {
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, TransferJobService::class.java))
                .setUserInitiated(true)
                .setRequiredNetworkType(
                    if (settings.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY,
                )
                .build()
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (runCatching { scheduler.schedule(job) }.getOrNull() == JobScheduler.RESULT_SUCCESS) return
        }
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .setInputData(workDataOf(BackupWorker.FORCE to true))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        work.enqueueUniqueWork(MANUAL, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Starts what was picked or shared by hand right away, charging or not. Over mobile data only when the
     * owner agreed to that for one of the waiting files.
     */
    suspend fun manualNow() {
        if (!context.app.settings.current().paired) return
        val pending = context.app.manual.pending()
        if (pending.isEmpty()) return
        val mobile = pending.any { it.mobileOk }
        // Scheduling a job id again stops the run that is busy. That run picks up new files by itself; the worker
        // below waits for it and takes whatever is left.
        val busy = context.app.runner.progress.value != null
        if (Build.VERSION.SDK_INT >= 34 && !busy) {
            val job = JobInfo.Builder(MANUAL_JOB_ID, ComponentName(context, ManualTransferJobService::class.java))
                .setUserInitiated(true)
                .setRequiredNetworkType(if (mobile) JobInfo.NETWORK_TYPE_ANY else JobInfo.NETWORK_TYPE_UNMETERED)
                .build()
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (runCatching { scheduler.schedule(job) }.getOrNull() == JobScheduler.RESULT_SUCCESS) return
        }
        val request = OneTimeWorkRequestBuilder<ManualWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (mobile) NetworkType.CONNECTED else NetworkType.UNMETERED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        val policy = if (busy) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
        work.enqueueUniqueWork(PICKED, policy, request)
    }

    suspend fun cancelManual() {
        context.getSystemService(JobScheduler::class.java).cancel(MANUAL_JOB_ID)
        work.cancelUniqueWork(PICKED).await()
    }

    /** Stops the current run; new photos and the periodic check start one again later. */
    suspend fun stopRun() {
        context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
        listOf(MANUAL, VIDEOS, POWER_SAVE, AUTO, PERIODIC).forEach { work.cancelUniqueWork(it).await() }
        val settings = context.app.settings.current()
        if (settings.paired) periodic(settings, delayHours = PERIOD_HOURS)
    }

    private suspend fun stopAll() {
        context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
        cancelManual()
        listOf(PERIODIC, TRIGGER, AUTO, VIDEOS, POWER_SAVE, MANUAL).forEach { work.cancelUniqueWork(it).await() }
    }

    private suspend fun states(name: String): List<WorkInfo.State> =
        work.getWorkInfosForUniqueWorkFlow(name).first().map { it.state }

    private companion object {
        const val PERIODIC = "backup-periodic"
        const val TRIGGER = "backup-new-media"
        const val AUTO = "backup"
        const val VIDEOS = "backup-videos"
        const val POWER_SAVE = "backup-power-save"
        const val MANUAL = "backup-now"
        const val PERIOD_HOURS = 6L
        const val PICKED = "manual-upload"

        // WorkManager numbers its own jobs from 0 upwards.
        const val JOB_ID = 2_000_000
        const val MANUAL_JOB_ID = 2_000_001
    }
}
