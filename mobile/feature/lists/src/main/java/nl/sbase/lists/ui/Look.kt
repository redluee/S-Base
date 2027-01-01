package nl.sbase.lists.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Car
import com.composables.icons.lucide.Code
import com.composables.icons.lucide.Dumbbell
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Gift
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.GraduationCap
import com.composables.icons.lucide.Heart
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Leaf
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.PawPrint
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.Quote
import com.composables.icons.lucide.ShoppingCart
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Users
import com.composables.icons.lucide.Utensils
import com.composables.icons.lucide.Wallet
import com.composables.icons.lucide.Wrench
import com.composables.icons.lucide.Zap
import nl.sbase.core.ui.Sb
import nl.sbase.lists.Kind
import nl.sbase.lists.SList

/** `TODO_PALETTE` and `TODO_ICONS` of `backend/src/shared/todo.ts`. */
object ListLook {
    val colors = linkedMapOf(
        "coral" to Color(0xFFFF6B6B), "orange" to Color(0xFFFF9F43), "amber" to Color(0xFFFFD166), "lime" to Color(0xFFA3E635),
        "teal" to Color(0xFF2DD4BF), "sky" to Color(0xFF38BDF8), "blue" to Color(0xFF6C8CFF), "violet" to Color(0xFFA78BFA),
        "pink" to Color(0xFFF472B6), "slate" to Color(0xFF94A3B8),
    )
    val icons = linkedMapOf(
        "folder" to Lucide.Folder, "briefcase" to Lucide.Briefcase, "home" to Lucide.House, "heart" to Lucide.Heart,
        "dumbbell" to Lucide.Dumbbell, "book" to Lucide.BookOpen, "quote" to Lucide.Quote, "code" to Lucide.Code,
        "globe" to Lucide.Globe, "cart" to Lucide.ShoppingCart, "gift" to Lucide.Gift, "wallet" to Lucide.Wallet,
        "plane" to Lucide.Plane, "car" to Lucide.Car, "users" to Lucide.Users, "graduation" to Lucide.GraduationCap,
        "music" to Lucide.Music, "palette" to Lucide.Palette, "leaf" to Lucide.Leaf, "wrench" to Lucide.Wrench,
        "sparkles" to Lucide.Sparkles, "utensils" to Lucide.Utensils, "paw" to Lucide.PawPrint, "gamepad" to Lucide.Gamepad2,
        "camera" to Lucide.Camera, "lightbulb" to Lucide.Lightbulb, "zap" to Lucide.Zap,
    )
    fun color(name: String) = colors[name] ?: Color(0xFF00E3A4)
    fun icon(name: String) = icons[name] ?: Lucide.Folder
}

val SList.tone get() = ListLook.color(color)

@Composable
fun ListBadge(icon: String, color: Color, modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(modifier.size(size).background(color.copy(alpha = 0.16f), RoundedCornerShape(size * 0.28f)), contentAlignment = Alignment.Center) {
        Icon(ListLook.icon(icon), null, Modifier.size(size / 2), tint = color)
    }
}

/** Where a row sits in the card that the rows of a section form together. */
data class RowPlace(val isFirst: Boolean, val isLast: Boolean) {
    constructor(index: Int, count: Int) : this(index == 0, index == count - 1)
}

@Composable
fun RowPlace.shape(): Shape {
    val radius = Sb.colors.cardRadius
    return RoundedCornerShape(
        topStart = if (isFirst) radius else 0.dp, topEnd = if (isFirst) radius else 0.dp,
        bottomStart = if (isLast) radius else 0.dp, bottomEnd = if (isLast) radius else 0.dp,
    )
}

/** A small drawing per kind of list, `frontend/src/app/lists/shared/kind-art.tsx`. */
object KindArt {
    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}H${x + w - r}A$r $r 0 0 1 ${x + w} ${y + r}V${y + h - r}A$r $r 0 0 1 ${x + w - r} ${y + h}" +
            "H${x + r}A$r $r 0 0 1 $x ${y + h - r}V${y + r}A$r $r 0 0 1 ${x + r} ${y}Z"

    private fun dot(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun art(name: String, draw: ImageVector.Builder.() -> Unit) = lazy {
        ImageVector.Builder(name, 96.dp, 72.dp, 96f, 72f).apply(draw).build()
    }

    private val ink = SolidColor(Color.Black)

    private fun ImageVector.Builder.shape(path: String, fill: Float? = null, stroke: Float? = 2f, edge: Float = 1f) {
        addPath(
            addPathNodes(path), fill = if (fill != null) ink else null, fillAlpha = fill ?: 1f,
            stroke = if (stroke != null) ink else null, strokeAlpha = edge, strokeLineWidth = stroke ?: 0f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }

    private val wishlist by art("Wishlist") {
        shape(box(22f, 34f, 52f, 30f, 5f), 0.18f)
        shape(box(18f, 26f, 60f, 12f, 4f), 0.3f)
        shape("M48 26v38", stroke = 2.5f)
        shape("M48 26c-4-12-16-12-16-5 0 5 9 5 16 5Zm0 0c4-12 16-12 16-5 0 5-9 5-16 5Z")
        shape("M82 12l1.6 3.4 3.4 1.6-3.4 1.6L82 22l-1.6-3.4L77 17l3.4-1.6L82 12Z", 1f, null)
        shape(dot(12f, 30f, 2f), 0.6f, null)
    }
    private val checklist by art("Checklist") {
        shape(box(24f, 8f, 48f, 58f, 6f), 0.14f)
        shape(box(38f, 4f, 20f, 9f, 3f), 0.35f)
        shape("M32 26l3 3 5-6M32 40l3 3 5-6", stroke = 2.4f)
        shape(dot(36f, 55f, 4f))
        shape("M46 26h18M46 40h18M46 55h12", stroke = 2.4f)
    }
    private val collection by art("Collection") {
        group(rotate = 8f, pivotX = 53f, pivotY = 28f) { shape(box(30f, 8f, 46f, 40f, 6f), 0.12f, edge = 0.5f) }
        group(rotate = -6f, pivotX = 45f, pivotY = 34f) { shape(box(22f, 14f, 46f, 40f, 6f), 0.2f) }
        shape("M33 30c0-4 2-6 5-6M45 30c0-4 2-6 5-6", stroke = 2.6f)
        shape(dot(36f, 32f, 3f), 1f)
        shape(dot(48f, 32f, 3f), 1f)
        shape("M32 46h22M32 52h14", stroke = 2.4f)
    }

    fun of(kind: String): ImageVector = when (kind) {
        Kind.WISHLIST -> wishlist
        Kind.CHECKLIST -> checklist
        else -> collection
    }
}
