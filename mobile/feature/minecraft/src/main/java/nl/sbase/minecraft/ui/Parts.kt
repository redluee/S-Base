package nl.sbase.minecraft.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import nl.sbase.core.app.LocalCore
import nl.sbase.core.store.DocState
import nl.sbase.core.text.t
import nl.sbase.core.ui.Dates
import nl.sbase.core.ui.LastKnown
import nl.sbase.core.ui.Pill
import nl.sbase.core.ui.ProgressBar
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbField
import nl.sbase.core.ui.Segmented
import nl.sbase.core.ui.SelectField
import nl.sbase.core.ui.momentText
import nl.sbase.core.ui.rememberDoc
import nl.sbase.minecraft.Identity
import nl.sbase.minecraft.MinecraftApi
import nl.sbase.minecraft.MinecraftDocs
import nl.sbase.minecraft.cleanTypedSlug

internal val Running = Color(0xFF85D269)
internal val Fabric = Color(0xFFFBBF24)

@Composable
internal fun rememberApi(): MinecraftApi = LocalCore.current.let { core -> remember(core) { MinecraftApi(core) } }

/** Without a connection: how old the state on the screen is, and why the buttons do nothing. */
@Composable
internal fun LastKnown(state: DocState<*>, modifier: Modifier = Modifier) = LastKnown(state, t("minecraft.app.needsConnection"), modifier)

internal fun stamp(value: String?): String = Dates.moment(value)?.let(::momentText) ?: "–"

@Composable
internal fun StatusPill(online: Boolean, text: String = t(if (online) "Online" else "Offline")) {
    val color = if (online) Running else Sb.colors.muted
    Row(
        Modifier.background(color.copy(alpha = 0.14f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(online)
        Text(text, style = Sb.type.small, color = color)
    }
}

@Composable
internal fun StatusDot(online: Boolean) {
    val pulse = if (online && !Sb.reducedMotion) {
        val alpha by rememberInfiniteTransition(label = "dot").animateFloat(1f, 0.35f, infiniteRepeatable(tween(1_100), RepeatMode.Reverse), label = "dot")
        alpha
    } else 1f
    Box(Modifier.size(7.dp).graphicsLayer { alpha = pulse }.background(if (online) Running else Sb.colors.muted, CircleShape))
}

@Composable
internal fun EnginePills(engine: String, version: String) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Pill(t(if (engine == "fabric") "Fabric" else "Vanilla"), color = if (engine == "fabric") Fabric else Running)
    if (version.isNotEmpty()) Pill("v$version")
}

@Composable
internal fun IdentityFields(identity: Identity, onChange: (Identity) -> Unit) {
    SbField(
        identity.name, { onChange(identity.named(it.take(64))) }, t("Server name"), placeholder = t("Mijn Minecraft Server"),
        keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
    SbField(
        identity.slug, { onChange(identity.slugged(it)) }, t("Server slug"), placeholder = t("mijn-server"),
        error = if (identity.slug.isNotEmpty() && cleanTypedSlug(identity.slug).length < 3) t("3-32 tekens (alleen kleine letters, cijfers en koppeltekens)") else null,
        hint = t("Slug must be 3-32 chars, lowercase, hyphens only."),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
    )
}

/** The newest version is chosen until the user picks one. Without the list a version can be typed. */
@Composable
internal fun VersionAndEngine(version: String, onVersion: (String) -> Unit, engine: String, onEngine: (String) -> Unit) {
    val versions by rememberDoc(MinecraftDocs.versions)
    val list = versions.data.orEmpty()
    LaunchedEffect(list) { if (version.isEmpty()) list.firstOrNull()?.let(onVersion) }
    if (list.isNotEmpty()) SelectField(version, (if (version in list || version.isEmpty()) list else listOf(version) + list).map { it to it }, onVersion, t("Game version"))
    else SbField(
        version, { onVersion(it.trim().take(32)) }, t("Game version"), placeholder = "1.21.1",
        hint = if (versions.isLoading) t("minecraft.app.loading") else t("minecraft.app.versionsMissing"),
        keyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t("Engine"), style = Sb.type.label, color = Sb.colors.muted)
        Segmented(listOf("vanilla" to t("Vanilla"), "fabric" to t("Fabric")), engine, onEngine)
    }
}

/** "2 van 3 · Engine en versie", with a line that grows. */
@Composable
internal fun WizardHeader(step: Int, titles: List<String>) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row {
            Text(titles[step], Modifier.weight(1f), style = Sb.type.title)
            Text(t("minecraft.app.step", "step" to step + 1, "count" to titles.size), style = Sb.type.small, color = Sb.colors.muted)
        }
        ProgressBar((step + 1f) / titles.size)
    }
}
