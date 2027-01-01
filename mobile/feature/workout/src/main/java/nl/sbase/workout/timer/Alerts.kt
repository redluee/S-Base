package nl.sbase.workout.timer

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.sbase.core.app.Core
import nl.sbase.core.app.core
import nl.sbase.core.text.t
import nl.sbase.workout.Hold
import nl.sbase.workout.R
import nl.sbase.workout.Rest
import nl.sbase.workout.Ringer
import nl.sbase.workout.Workouts

/** Sound, vibration and a message when a timer ends, also when the screen is off. */
class Alerts(private val core: Core) : Ringer {
    private val context: Context get() = core.context

    /** The screen of the workout is in front, so a message over it would only be in the way. */
    val screenInFront = MutableStateFlow(false)

    override fun restOver(rest: Rest) = ring(
        rest.sessionId, if (rest.next == null) t("Rest is over") else t("Go! Set {set}", "set" to rest.next), rest.name,
    )

    override fun holdOver(hold: Hold) = ring(hold.sessionId, t("workout.app.holdOver"), "${hold.name} · ${t("Set")} ${hold.number}")

    private fun ring(sessionId: Long, title: String, text: String) {
        if (Workouts.of(core).sound.value) play(R.raw.workout_chime)
        vibrate()
        if (screenInFront.value) return
        channels(context)
        val message = NotificationCompat.Builder(context, CHANNEL_REST)
            .setSmallIcon(R.drawable.ic_workout)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openSession(context, sessionId))
            .setAutoCancel(true)
            .setTimeoutAfter(MESSAGE_MS)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(MESSAGE_ID, message)
        } catch (_: SecurityException) {
            // Notifications are off; the sound and the vibration are enough.
        }
    }

    fun clear() = NotificationManagerCompat.from(context).cancel(MESSAGE_ID)

    /** On the media volume, so it is also there with headphones, over the music. */
    fun play(sound: Int) {
        runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            val audio = context.getSystemService(AudioManager::class.java)
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
            val player = MediaPlayer.create(context, sound, attributes, audio.generateAudioSessionId()) ?: return
            player.setOnCompletionListener {
                it.release()
                audio.abandonAudioFocusRequest(focus)
            }
            audio.requestAudioFocus(focus)
            player.start()
        }
    }

    private fun vibrate() {
        runCatching {
            val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
            val effect = VibrationEffect.createWaveform(longArrayOf(0, 180, 90, 180, 90, 380), -1)
            if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") vibrator.vibrate(
                effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
    }

    override fun wakeAt(kind: String, at: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = PendingIntent.getBroadcast(
            context, kind.hashCode(), Intent(context, TimerReceiver::class.java).setAction(kind), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(intent)
        if (at == null) return
        runCatching { alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent) }
            .onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent) }
    }

    companion object {
        const val CHANNEL_RUNNING = "workout-running"
        const val CHANNEL_REST = "workout-rest"
        const val MESSAGE_ID = 7102
        private const val MESSAGE_MS = 60_000L

        fun channels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannels(
                listOf(
                    NotificationChannel(CHANNEL_RUNNING, t("workout.app.channelRunning"), NotificationManager.IMPORTANCE_LOW).apply {
                        setShowBadge(false)
                    },
                    NotificationChannel(CHANNEL_REST, t("workout.app.channelRest"), NotificationManager.IMPORTANCE_HIGH).apply {
                        setSound(null, null)
                        enableVibration(false)
                        setShowBadge(false)
                    },
                ),
            )
        }

        /** Opens a workout in the app, by the address that every notification and shortcut uses. */
        fun openSession(context: Context, id: Long, finish: Boolean = false): PendingIntent {
            val main = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
            val route = "/workouts/session/$id" + if (finish) "?afronden=1" else ""
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sbase://open$route")).setComponent(main).setPackage(context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            return PendingIntent.getActivity(context, route.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}

/** The alarm of Android: brings the process back when it was stopped or asleep. */
class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val core = context.core
        val awake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sbase:timer")
        awake.acquire(10_000)
        core.scope.launch {
            try {
                withTimeoutOrNull(8_000) {
                    core.ready()
                    Workouts.of(core).timers.check()
                }
            } finally {
                pending.finish()
                if (awake.isHeld) awake.release()
            }
        }
    }
}
