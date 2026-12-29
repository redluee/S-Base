package nl.sbase.momenten.ui

import android.content.Context
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Icons {
    private fun stroke(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = addPathNodes(path),
            pathFillType = PathFillType.NonZero,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        .build()

    private const val CLOUD = "M7 18a4.5 4.5 0 0 1-.5-9A6 6 0 0 1 18 10a4 4 0 0 1 0 8z"

    val cloudDone by lazy { stroke("cloudDone", CLOUD + "M9.5 13l2 2 3.5-3.5") }
    val cloudUp by lazy { stroke("cloudUp", CLOUD + "M12 15v-5M9.8 12l2.2-2.2 2.2 2.2") }
    val cloudPause by lazy { stroke("cloudPause", CLOUD + "M10.3 11v4M13.7 11v4") }
    val cloudAlert by lazy { stroke("cloudAlert", CLOUD + "M12 9.5v3.5M12 15.5v.2") }
    val folder by lazy { stroke("folder", "M3 6h6l2 2h10v11H3z") }
    val tune by lazy { stroke("tune", "M4 7h9M17 7h3M4 17h3M11 17h9M15 4.5v5M9 14.5v5") }
    val check by lazy { stroke("check", "M5 12.5l4.5 4.5L19 7.5") }
    val chevron by lazy { stroke("chevron", "M9 5l7 7-7 7") }
    val picture by lazy { stroke("picture", "M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15.5 8.5v.2") }
    val qr by lazy { stroke("qr", "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 18h2v2h-2zM18 14h2M14 20h1") }
}

/** Loads a small preview of a MediaStore item. Replaceable so screens can be rendered without a phone. */
fun interface Thumbnails {
    suspend fun load(context: Context, uri: String): ImageBitmap?
}

/** The platform decoder handles HEIC and videos; when it cannot, the caller shows a placeholder. */
private class SystemThumbnails : Thumbnails {
    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 / 1024
    }

    override suspend fun load(context: Context, uri: String): ImageBitmap? = cache.get(uri) ?: withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.loadThumbnail(Uri.parse(uri), Size(256, 256), null).asImageBitmap() }
            .getOrNull()?.also { cache.put(uri, it) }
    }
}

val LocalThumbnails = staticCompositionLocalOf<Thumbnails> { SystemThumbnails() }

@Composable
fun Thumbnail(uri: String?, description: String?, shape: Shape, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val context = LocalContext.current
    val loader = LocalThumbnails.current
    val image by produceState<ImageBitmap?>(null, uri) { value = uri?.let { loader.load(context, it) } }
    val labelled = if (description != null) modifier.semantics { contentDescription = description } else modifier
    Box(
        labelled.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = alpha)
        } else {
            Icon(Icons.picture, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** A scrolling page with the large title of the mockup. */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 20.dp)) {
            if (header != null) Box(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 16.dp)) { header() }
            Text(
                title,
                Modifier.padding(horizontal = 8.dp).semantics { heading() },
                fontSize = 36.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Medium,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                Modifier.padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    padding: PaddingValues = PaddingValues(20.dp),
    shape: Shape = RoundedCornerShape(28.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = shape, color = color) {
        Column(Modifier.padding(padding), content = content)
    }
}

/** Rows that belong together: rounded as one block, separated by hairline gaps. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
fun GroupRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .then(modifier)
                .heightIn(min = 76.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(subtitle, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    GroupRow(
        title,
        subtitle,
        modifier = Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        trailing = { Switch(checked, null, Modifier.clearAndSetSemantics {}, enabled = enabled) },
    )
}

@Composable
fun BigButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    height: Dp = 56.dp,
) {
    Button(onClick, modifier.fillMaxWidth().defaultMinSize(minHeight = height), enabled = enabled, colors = colors) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun tonalColors() = ButtonDefaults.buttonColors(
    containerColor = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
)
