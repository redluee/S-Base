package nl.sbase.photos

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Upload
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.Sb
import nl.sbase.core.ui.SbScreen
import nl.sbase.core.ui.Tw
import nl.sbase.core.ui.tap
import nl.sbase.photos.upload.UploadPill
import nl.sbase.photos.upload.UploadSheet

enum class PhotosTab(val key: String, val path: String) {
    Timeline("photos.timeline", "/photos"), People("photos.people", "/photos/people"), Map("photos.map", "/photos/map"),
    Favorites("photos.favorites", "/photos/favorites"), Trash("photos.trash", "/photos/trash"),
}

/**
 * The frame of every page of this module: what is being uploaded floats over it, and [content] gets the navigation to put above
 * what scrolls.
 */
@Composable
fun PhotosPage(
    title: String, tab: PhotosTab?, modifier: Modifier = Modifier, query: String = "", startUpload: Boolean = false, eventId: String? = null, selecting: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable BoxScope.(padding: PaddingValues, nav: @Composable () -> Unit) -> Unit,
) {
    var uploading by rememberSaveable { mutableStateOf(startUpload) }
    SbScreen(title, modifier, actions = actions, maxWidth = 1100.dp) { padding ->
        Box(Modifier.fillMaxSize()) {
            content(PaddingValues(bottom = padding.calculateBottomPadding() + 72.dp)) { PhotosNav(tab, query) { uploading = true } }
            if (!selecting) UploadPill({ uploading = true }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp))
        }
    }
    if (uploading) UploadSheet({ uploading = false }, eventId)
}

/** `shared/photos-nav.tsx` */
@Composable
private fun PhotosNav(active: PhotosTab?, query: String, onUpload: () -> Unit) {
    val navigate = LocalNavigate.current
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp)) {
        val scroll = rememberScrollState()
        LaunchedEffect(active) { if (active == PhotosTab.Trash) scroll.scrollTo(scroll.maxValue) }
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 16.dp), Arrangement.spacedBy(2.dp)) {
            for (tab in PhotosTab.entries) {
                val here = tab == active
                val shape = RoundedCornerShape(10.dp)
                Box(
                    Modifier.heightIn(min = 44.dp).clip(shape).background(if (here) Sb.colors.raised else Color.Transparent)
                        .tap(role = Role.Tab, shape = shape, scale = 1f) { navigate(tab.path) }.semantics { selected = here }.padding(horizontal = 10.dp),
                    Alignment.Center,
                ) { Text(t(tab.key), style = Sb.type.text.copy(fontWeight = FontWeight.Medium), color = if (here) Color.White else Tw.zinc300, maxLines = 1) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            SearchBox(query, Modifier.weight(1f))
            ActionButton(t("photos.upload"), onUpload, tone = Tone.Primary, icon = Lucide.Upload)
        }
    }
}

@Composable
private fun SearchBox(start: String, modifier: Modifier) {
    val navigate = LocalNavigate.current
    val focus = LocalFocusManager.current
    var text by rememberSaveable(start) { mutableStateOf(start) }
    val style = Sb.type.text.copy(fontSize = 16.sp, color = Color.White)
    BasicTextField(
        text, { text = it.take(200) }, modifier.semantics { contentDescription = t("photos.search") }, singleLine = true, textStyle = style, cursorBrush = SolidColor(Sb.colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            focus.clearFocus()
            if (text.trim() != start || start.isEmpty()) navigate("/photos/search?q=${urlPart(text.trim())}")
        }),
        decorationBox = { field ->
            Row(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 14.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(Lucide.Search, null, Modifier.size(18.dp), tint = Tw.zinc400)
                Box(Modifier.weight(1f)) {
                    if (text.isEmpty()) Text(t("photos.searchPlaceholder"), style = style, color = Tw.zinc400, maxLines = 1, softWrap = false)
                    field()
                }
            }
        },
    )
}
