package nl.sbase.momenten.backup

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import nl.sbase.momenten.MainActivity
import nl.sbase.momenten.R
import nl.sbase.momenten.core.ManualSummary
import nl.sbase.momenten.data.ManualEntity
import nl.sbase.momenten.data.granted
import nl.sbase.momenten.upload.Progress
import nl.sbase.momenten.upload.StopReason

object Notifications {
    const val PROGRESS_ID = 1
    private const val PROBLEM_ID = 2
    private const val MANUAL_ID = 3
    private const val PROGRESS_CHANNEL = "progress"
    private const val PROBLEM_CHANNEL = "problems"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                PROGRESS_CHANNEL,
                context.getString(R.string.channel_progress),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                PROBLEM_CHANNEL,
                context.getString(R.string.channel_problems),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }

    private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progress(context: Context, progress: Progress?): Notification {
        val builder = Notification.Builder(context, PROGRESS_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.status_running))
            .setContentIntent(open(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (progress == null || progress.total == 0) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setContentText(context.getString(R.string.notification_progress, progress.done, progress.total))
            builder.setProgress(progress.total, progress.done, false)
        }
        return builder.build()
    }

    fun update(context: Context, progress: Progress) {
        context.getSystemService(NotificationManager::class.java).notify(PROGRESS_ID, progress(context, progress))
    }

    /** The outcome of an upload picked by hand, also when the app is not on screen. */
    fun manualResult(context: Context, items: List<ManualEntity>) {
        val summary = ManualSummary.of(items)
        if (summary.total == 0 || summary.pending > 0) return
        if (Build.VERSION.SDK_INT >= 33 && !context.granted(Manifest.permission.POST_NOTIFICATIONS)) return
        context.getSystemService(NotificationManager::class.java).notify(
            MANUAL_ID,
            Notification.Builder(context, PROBLEM_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.manual_done))
                .setContentText(manualText(context, summary))
                .setContentIntent(open(context))
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Only problems the owner has to act on get their own notification. */
    fun problem(context: Context, reason: StopReason?) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val text = when (reason) {
            StopReason.AUTH -> R.string.problem_auth
            StopReason.STORAGE_FULL -> R.string.problem_storage_full
            StopReason.ACCESS -> R.string.problem_access
            null -> return manager.cancel(PROBLEM_ID)
            else -> return
        }
        if (Build.VERSION.SDK_INT >= 33 && !context.granted(Manifest.permission.POST_NOTIFICATIONS)) return
        manager.notify(
            PROBLEM_ID,
            Notification.Builder(context, PROBLEM_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notification_problem))
                .setContentText(context.getString(text))
                .setStyle(Notification.BigTextStyle().bigText(context.getString(text)))
                .setContentIntent(open(context))
                .setAutoCancel(true)
                .build(),
        )
    }
}

fun manualText(context: Context, summary: ManualSummary): String = buildList {
    add(context.getString(R.string.manual_sent, summary.sent))
    if (summary.existed > 0) {
        add(context.resources.getQuantityString(R.plurals.manual_existed, summary.existed, summary.existed))
    }
    if (summary.failed > 0) add(context.getString(R.string.manual_failed, summary.failed))
}.joinToString()

/** Notifications may be posted a few times per second at most; skip the rest. */
class Throttle(private val intervalMs: Long = 750) {
    private var last = 0L

    fun ready(): Boolean {
        val now = System.currentTimeMillis()
        if (now - last < intervalMs) return false
        last = now
        return true
    }
}
