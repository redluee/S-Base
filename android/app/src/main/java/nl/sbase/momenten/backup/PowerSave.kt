package nl.sbase.momenten.backup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import nl.sbase.momenten.data.Settings

fun Context.isPowerSave(): Boolean = getSystemService(PowerManager::class.java).isPowerSaveMode

/** Whether automatic backup has to wait until battery saver is off. */
fun heldByPowerSave(settings: Settings, powerSave: Boolean): Boolean = settings.pauseOnPowerSave && powerSave

/** Emits when battery saver is switched. Android only tells this to an app that is already running. */
fun Context.powerSaveChanges(): Flow<Boolean> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(isPowerSave())
        }
    }
    ContextCompat.registerReceiver(
        this@powerSaveChanges,
        receiver,
        IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    awaitClose { unregisterReceiver(receiver) }
}
