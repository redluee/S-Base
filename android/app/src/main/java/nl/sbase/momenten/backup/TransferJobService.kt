package nl.sbase.momenten.backup

import android.app.job.JobParameters
import android.app.job.JobService
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import nl.sbase.momenten.app

/**
 * "Nu back-uppen" on Android 14 and newer: a user-initiated data transfer job, which is not bound by the daily
 * time limit that applies to dataSync foreground services.
 */
@RequiresApi(34)
open class TransferJobService : JobService() {
    protected open val manualOnly = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        setNotification(
            params,
            Notifications.PROGRESS_ID,
            Notifications.progress(this, null),
            JOB_END_NOTIFICATION_POLICY_REMOVE,
        )
        job = scope.launch {
            val throttle = Throttle()
            val result = app.runner.run(
                manualOnly = manualOnly,
                force = true,
                onProgress = { if (throttle.ready()) Notifications.update(this@TransferJobService, it) },
            )
            if (!manualOnly) app.scheduler.followUpVideos()
            // Ask the system to run a manual upload again later; automatic backup has its own queue.
            if (result.shouldRetry() && !manualOnly) app.scheduler.backupSoon()
            jobFinished(params, manualOnly && result.shouldRetry())
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return params.stopReason != JobParameters.STOP_REASON_USER &&
            params.stopReason != JobParameters.STOP_REASON_CANCELLED_BY_APP
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

/** The same, for files picked or shared by hand: no folder or charging rules. */
@RequiresApi(34)
class ManualTransferJobService : TransferJobService() {
    override val manualOnly = true
}
