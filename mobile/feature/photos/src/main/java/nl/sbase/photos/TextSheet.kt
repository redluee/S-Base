package nl.sbase.photos

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Gap
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbSheet

/** Asks for one short text, like a name. */
@Composable
fun TextSheet(title: String, label: String, start: String, onClose: () -> Unit, words: Boolean = false, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(start) }
    SbSheet(onClose, title = title, unsaved = text != start) {
        fun save() {
            if (text.isBlank()) return
            if (text.trim() != start) onSave(text.trim())
            // Not through the sheet itself, which would ask about unsaved text.
            onClose()
        }
        SbField(
            text, { text = it.take(120) }, label,
            keyboard = KeyboardOptions(capitalization = if (words) KeyboardCapitalization.Words else KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            actions = KeyboardActions(onDone = { save() }),
        )
        Gap(14.dp)
        SbButton(t("photos.save"), ::save, Modifier.fillMaxWidth(), ButtonKind.Primary, enabled = text.isNotBlank())
    }
}
