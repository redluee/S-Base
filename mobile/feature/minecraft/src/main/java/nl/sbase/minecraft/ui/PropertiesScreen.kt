package nl.sbase.minecraft.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Save
import kotlinx.coroutines.delay
import kotlinx.serialization.json.put
import nl.sbase.core.text.t
import nl.sbase.core.ui.EmptyState
import nl.sbase.core.ui.Loaded
import nl.sbase.core.ui.Motion
import nl.sbase.core.ui.Poll
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.rememberActions
import nl.sbase.core.ui.rememberDoc
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.rememberOnline
import nl.sbase.minecraft.Input
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.PROPERTIES
import nl.sbase.minecraft.Section
import nl.sbase.minecraft.customKeys

internal const val CUSTOM = "custom"

/**
 * All of `server.properties`. Switches are saved at once, typed text with the button. While the server runs only the
 * lines that it can take over immediately may be changed.
 */
@Composable
fun PropertiesScreen(slug: String) {
    val actions = rememberActions()
    val haptics = rememberHaptics()
    val api = rememberApi()
    val online = rememberOnline()
    val stored by rememberDoc(MinecraftDocs.properties(slug))
    val server by rememberDoc(MinecraftDocs.server(slug))
    val status by rememberDoc(MinecraftDocs.status(slug))
    Poll(10_000, MinecraftDocs.status(slug))
    /** What differs from the server; null for a line that is removed. */
    val edits = remember { mutableStateMapOf<String, String?>() }
    var javaArgs by remember { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var saved by remember { mutableIntStateOf(0) }
    val running = status.data?.online == true

    fun change(key: String, value: String?) {
        if (value == stored.data?.get(key)) edits.remove(key) else edits[key] = value
    }

    fun now(key: String, value: String) {
        edits[key] = value
        haptics.tick()
        actions.live({ edits.remove(key) }) { api.setProperties(slug, mapOf(key to value)) }
    }

    val broken = PROPERTIES.any { property -> edits[property.key]?.let { property.brokenLimit(it) } != null }
    // Switches send themselves; the button is for what was typed.
    val changed = edits.keys.any { key -> PROPERTIES.none { it.key == key && it.input !is Input.Text && it.input !is Input.Number } } || javaArgs != null
    fun save() {
        val sent = edits.toMap()
        val line = javaArgs
        saving = true
        actions.live({ saving = false }) {
            if (sent.isNotEmpty()) api.setProperties(slug, sent)
            if (line != null && !running) api.setJavaArgs(slug, line)
            sent.forEach { (key, value) -> if (edits[key] == value) edits.remove(key) }
            javaArgs = null
            saved++
            haptics.confirm()
        }
    }
    LaunchedEffect(saved) {
        if (saved == 0) return@LaunchedEffect
        delay(3_500)
        saved = 0
    }
    val list = rememberLazyListState()
    val below by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val button: @Composable (Modifier) -> Unit = { McButton(t("Save Properties"), ::save, it.fillMaxWidth(), icon = Lucide.Save, enabled = online && !broken && stored.data != null, busy = saving) }

    SbScreen(t("Properties"), bottom = {
        // The button of the page is at the top; what is typed further down needs one in reach.
        AnimatedVisibility(changed && below, enter = expandVertically(tween(200, easing = Motion.Out)), exit = shrinkVertically(tween(150, easing = Motion.Out))) {
            button(Modifier.imePadding().navigationBarsPadding().padding(16.dp))
        }
    }) { room ->
        Loaded(stored, { actions.refresh(MinecraftDocs.properties(slug)) }) { data ->
            val shown = data.toMutableMap().apply { edits.forEach { (key, value) -> if (value == null) remove(key) else put(key, value) } }
            fun matches(key: String, label: String) = query.isBlank() ||
                listOf(key, label, t(label), shown[key].orEmpty()).any { it.contains(query.trim(), ignoreCase = true) }

            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), list, PaddingValues(top = 16.dp, bottom = room.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                item("head") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("$slug/server.properties", style = monoText(12), color = Tw.zinc400)
                        if (saved > 0) SavedPill()
                        button(Modifier)
                    }
                }
                if (!online || stored.error?.isOffline == true) item("age") { LastKnown(stored) }
                if (running) item("running") { RunningBanner() }
                item("filter") { Filter(section, { section = it }, customKeys(shown).size, query) { query = it } }
                for (one in Section.entries.filter { section == null || section == it.name }) {
                    val rows = PROPERTIES.filter { it.section == one && matches(it.key, it.label) }
                    val memory = one == Section.Performance && server.data != null && matches("javaArgs", "RAM Allocation")
                    if (rows.isEmpty() && !memory) continue
                    item(one.name) {
                        SectionCard(one) {
                            if (memory) Box(Modifier.fillMaxWidth().well(0.3f, Mc.edge).padding(16.dp)) {
                                MemoryPicker(javaArgs ?: server.data!!.javaArgs.orEmpty(), server.data!!.engine, { javaArgs = it }, enabled = online && !running)
                            }
                            for (property in rows) {
                                val typed = property.input is Input.Text || property.input is Input.Number
                                PropertyInput(
                                    property, property.valueIn(shown), { if (typed) change(property.key, it) else now(property.key, it) }, online && (!running || property.live),
                                    if (property.live) Lock.Live else if (running) Lock.Stop else null,
                                )
                            }
                        }
                    }
                }
                if (section == null || section == CUSTOM) item(CUSTOM) {
                    CustomCard(customKeys(shown).filter { matches(it, it) }, customKeys(shown).size, shown, online && !running, if (running) Lock.Stop else null, ::change)
                }
                if (query.isNotBlank() && PROPERTIES.none { matches(it.key, it.label) } && customKeys(shown).none { matches(it, it) }) item("none") {
                    EmptyState(t("minecraft.app.nothingFound"))
                }
                if (query.isBlank() && section == null) item("danger") { DangerCard(slug, server.data, online) }
            }
        }
    }
}
