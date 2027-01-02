package nl.sbase.recipes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.launch
import nl.sbase.core.app.LocalCore
import nl.sbase.core.net.ApiException
import nl.sbase.core.net.body
import nl.sbase.core.net.userMessage
import nl.sbase.core.text.t
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.tap
import nl.sbase.recipes.ImportedRecipe
import nl.sbase.recipes.RECIPE_IMPORT_MAX_LENGTH

/** The server turns pasted text into a recipe. Needs a connection; the text stays when it fails: `recipe-ai-import.tsx`. */
@Composable
internal fun ImportCard(startText: String, onDraft: (ImportedRecipe) -> Unit) {
    val core = LocalCore.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION") val clipboard = LocalClipboardManager.current
    val online by core.online.isOnline.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(startText.take(RECIPE_IMPORT_MAX_LENGTH)) }
    var busy by remember { mutableStateOf(false) }
    var done by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    if (done) return SbCard(padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Check, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                Text(t("Recipe filled in. Check it and save."), style = Sb.type.text)
            }
            Box(Modifier.heightIn(min = 44.dp).tap { done = false }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(t("Import another"), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = Sb.colors.muted)
            }
        }
    }
    SbCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Sparkles, null, Modifier.size(16.dp), tint = Sb.colors.accent)
                    SectionLabel(t("Import with AI"))
                }
                Text(t("Paste the text of a recipe website. The AI fills in the form below; check it before saving."), style = Sb.type.small, color = Sb.colors.muted)
            }
            SbField(
                text, { text = it.take(RECIPE_IMPORT_MAX_LENGTH) }, t("Import with AI"), placeholder = t("Paste recipe text here…"),
                singleLine = false, minLines = 4, maxLines = 12, enabled = !busy, showLabel = false,
                trailing = if (text.isNotEmpty()) null else ({
                    SbIconButton(Lucide.ClipboardPaste, t("recipes.paste"), { clipboard.getText()?.let { text = it.text.take(RECIPE_IMPORT_MAX_LENGTH) } }, tint = Sb.colors.muted, size = 44.dp, iconSize = 18.dp)
                }),
            )
            error?.let { InlineAlert(it) }
            if (!online) Text(t("recipes.importOffline"), style = Sb.type.small, color = Sb.colors.muted)
            TintButton(
                if (busy) t("Generating recipe…") else t("Generate recipe"), Lucide.Sparkles, Sb.colors.accent,
                {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            onDraft(core.api.call<ImportedRecipe>("POST", "/recipes/import", body("text" to text), readTimeoutSeconds = 120))
                            text = ""
                            done = true
                        } catch (failure: ApiException) {
                            error = if (failure.isOffline) t("app.needsConnection") else failure.userMessage()
                        } finally {
                            busy = false
                        }
                    }
                },
                Modifier.fillMaxWidth(), enabled = online && text.isNotBlank(), busy = busy,
            )
        }
    }
}
