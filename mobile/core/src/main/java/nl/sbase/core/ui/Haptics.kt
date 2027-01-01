package nl.sbase.core.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** Touch feedback by meaning. Android decides the strength and respects the setting of the user. */
class Haptics(private val view: View) {
    private fun play(constant: Int) {
        view.performHapticFeedback(constant)
    }

    /** A choice, a tap on a stepper. */
    fun tick() = play(HapticFeedbackConstants.CLOCK_TICK)
    /** A swipe or drag passed the point where letting go does something. */
    fun threshold() = play(if (android.os.Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CONTEXT_CLICK)
    /** Something got picked up. */
    fun lift() = play(HapticFeedbackConstants.LONG_PRESS)
    /** Something was completed. */
    fun confirm() = play(HapticFeedbackConstants.CONFIRM)
    fun reject() = play(HapticFeedbackConstants.REJECT)
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
