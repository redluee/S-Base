package nl.sbase.resume.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * What is being typed. It is saved shortly after the last key and when the field disappears. Until the user types, it
 * follows the stored value.
 */
class Draft<T>(value: T) {
    var value by mutableStateOf(value)
        private set
    internal var saved = value
    private var touched = false

    fun set(next: T) {
        touched = true
        value = next
    }

    internal fun take(source: T) {
        if (touched) return
        value = source
        saved = source
    }
}

@Composable
fun <T> rememberDraft(source: T, key: Any? = Unit, onSave: (T) -> Unit): Draft<T> {
    val draft = remember(key) { Draft(source) }
    val save by rememberUpdatedState(onSave)
    LaunchedEffect(draft, source) { draft.take(source) }
    LaunchedEffect(draft, draft.value) {
        if (draft.value != draft.saved) {
            delay(SAVE_AFTER_MS)
            draft.saved = draft.value
            save(draft.value)
        }
    }
    DisposableEffect(draft) {
        onDispose { if (draft.value != draft.saved) save(draft.value) }
    }
    return draft
}

private const val SAVE_AFTER_MS = 600L
