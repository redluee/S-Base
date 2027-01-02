package nl.sbase.minecraft.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Box
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Zap
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.PullRefresh
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.SbIconButton
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberConfirm
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberOnline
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
    SbScreen(t("Templates")) { room ->
        PullRefresh(templates.refreshing, { actions.refresh(MinecraftDocs.templates) }) {
            Loaded(templates, { actions.refresh(MinecraftDocs.templates) }) { rows ->
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(top = 16.dp, bottom = room.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    item("new") { Row { McButton(t("New Template"), { navigate("$HOME/templates/new") }, icon = Lucide.Plus) } }
                    if (!online || templates.error?.isOffline == true) item("age") { LastKnown(templates) }
                    if (rows.isEmpty()) item("empty") { NothingHere(Lucide.Box, t("No templates yet.")) }
                    items(rows, { it.templateId }) { template ->
                        TemplateCard(template, online, Modifier.animateItem(), { starting = template }) {
                            confirm(t("Delete this template?"), template.name) { actions.live { api.deleteTemplate(template.templateId) } }
                        }
                    }
                }
            }
        }
    }
    starting?.let { template -> SpeedrunDialog(template) { starting = null } }
}

@Composable
private fun TemplateCard(template: Template, online: Boolean, modifier: Modifier, onStart: () -> Unit, onDelete: () -> Unit) = Panel(modifier, 20.dp) {
    Row {
        Column(Modifier.weight(1f).padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            Text(template.name, Modifier.semantics { heading() }, style = Sb.type.heading.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold), color = Tw.zinc100)
            EngineTags(template.engine, template.mcVersion)
        }
        SbIconButton(Lucide.Trash2, "${t("Delete")}: ${template.name}", onDelete, tint = Tw.red400, enabled = online, size = 44.dp, iconSize = 16.dp)
    }
    template.notes?.ifBlank { null }?.let { Text(it, Modifier.padding(bottom = 24.dp), style = Sb.type.text, color = Tw.zinc400, maxLines = 3, overflow = TextOverflow.Ellipsis) }
    McButton(t("1-Click Speedrun"), onStart, Modifier.fillMaxWidth(), icon = Lucide.Zap, enabled = online)
}

/** Makes a fresh server from a template and starts it at once. */
@Composable
private fun SpeedrunDialog(template: Template, onClose: () -> Unit) {
    val navigate = LocalNavigate.current
    val actions = rememberActions()
    val api = rememberApi()
    var name by remember { mutableStateOf("${t("Speedrun")} ${Dates.today().let { "${it.dayOfMonth}-${it.monthValue}-${it.year}" }}") }
    var busy by remember { mutableStateOf(false) }
    val valid = isValidSlug(toServerSlug(name))
    McDialog(t("1-Click Speedrun"), onClose, Lucide.Zap) {
        Text(t("Start fresh world"), style = Sb.type.text, color = Tw.zinc400)
        SbField(name, { name = it.take(64) }, t("Server name"), error = if (valid) null else t("minecraft.invalidSlug"))
        Line(Mc.edge)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.End)) {
            SbButton(t("Cancel"), onClose, kind = ButtonKind.Outline)
            McButton(t("Start"), {
                busy = true
                actions.live({ busy = false }) {
                    val slug = api.speedrun(template.templateId, name)
                    onClose()
                    navigate("$HOME/$slug")
                }
            }, icon = Lucide.Zap, enabled = valid, busy = busy)
        }
    }
}
