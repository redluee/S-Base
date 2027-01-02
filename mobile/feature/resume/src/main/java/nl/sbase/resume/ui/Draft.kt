package nl.sbase.resume.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay
import nl.sbase.core.text.t

/**
 * What is being typed. It is saved shortly after the last key and when the field disappears. Until the user types, it
 * follows the stored value.
 */
class Draft<T>(value: T) {
    var value by mutableStateOf(value)
        private set
    internal var saved by mutableStateOf(value)
    private var touched = false
    internal var onSave: (T) -> Unit = {}
    val isDirty get() = value != saved

    fun set(next: T) {
        touched = true
        value = next
    }

    /** Drops what was typed. */
    fun reset(next: T) {
        touched = false
        value = next
        saved = next
    }

    internal fun flush() {
        if (!isDirty) return
        saved = value
        onSave(value)
    }

    internal fun take(source: T) {
        if (touched) return
        value = source
        saved = source
    }
}

/** The drafts of a page, for its save button and for the word next to it. */
class Drafts {
    private val all = mutableStateListOf<Draft<*>>()
    private var didSave by mutableStateOf(false)
    val status get() = if (all.any { it.isDirty }) t("Saving...") else if (didSave) t("Opgeslagen") else ""

    fun saved() {
        didSave = true
    }

    fun flush() {
        all.toList().forEach { it.flush() }
        didSave = true
    }

    internal fun add(draft: Draft<*>) = all.add(draft)
    internal fun remove(draft: Draft<*>) = all.remove(draft)
}

val LocalDrafts = staticCompositionLocalOf { Drafts() }

@Composable
fun <T> rememberDraft(source: T, key: Any? = Unit, onSave: (T) -> Unit): Draft<T> {
    val draft = remember(key) { Draft(source) }
    val drafts = LocalDrafts.current
    draft.onSave = {
        onSave(it)
        drafts.saved()
    }
    LaunchedEffect(draft, source) { draft.take(source) }
    LaunchedEffect(draft, draft.value) {
        if (draft.isDirty) {
            delay(SAVE_AFTER_MS)
            draft.flush()
        }
    }
    DisposableEffect(draft) {
        drafts.add(draft)
        onDispose {
            draft.flush()
            drafts.remove(draft)
        }
    }
    return draft
}

private const val SAVE_AFTER_MS = 600L
