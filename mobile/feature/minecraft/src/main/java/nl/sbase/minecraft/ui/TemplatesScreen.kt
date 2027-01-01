package nl.sbase.minecraft.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Box
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Zap
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.rememberOnline
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbCard
import nl.sbase.core.ui.SbFab
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minecraft.HOME
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.Template
import nl.sbase.minecraft.isValidSlug
import nl.sbase.minecraft.toServerSlug

@Composable
fun TemplatesScreen() {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val confirm = rememberConfirm()
    val api = rememberApi()
    val online = rememberOnline()
    val templates by rememberDoc(MinecraftDocs.templates)
    var starting by remember { mutableStateOf<Template?>(null) }
    SbScreen(t("Templates"), fab = { SbFab(Lucide.Plus, t("New Template"), { navigate("$HOME/templates/new") }) }) { room ->
        PullRefresh(templates.refreshing, { actions.refresh(MinecraftDocs.templates) }) {
            Loaded(templates, { actions.refresh(MinecraftDocs.templates) }) { rows ->
                LazyColumn(Modifier.padding(horizontal = 16.dp), contentPadding = room, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item("age") { LastKnown(templates) }
                    if (rows.isEmpty()) item("empty") { EmptyState(t("No templates yet."), icon = Lucide.Box) }
                    items(rows, { it.templateId }) { template ->
                        SbCard(Modifier.animateItem()) {
                            Row {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(template.name, style = Sb.type.title)
                                    EnginePills(template.engine, template.mcVersion)
                                }
                                SbIconButton(Lucide.Trash2, "${t("Delete")}: ${template.name}", {
                                    confirm(t("Delete this template?"), template.name) { actions.live { api.deleteTemplate(template.templateId) } }
                                }, tint = Sb.colors.muted, enabled = online, iconSize = 18.dp)
                            }
                            template.notes?.ifBlank { null }?.let { Text(it, Modifier.padding(top = 8.dp), style = Sb.type.small, color = Sb.colors.muted) }
                            SbButton(t("1-Click Speedrun"), { starting = template }, Modifier.padding(top = 12.dp).fillMaxWidth(), icon = Lucide.Zap, enabled = online)
                        }
                    }
                }
            }
        }
    }
    starting?.let { template -> SpeedrunSheet(template) { starting = null } }
}

/** Makes a fresh server from a template and starts it at once. */
@Composable
private fun SpeedrunSheet(template: Template, onClose: () -> Unit) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val api = rememberApi()
    var name by remember { mutableStateOf("${t("Speedrun")} ${Dates.today().let { "${it.dayOfMonth}-${it.monthValue}-${it.year}" }}") }
    var busy by remember { mutableStateOf(false) }
    val valid = isValidSlug(toServerSlug(name))
    SbSheet(onClose, title = t("1-Click Speedrun")) {
        Text("${template.name} · ${t("Start fresh world")}", style = Sb.type.text, color = Sb.colors.subtle)
        SbField(name, { name = it.take(64) }, t("Server name"), error = if (valid) null else t("minecraft.invalidSlug"))
        SbButton(t("Start"), {
            busy = true
            actions.live({ busy = false }) {
                val slug = api.speedrun(template.templateId, name)
                onClose()
                navigate("$HOME/$slug")
            }
        }, Modifier.fillMaxWidth(), ButtonKind.Primary, Lucide.Zap, enabled = valid, busy = busy)
    }
}
