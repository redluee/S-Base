package nl.sbase.app

import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import nl.sbase.core.text.t

/** Asks for a fingerprint, face or screen lock when the app was away for a while. */
class AppLock(private val activity: MainActivity) {
    private val prefs = prefs(activity)
    private var leftAt = 0L
    private var asking = false

    var isOn by mutableStateOf(prefs.getBoolean("on", false))
        private set
    var isLocked by mutableStateOf(isOn)
        private set

    val isPossible get() = activity.getSystemService(KeyguardManager::class.java).isDeviceSecure

    fun onStart() {
        activity.protect(isOn)
        if (isOn && !isLocked && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) isLocked = true
        leftAt = 0
    }

    fun onStop() {
        if (!asking) leftAt = SystemClock.elapsedRealtime()
    }

    /** Turning it on or off also needs proof. */
    fun set(on: Boolean) = prove {
        isOn = on
        prefs.edit { putBoolean("on", on) }
        activity.protect(on)
    }

    fun unlock() {
        if (isPossible) prove { isLocked = false } else isLocked = false
    }

    private fun prove(onProven: () -> Unit) {
        if (asking) return
        asking = true
        BiometricPrompt.Builder(activity)
            .setTitle(t("shell.lockTitle"))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(
                CancellationSignal(), activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        asking = false
                        onProven()
                    }

                    override fun onAuthenticationError(code: Int, text: CharSequence) {
                        asking = false
                    }
                },
            )
    }

    companion object {
        private const val GRACE_MS = 60_000L

        private fun prefs(context: Context) = context.getSharedPreferences("lock", Context.MODE_PRIVATE)

        /** Whether the app asks for proof. What is shown outside the app then has to stay empty. */
        fun isOn(context: Context) = prefs(context).getBoolean("on", false)

        fun watchOn(context: Context): Flow<Boolean> = callbackFlow {
            val prefs = prefs(context)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(isOn(context)) }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            send(isOn(context))
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()
    }
}
