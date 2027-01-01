package nl.sbase.dashboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.composables.icons.lucide.ImageOff
import com.composables.icons.lucide.ImagePlus
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.SunMedium
import java.io.File
import nl.sbase.core.app.LocalCore
import nl.sbase.core.text.t
import nl.sbase.core.ui.ButtonKind
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbButton
import nl.sbase.core.ui.SbSheet
import nl.sbase.core.ui.rememberFilePicker
import nl.sbase.core.ui.rememberHaptics
import nl.sbase.core.ui.tap
import nl.sbase.dashboard.Cover
import nl.sbase.dashboard.CoverPhoto
import nl.sbase.dashboard.CoverStore
import nl.sbase.dashboard.R

private val Centre = BiasAlignment(0f, -0.24f)

private fun model(photo: CoverPhoto, file: File?): Any? = when (photo) {
    CoverPhoto.Default -> R.drawable.dashboard_cover
    CoverPhoto.Own -> file
    CoverPhoto.None -> null
}

/** The photo behind the greeting, fading into the black of the page so text on it stays readable. */
@Composable
internal fun CoverView(store: CoverStore, modifier: Modifier = Modifier, faded: Boolean = true) {
    val cover = store.cover
    val image = model(cover.photo, store.file(cover)) ?: return Box(modifier)
    Box(modifier.clipToBounds()) {
        AsyncImage(
            image, null,
            Modifier.fillMaxSize().then(if (cover.blur > 0) Modifier.blur((cover.blur / 2f).dp).graphicsLayer(scaleX = 1.12f, scaleY = 1.12f) else Modifier),
            alignment = Centre, contentScale = ContentScale.Crop,
        )
        if (cover.brightness < 100) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - cover.brightness / 100f)))
        if (faded) Box(
            Modifier.fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent)))
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.4f to Color.Black.copy(alpha = 0.28f), 1f to Color.Black)),
        )
    }
}

@Composable
internal fun CoverSheet(store: CoverStore, onClose: () -> Unit) {
    val cover = store.cover
    val haptics = rememberHaptics()
    val picker = rememberFilePicker { store.use(it) }
    val own = store.file(cover)
    fun choose(photo: CoverPhoto) {
        haptics.tick()
        store.save(cover.copy(photo = photo))
    }
    SbSheet(onClose, title = t("dashboard.cover.title")) {
        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black)) { CoverView(store, Modifier.fillMaxSize(), faded = false) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            val each = Modifier.weight(1f)
            Choice(t("dashboard.cover.default"), cover.photo == CoverPhoto.Default, each, R.drawable.dashboard_cover) { choose(CoverPhoto.Default) }
            Choice(t("dashboard.cover.none"), cover.photo == CoverPhoto.None, each, null, Lucide.ImageOff) { choose(CoverPhoto.None) }
            if (own != null) Choice(t("dashboard.app.coverOwn"), cover.photo == CoverPhoto.Own, each, own) { choose(CoverPhoto.Own) }
            Choice(t("dashboard.cover.upload"), false, each, null, Lucide.ImagePlus) { picker.photo() }
        }
        if (cover.photo != CoverPhoto.None) {
            Amount(t("dashboard.cover.blur"), cover.blur, Cover.MAX_BLUR) { store.save(store.cover.copy(blur = it)) }
            Amount(t("dashboard.cover.brightness"), cover.brightness, 100) { store.save(store.cover.copy(brightness = it)) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(t("dashboard.app.coverOnly"), Modifier.weight(1f), style = Sb.type.small, color = Sb.colors.muted)
            SbButton(t("dashboard.cover.reset"), store::reset, kind = ButtonKind.Ghost, icon = Lucide.RotateCcw, compact = true)
        }
    }
}

@Composable
private fun Choice(name: String, chosen: Boolean, modifier: Modifier, image: Any?, icon: ImageVector = Lucide.SunMedium, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.tap(shape = shape, onTap = onClick).semantics { selected = chosen }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(Sb.colors.raised).border(if (chosen) 2.dp else 1.dp, if (chosen) Sb.colors.accent else Sb.colors.line, shape),
            Alignment.Center,
        ) {
            if (image != null) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(icon, null, Modifier.size(24.dp), tint = Sb.colors.muted)
        }
        Text(name, style = Sb.type.label, color = if (chosen) Sb.colors.text else Sb.colors.muted, maxLines = 1)
    }
}

@Composable
private fun Amount(name: String, value: Int, highest: Int, onChange: (Int) -> Unit) = Column {
    var shown by remember(value) { mutableStateOf(value.toFloat()) }
    Row {
        Text(name, Modifier.weight(1f), style = Sb.type.label)
        Text("${shown.toInt()}${if (highest == 100) "%" else ""}", style = Sb.type.label, color = Sb.colors.muted)
    }
    Slider(
        shown, {
            shown = it
            onChange(it.toInt())
        },
        Modifier.semantics { contentDescription = name }, valueRange = 0f..highest.toFloat(),
        colors = SliderDefaults.colors(thumbColor = Sb.colors.accent, activeTrackColor = Sb.colors.accent, inactiveTrackColor = Sb.colors.raised),
    )
}
