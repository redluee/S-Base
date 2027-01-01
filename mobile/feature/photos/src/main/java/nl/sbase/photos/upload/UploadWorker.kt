package nl.sbase.photos.upload

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nl.sbase.core.app.core
import nl.sbase.core.text.Lang
import nl.sbase.core.text.t
import nl.sbase.photos.R

/** Uploads in the background with a notification, and again by itself when there is a connection. */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = coroutineScope {
        val core = applicationContext.core
        core.ready()
        Lang.load(applicationContext)
        val uploads = PhotoUploads.of(core)
        uploads.queue.ready()
        if (uploads.items.first().none { it.state.isOpen }) return@coroutineScope Result.success()
        show(uploads.items.first())
        val progress = launch {
            uploads.items.conflate().collect {
                show(it)
                kotlinx.coroutines.delay(700)
            }
        }
        val later = try {
            uploads.sendAll()
        } finally {
            progress.cancel()
        }
        if (later) Result.retry() else Result.success().also { finished(uploads.items.first()) }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = info(emptyList())

    private suspend fun show(items: List<UploadItem>) {
        try {
            setForeground(info(items))
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Started from the background Android may refuse this; the upload then goes on without a notification.
        }
    }

    private fun info(items: List<UploadItem>): ForegroundInfo {
        val summary = UploadSummary.of(items.filter { it.state.isOpen || it.state == UploadState.Done })
        val notification = builder()
            .setContentTitle(t("photos.uploadTitle"))
            .setContentText(t("photos.uploadingProgress", "count" to summary.open, "percent" to summary.percent))
            .setProgress(100, summary.percent, summary.fraction == 0f)
            .setOngoing(true)
            .addAction(0, t("app.photos.stopUpload"), WorkManager.getInstance(applicationContext).createCancelPendingIntent(id))
            .build()
        return ForegroundInfo(PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun finished(items: List<UploadItem>) {
        val failed = items.count { it.state == UploadState.Error }
        if (failed == 0) return
        notify(builder().setContentTitle(t("photos.uploadTitle")).setContentText(t("photos.uploadErrors", "count" to failed)).setAutoCancel(true).build())
    }

    private fun notify(notification: Notification) {
        runCatching { applicationContext.getSystemService(NotificationManager::class.java).notify(RESULT, notification) }
    }

    private fun builder(): NotificationCompat.Builder {
        applicationContext.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, t("app.photos.uploadChannel"), NotificationManager.IMPORTANCE_LOW))
        val open = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
            ?.setAction(android.content.Intent.ACTION_VIEW)?.setData(android.net.Uri.parse("sbase://open/photos?upload=1"))
            ?.let { PendingIntent.getActivity(applicationContext, 41, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        return NotificationCompat.Builder(applicationContext, CHANNEL).setSmallIcon(R.drawable.ic_photo_upload).setContentIntent(open)
            .setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_PROGRESS)
    }

    private companion object {
        const val CHANNEL = "photo-uploads"
        const val PROGRESS = 4101
        const val RESULT = 4102
    }
}
