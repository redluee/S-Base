package nl.sbase.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import nl.sbase.core.app.core
import nl.sbase.core.net.Gate

/** There is now something that a notification would have told: a change was refused, or waits for a login. */
internal fun hasNews(refused: Boolean, waiting: Boolean, gate: Gate): Boolean = refused || (waiting && gate != Gate.Open)

/** Asks once for the permission to notify, at the first moment that there is something to tell. Call it from `onCreate`. */
internal fun MainActivity.askToNotifyWhenUseful(lock: AppLock) {
    if (Build.VERSION.SDK_INT < 33) return
    val asked = getSharedPreferences("notifications", 0)
    if (asked.getBoolean("asked", false)) return
    val launcher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.RESUMED) {
            core.ready()
            combine(
                core.store.pending, core.session.gate, core.session.credentials, snapshotFlow { lock.isLocked },
            ) { pending, gate, credentials, locked ->
                !locked && credentials.account != null && hasNews(pending.any { it.isRefused }, pending.any { !it.isRefused }, gate)
            }.first { it }
            val missing = ContextCompat.checkSelfPermission(this@askToNotifyWhenUseful, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            if (missing && !asked.getBoolean("asked", false)) {
                asked.edit { putBoolean("asked", true) }
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
