package nl.sbase.cashflow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Upload
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.LocalFile
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.FileSourceSheet
import nl.sbase.core.ui.Inset
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbImage
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.tap

/** Every kind of field in cashflow gets the keyboard it needs, and goes on to the next one. */
object Keys {
    val text = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
    val name = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
    val last = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
    val long = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    val email = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
    val amount = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next)
    val code = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Next)
}

/** An amount as it is typed. The text stays as it is; what cannot be read is said under the field. */
@Composable
fun AmountField(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isMoney: Boolean = true,
    unit: String? = null,
    placeholder: String? = null,
    error: String? = null,
    hint: String? = null,
    keyboard: KeyboardOptions = Keys.amount,
) {
    val unreadable = text.isNotBlank() && text.trim() != "-" && parseAmount(text) == null
    SbField(
        text, onChange, label, modifier, placeholder = placeholder, error = if (unreadable) t("cashflow.notANumber") else error, hint = hint,
        keyboard = keyboard, prefix = if (isMoney) "€ " else null, suffix = unit,
    )
}

/** An optional label: "Adres (optioneel)". */
fun optional(label: String) = "$label (${t("optioneel")})"

/** A file as the form knows it: what the server has, or a copy on the phone that still has to be sent. */
@kotlinx.serialization.Serializable
data class Attached(val url: String, val name: String, val local: LocalFile? = null) {
    val isPdf get() = isPdf(name) || local?.mime == "application/pdf"
}

/** A receipt or contract: take a photo, pick one, or choose a PDF. Works without a connection. */
@Composable
fun AttachmentField(file: Attached?, onChange: (Attached?) -> Unit, label: String, fallbackName: String, onlyPdf: Boolean = false) {
    val core = LocalCore.current
    val notices = LocalNotices.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    var showing by remember { mutableStateOf(false) }
    val picker = rememberFilePicker { picked ->
        if (onlyPdf && picked.mime != "application/pdf") notices.error(t("Alleen PDF-bestanden zijn toegestaan."))
        else onChange(Attached(picked.url, picked.name, picked))
    }
    val choose = { if (onlyPdf) picker.file(arrayOf("application/pdf")) else choosing = true }
    if (file == null) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SbButton(t(if (onlyPdf) "cashflow.chooseFile" else "cashflow.app.addReceipt"), choose, Modifier.fillMaxWidth(), ButtonKind.Outline, Lucide.Upload)
            Hint(t(if (onlyPdf) "cashflow.pdfHint" else "cashflow.receiptHint"), Modifier.padding(horizontal = 4.dp))
        }
    } else Inset {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).tap(label = label) { showing = true }.heightIn(min = 52.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                if (file.isPdf) IconTile(Look(Lucide.FileText, Hue.Sand))
                else SbImage(file.url, null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                Text(file.name, Modifier.weight(1f), style = Sb.type.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            SbButton(t("cashflow.replaceFile"), choose, kind = ButtonKind.Ghost, compact = true)
            SbIconButton(Lucide.Trash2, t("cashflow.removeFile", "name" to file.name), { onChange(null) }, tint = Sb.colors.danger, iconSize = 20.dp)
        }
    }
    if (choosing) FileSourceSheet(picker, { choosing = false }, arrayOf("application/pdf", "image/*"))
    if (showing && file != null) DocumentDialog(file.name, { attachment(core, file.url, file.name.ifBlank { fallbackName }) }) { showing = false }
}
