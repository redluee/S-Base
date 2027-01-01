package nl.sbase.todo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.delay

/** Text that saves itself: shortly after typing stops, when the field loses the focus and when it leaves the screen. */
@Stable
internal class Draft(private var saved: String, private val clean: (String) -> String?) {
    internal var onSave: (String) -> Unit = {}
    var field by mutableStateOf(TextFieldValue(saved, TextRange(saved.length)))
    val text get() = field.text
    var focused = false
        private set

    fun flush() {
        val next = clean(text) ?: return
        if (next == saved) return
        saved = next
        onSave(next)
    }

    fun focus(on: Boolean) {
        val left = focused && !on
        focused = on
        if (!left) return
        flush()
        if (clean(text) == null) show(saved)
    }

    /** Someone else changed it, for example on another device. */
    internal fun follow(value: String) {
        if (value == saved || focused) return
        saved = value
        show(value)
    }

    private fun show(value: String) {
        field = TextFieldValue(value, TextRange(value.length))
    }
}

/** [clean] gives what to save, or null for something that cannot be saved (the old text comes back). */
@Composable
internal fun rememberDraft(value: String, id: Any?, clean: (String) -> String? = { it }, onSave: (String) -> Unit): Draft {
    val draft = remember(id) { Draft(value, clean) }
    val save by rememberUpdatedState(onSave)
    draft.onSave = { save(it) }
    LaunchedEffect(draft, value) { draft.follow(value) }
    LaunchedEffect(draft, draft.text) {
        delay(400)
        draft.flush()
    }
    DisposableEffect(draft) { onDispose { draft.flush() } }
    return draft
}
