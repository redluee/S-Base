package nl.sbase.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import nl.sbase.app.widget.Surfaces
import nl.sbase.core.app.Core
import nl.sbase.core.app.CoreApplication
import nl.sbase.core.text.t

class App : CoreApplication(), SingletonImageLoader.Factory {
    override val core: Core by lazy { Core(this, features = allFeatures) }

    val surfaces by lazy { Surfaces(this, core) }

    override fun onCreate() {
        super.onCreate()
        core.onBlocked = { notify(1, t("shell.notifyLogin"), null) }
        core.store.refusals.onEach { notify(2, t("shell.notifyRefused"), it.change.label.takeUnless { AppLock.isOn(this) }) }.launchIn(core.scope)
        core.start()
        surfaces.start()
    }

    /** Photos stay on the phone once they were shown, so they are there without a connection. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { core.api.http })) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache { DiskCache.Builder().directory(filesDir.resolve("images")).maxSizeBytes(1_500L * 1024 * 1024).build() }
        .crossfade(120)
        .build()

    private fun notify(id: Int, title: String, text: String?) {
        if (isInFront) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("sync", t("shell.channelSync"), NotificationManager.IMPORTANCE_DEFAULT))
        val notification = NotificationCompat.Builder(this, "sync")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text?.ifBlank { null })
            .setContentIntent(openIntent(this, "/sync"))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(id, notification)
        } catch (_: SecurityException) {
            // Notifications were not allowed; the app itself shows the same on the sync page.
        }
    }

    @Volatile
    var isInFront = false
}

/** Opens a route of the app, for notifications, widgets and tiles. */
fun routeIntent(context: Context, route: String): Intent = Intent(context, MainActivity::class.java)
    .setAction(Intent.ACTION_VIEW)
    .setData(Uri.parse("sbase://open$route"))
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

fun openIntent(context: Context, route: String): PendingIntent = PendingIntent.getActivity(
    context, route.hashCode(), routeIntent(context, route), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)
