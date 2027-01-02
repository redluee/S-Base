package nl.sbase.core.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide

/*
 * Icons that look different in the Lucide of the icon library than in the one of the web app. Import them from here instead of
 * from .
 */

private fun icon(name: String, vararg paths: String): Lazy<ImageVector> = lazy {
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (path in paths) addPath(
            addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()
}

private val alignLeftIcon by icon(
    "AlignLeft",
    "M21 5H3",
    "M15 12H3",
    "M17 19H3",
)
val Lucide.AlignLeft: ImageVector get() = alignLeftIcon

private val batteryChargingIcon by icon(
    "BatteryCharging",
    "m11 7-3 5h4l-3 5",
    "M14.856 6H16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.935",
    "M22 14v-4",
    "M5.14 18H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2.936",
)
val Lucide.BatteryCharging: ImageVector get() = batteryChargingIcon

private val bellIcon by icon(
    "Bell",
    "M10.268 21a2 2 0 0 0 3.464 0",
    "M3.262 15.326A1 1 0 0 0 4 17h16a1 1 0 0 0 .74-1.673C19.41 13.956 18 12.499 18 8A6 6 0 0 0 6 8c0 4.499-1.411 5.956-2.738 7.326",
)
val Lucide.Bell: ImageVector get() = bellIcon

private val bookmarkIcon by icon(
    "Bookmark",
    "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z",
)
val Lucide.Bookmark: ImageVector get() = bookmarkIcon

private val bookmarkCheckIcon by icon(
    "BookmarkCheck",
    "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z",
    "m9 10 2 2 4-4",
)
val Lucide.BookmarkCheck: ImageVector get() = bookmarkCheckIcon

private val bookmarkPlusIcon by icon(
    "BookmarkPlus",
    "M12 7v6",
    "M15 10H9",
    "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z",
)
val Lucide.BookmarkPlus: ImageVector get() = bookmarkPlusIcon

private val bookmarkXIcon by icon(
    "BookmarkX",
    "m14.5 7.5-5 5",
    "M17 3a2 2 0 0 1 2 2v15a1 1 0 0 1-1.496.868l-4.512-2.578a2 2 0 0 0-1.984 0l-4.512 2.578A1 1 0 0 1 5 20V5a2 2 0 0 1 2-2z",
    "m9.5 7.5 5 5",
)
val Lucide.BookmarkX: ImageVector get() = bookmarkXIcon

private val building2Icon by icon(
    "Building2",
    "M10 12h4",
    "M10 8h4",
    "M14 21v-3a2 2 0 0 0-4 0v3",
    "M6 10H4a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-2",
    "M6 21V5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v16",
)
val Lucide.Building2: ImageVector get() = building2Icon

private val chartNoAxesColumnIcon by icon(
    "ChartNoAxesColumn",
    "M5 21v-6",
    "M12 21V3",
    "M19 21V9",
)
val Lucide.ChartNoAxesColumn: ImageVector get() = chartNoAxesColumnIcon

private val circleUserRoundIcon by icon(
    "CircleUserRound",
    "M17.925 20.056a6 6 0 0 0-11.851.001",
    "M8 11a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
    "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
)
val Lucide.CircleUserRound: ImageVector get() = circleUserRoundIcon

private val combineIcon by icon(
    "Combine",
    "M14 3a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1",
    "M19 3a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1",
    "m7 15 3 3",
    "m7 21 3-3H5a2 2 0 0 1-2-2v-2",
    "M15 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1 -1 1h-5a1 1 0 0 1 -1 -1v-5a1 1 0 0 1 1 -1z",
    "M4 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1 -1 1h-5a1 1 0 0 1 -1 -1v-5a1 1 0 0 1 1 -1z",
)
val Lucide.Combine: ImageVector get() = combineIcon

private val cpuIcon by icon(
    "Cpu",
    "M12 20v2",
    "M12 2v2",
    "M17 20v2",
    "M17 2v2",
    "M2 12h2",
    "M2 17h2",
    "M2 7h2",
    "M20 12h2",
    "M20 17h2",
    "M20 7h2",
    "M7 20v2",
    "M7 2v2",
    "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z",
    "M9 8h6a1 1 0 0 1 1 1v6a1 1 0 0 1 -1 1h-6a1 1 0 0 1 -1 -1v-6a1 1 0 0 1 1 -1z",
)
val Lucide.Cpu: ImageVector get() = cpuIcon

private val dumbbellIcon by icon(
    "Dumbbell",
    "M17.596 12.768a2 2 0 1 0 2.829-2.829l-1.768-1.767a2 2 0 0 0 2.828-2.829l-2.828-2.828a2 2 0 0 0-2.829 2.828l-1.767-1.768a2 2 0 1 0-2.829 2.829z",
    "m2.5 21.5 1.4-1.4",
    "m20.1 3.9 1.4-1.4",
    "M5.343 21.485a2 2 0 1 0 2.829-2.828l1.767 1.768a2 2 0 1 0 2.829-2.829l-6.364-6.364a2 2 0 1 0-2.829 2.829l1.768 1.767a2 2 0 0 0-2.828 2.829z",
    "m9.6 14.4 4.8-4.8",
)
val Lucide.Dumbbell: ImageVector get() = dumbbellIcon

private val fileArchiveIcon by icon(
    "FileArchive",
    "M13.659 22H18a2 2 0 0 0 2-2V8a2.4 2.4 0 0 0-.706-1.706l-3.588-3.588A2.4 2.4 0 0 0 14 2H6a2 2 0 0 0-2 2v11.5",
    "M14 2v5a1 1 0 0 0 1 1h5",
    "M8 12v-1",
    "M8 18v-2",
    "M8 7V6",
    "M6 20a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
)
val Lucide.FileArchive: ImageVector get() = fileArchiveIcon

private val fileInputIcon by icon(
    "FileInput",
    "M4 11V4a2 2 0 0 1 2-2h8a2.4 2.4 0 0 1 1.706.706l3.588 3.588A2.4 2.4 0 0 1 20 8v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-1",
    "M14 2v5a1 1 0 0 0 1 1h5",
    "M2 15h10",
    "m9 18 3-3-3-3",
)
val Lucide.FileInput: ImageVector get() = fileInputIcon

private val flagIcon by icon(
    "Flag",
    "M4 22V4a1 1 0 0 1 .4-.8A6 6 0 0 1 8 2c3 0 5 2 7.333 2q2 0 3.067-.8A1 1 0 0 1 20 4v10a1 1 0 0 1-.4.8A6 6 0 0 1 16 16c-3 0-5-2-8-2a6 6 0 0 0-4 1.528",
)
val Lucide.Flag: ImageVector get() = flagIcon

private val giftIcon by icon(
    "Gift",
    "M12 7v14",
    "M20 11v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8",
    "M7.5 7a1 1 0 0 1 0-5A4.8 8 0 0 1 12 7a4.8 8 0 0 1 4.5-5 1 1 0 0 1 0 5",
    "M4 7h16a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-16a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1z",
)
val Lucide.Gift: ImageVector get() = giftIcon

private val gitBranchIcon by icon(
    "GitBranch",
    "M15 6a9 9 0 0 0-9 9V3",
    "M15 6a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
    "M3 18a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
)
val Lucide.GitBranch: ImageVector get() = gitBranchIcon

private val heartIcon by icon(
    "Heart",
    "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
)
val Lucide.Heart: ImageVector get() = heartIcon

private val heartHandshakeIcon by icon(
    "HeartHandshake",
    "M19.414 14.414C21 12.828 22 11.5 22 9.5a5.5 5.5 0 0 0-9.591-3.676.6.6 0 0 1-.818.001A5.5 5.5 0 0 0 2 9.5c0 2.3 1.5 4 3 5.5l5.535 5.362a2 2 0 0 0 2.879.052 2.12 2.12 0 0 0-.004-3 2.124 2.124 0 1 0 3-3 2.124 2.124 0 0 0 3.004 0 2 2 0 0 0 0-2.828l-1.881-1.882a2.41 2.41 0 0 0-3.409 0l-1.71 1.71a2 2 0 0 1-2.828 0 2 2 0 0 1 0-2.828l2.823-2.762",
)
val Lucide.HeartHandshake: ImageVector get() = heartHandshakeIcon

private val heartPulseIcon by icon(
    "HeartPulse",
    "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
    "M3.22 13H9.5l.5-1 2 4.5 2-7 1.5 3.5h5.27",
)
val Lucide.HeartPulse: ImageVector get() = heartPulseIcon

private val imagesIcon by icon(
    "Images",
    "m22 11-1.296-1.296a2.4 2.4 0 0 0-3.408 0L11 16",
    "M4 8a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2",
    "M12 7a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
    "M10 2h10a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z",
)
val Lucide.Images: ImageVector get() = imagesIcon

private val landmarkIcon by icon(
    "Landmark",
    "M10 18v-7",
    "M11.119 2.205a2 2 0 0 1 1.762 0l7.84 3.846A.5.5 0 0 1 20.5 7h-17a.5.5 0 0 1-.22-.949z",
    "M14 18v-7",
    "M18 18v-7",
    "M3 22h18",
    "M6 18v-7",
)
val Lucide.Landmark: ImageVector get() = landmarkIcon

private val layersIcon by icon(
    "Layers",
    "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
    "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
    "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17",
)
val Lucide.Layers: ImageVector get() = layersIcon

private val listIcon by icon(
    "List",
    "M3 5h.01",
    "M3 12h.01",
    "M3 19h.01",
    "M8 5h13",
    "M8 12h13",
    "M8 19h13",
)
val Lucide.List: ImageVector get() = listIcon

private val listChecksIcon by icon(
    "ListChecks",
    "M13 5h8",
    "M13 12h8",
    "M13 19h8",
    "m3 17 2 2 4-4",
    "m3 7 2 2 4-4",
)
val Lucide.ListChecks: ImageVector get() = listChecksIcon

private val listFilterIcon by icon(
    "ListFilter",
    "M2 5h20",
    "M6 12h12",
    "M9 19h6",
)
val Lucide.ListFilter: ImageVector get() = listFilterIcon

private val listOrderedIcon by icon(
    "ListOrdered",
    "M11 5h10",
    "M11 12h10",
    "M11 19h10",
    "M4 4h1v5",
    "M4 9h2",
    "M6.5 20H3.4c0-1 2.6-1.925 2.6-3.5a1.5 1.5 0 0 0-2.6-1.02",
)
val Lucide.ListOrdered: ImageVector get() = listOrderedIcon

private val megaphoneIcon by icon(
    "Megaphone",
    "M11 6a13 13 0 0 0 8.4-2.8A1 1 0 0 1 21 4v12a1 1 0 0 1-1.6.8A13 13 0 0 0 11 14H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z",
    "M6 14a12 12 0 0 0 2.4 7.2 2 2 0 0 0 3.2-2.4A8 8 0 0 1 10 14",
    "M8 6v8",
)
val Lucide.Megaphone: ImageVector get() = megaphoneIcon

private val messageCircleIcon by icon(
    "MessageCircle",
    "M2.992 16.342a2 2 0 0 1 .094 1.167l-1.065 3.29a1 1 0 0 0 1.236 1.168l3.413-.998a2 2 0 0 1 1.099.092 10 10 0 1 0-4.777-4.719",
)
val Lucide.MessageCircle: ImageVector get() = messageCircleIcon

private val messageSquareIcon by icon(
    "MessageSquare",
    "M22 17a2 2 0 0 1-2 2H6.828a2 2 0 0 0-1.414.586l-2.202 2.202A.71.71 0 0 1 2 21.286V5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2z",
)
val Lucide.MessageSquare: ImageVector get() = messageSquareIcon

private val moonIcon by icon(
    "Moon",
    "M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6 6 0 0 0 8.268 8.268c.344-.215.825-.004.803.401",
)
val Lucide.Moon: ImageVector get() = moonIcon

private val paletteIcon by icon(
    "Palette",
    "M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z",
    "M13 6.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
    "M17 10.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
    "M6 12.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
    "M8 7.5a0.5 0.5 0 1 0 1 0a0.5 0.5 0 1 0 -1 0",
)
val Lucide.Palette: ImageVector get() = paletteIcon

private val paperclipIcon by icon(
    "Paperclip",
    "m16 6-8.414 8.586a2 2 0 0 0 2.829 2.829l8.414-8.586a4 4 0 1 0-5.657-5.657l-8.379 8.551a6 6 0 1 0 8.485 8.485l8.379-8.551",
)
val Lucide.Paperclip: ImageVector get() = paperclipIcon

private val pauseIcon by icon(
    "Pause",
    "M15 3h3a1 1 0 0 1 1 1v16a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-16a1 1 0 0 1 1 -1z",
    "M6 3h3a1 1 0 0 1 1 1v16a1 1 0 0 1 -1 1h-3a1 1 0 0 1 -1 -1v-16a1 1 0 0 1 1 -1z",
)
val Lucide.Pause: ImageVector get() = pauseIcon

private val penLineIcon by icon(
    "PenLine",
    "M13 21h8",
    "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
)
val Lucide.PenLine: ImageVector get() = penLineIcon

private val pencilLineIcon by icon(
    "PencilLine",
    "M13 21h8",
    "m15 5 4 4",
    "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
)
val Lucide.PencilLine: ImageVector get() = pencilLineIcon

private val piggyBankIcon by icon(
    "PiggyBank",
    "M11 17h3v2a1 1 0 0 0 1 1h2a1 1 0 0 0 1-1v-3a3.16 3.16 0 0 0 2-2h1a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1h-1a5 5 0 0 0-2-4V3a4 4 0 0 0-3.2 1.6l-.3.4H11a6 6 0 0 0-6 6v1a5 5 0 0 0 2 4v3a1 1 0 0 0 1 1h2a1 1 0 0 0 1-1z",
    "M16 10h.01",
    "M2 8v1a2 2 0 0 0 2 2h1",
)
val Lucide.PiggyBank: ImageVector get() = piggyBankIcon

private val playIcon by icon(
    "Play",
    "M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z",
)
val Lucide.Play: ImageVector get() = playIcon

private val receiptEuroIcon by icon(
    "ReceiptEuro",
    "M15.828 14.829a4 4 0 0 1-5.656 0 4 4 0 0 1 0-5.657 4 4 0 0 1 5.656 0",
    "M4 3a1 1 0 0 1 1-1 1.3 1.3 0 0 1 .7.2l.933.6a1.3 1.3 0 0 0 1.4 0l.934-.6a1.3 1.3 0 0 1 1.4 0l.933.6a1.3 1.3 0 0 0 1.4 0l.933-.6a1.3 1.3 0 0 1 1.4 0l.934.6a1.3 1.3 0 0 0 1.4 0l.933-.6A1.3 1.3 0 0 1 19 2a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1 1.3 1.3 0 0 1-.7-.2l-.933-.6a1.3 1.3 0 0 0-1.4 0l-.934.6a1.3 1.3 0 0 1-1.4 0l-.933-.6a1.3 1.3 0 0 0-1.4 0l-.933.6a1.3 1.3 0 0 1-1.4 0l-.934-.6a1.3 1.3 0 0 0-1.4 0l-.933.6a1.3 1.3 0 0 1-.7.2 1 1 0 0 1-1-1z",
    "M8 12h5",
)
val Lucide.ReceiptEuro: ImageVector get() = receiptEuroIcon

private val receiptTextIcon by icon(
    "ReceiptText",
    "M13 16H8",
    "M14 8H8",
    "M16 12H8",
    "M4 3a1 1 0 0 1 1-1 1.3 1.3 0 0 1 .7.2l.933.6a1.3 1.3 0 0 0 1.4 0l.934-.6a1.3 1.3 0 0 1 1.4 0l.933.6a1.3 1.3 0 0 0 1.4 0l.933-.6a1.3 1.3 0 0 1 1.4 0l.934.6a1.3 1.3 0 0 0 1.4 0l.933-.6A1.3 1.3 0 0 1 19 2a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1 1.3 1.3 0 0 1-.7-.2l-.933-.6a1.3 1.3 0 0 0-1.4 0l-.934.6a1.3 1.3 0 0 1-1.4 0l-.933-.6a1.3 1.3 0 0 0-1.4 0l-.933.6a1.3 1.3 0 0 1-1.4 0l-.934-.6a1.3 1.3 0 0 0-1.4 0l-.933.6a1.3 1.3 0 0 1-.7.2 1 1 0 0 1-1-1z",
)
val Lucide.ReceiptText: ImageVector get() = receiptTextIcon

private val replaceIcon by icon(
    "Replace",
    "M14 4a1 1 0 0 1 1-1",
    "M15 10a1 1 0 0 1-1-1",
    "M21 4a1 1 0 0 0-1-1",
    "M21 9a1 1 0 0 1-1 1",
    "m3 7 3 3 3-3",
    "M6 10V5a2 2 0 0 1 2-2h2",
    "M4 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1 -1 1h-5a1 1 0 0 1 -1 -1v-5a1 1 0 0 1 1 -1z",
)
val Lucide.Replace: ImageVector get() = replaceIcon

private val sendIcon by icon(
    "Send",
    "M14.536 21.686a.5.5 0 0 0 .937-.024l6.5-19a.496.496 0 0 0-.635-.635l-19 6.5a.5.5 0 0 0-.024.937l7.93 3.18a2 2 0 0 1 1.112 1.11z",
    "m21.854 2.147-10.94 10.939",
)
val Lucide.Send: ImageVector get() = sendIcon

private val sendHorizontalIcon by icon(
    "SendHorizontal",
    "M3.714 3.048a.498.498 0 0 0-.683.627l2.843 7.627a2 2 0 0 1 0 1.396l-2.842 7.627a.498.498 0 0 0 .682.627l18-8.5a.5.5 0 0 0 0-.904z",
    "M6 12h16",
)
val Lucide.SendHorizontal: ImageVector get() = sendHorizontalIcon

private val settingsIcon by icon(
    "Settings",
    "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
    "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
)
val Lucide.Settings: ImageVector get() = settingsIcon

private val shuffleIcon by icon(
    "Shuffle",
    "m18 14 4 4-4 4",
    "m18 2 4 4-4 4",
    "M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22",
    "M2 6h1.972a4 4 0 0 1 3.6 2.2",
    "M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45",
)
val Lucide.Shuffle: ImageVector get() = shuffleIcon

private val skipForwardIcon by icon(
    "SkipForward",
    "M21 4v16",
    "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z",
)
val Lucide.SkipForward: ImageVector get() = skipForwardIcon

private val slidersHorizontalIcon by icon(
    "SlidersHorizontal",
    "M10 5H3",
    "M12 19H3",
    "M14 3v4",
    "M16 17v4",
    "M21 12h-9",
    "M21 19h-5",
    "M21 5h-7",
    "M8 10v4",
    "M8 12H3",
)
val Lucide.SlidersHorizontal: ImageVector get() = slidersHorizontalIcon

private val slidersVerticalIcon by icon(
    "SlidersVertical",
    "M10 8h4",
    "M12 21v-9",
    "M12 8V3",
    "M17 16h4",
    "M19 12V3",
    "M19 21v-5",
    "M3 14h4",
    "M5 10V3",
    "M5 21v-7",
)
val Lucide.SlidersVertical: ImageVector get() = slidersVerticalIcon

private val snowflakeIcon by icon(
    "Snowflake",
    "m10 20-1.25-2.5L6 18",
    "M10 4 8.75 6.5 6 6",
    "m14 20 1.25-2.5L18 18",
    "m14 4 1.25 2.5L18 6",
    "m17 21-3-6h-4",
    "m17 3-3 6 1.5 3",
    "M2 12h6.5L10 9",
    "m20 10-1.5 2 1.5 2",
    "M22 12h-6.5L14 15",
    "m4 10 1.5 2L4 14",
    "m7 21 3-6-1.5-3",
    "m7 3 3 6h4",
)
val Lucide.Snowflake: ImageVector get() = snowflakeIcon

private val sparklesIcon by icon(
    "Sparkles",
    "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z",
    "M20 2v4",
    "M22 4h-4",
    "M2 20a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
)
val Lucide.Sparkles: ImageVector get() = sparklesIcon

private val starIcon by icon(
    "Star",
    "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z",
)
val Lucide.Star: ImageVector get() = starIcon

private val starOffIcon by icon(
    "StarOff",
    "m10.344 4.688 1.181-2.393a.53.53 0 0 1 .95 0l2.31 4.679a2.12 2.12 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.237 3.152",
    "m17.945 17.945.43 2.505a.53.53 0 0 1-.771.56l-4.618-2.428a2.12 2.12 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.12 2.12 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a8 8 0 0 0 .4-.099",
    "m2 2 20 20",
)
val Lucide.StarOff: ImageVector get() = starOffIcon

private val trophyIcon by icon(
    "Trophy",
    "M10 14.66v1.626a2 2 0 0 1-.976 1.696A5 5 0 0 0 7 21.978",
    "M14 14.66v1.626a2 2 0 0 0 .976 1.696A5 5 0 0 1 17 21.978",
    "M18 9h1.5a1 1 0 0 0 0-5H18",
    "M4 22h16",
    "M6 9a6 6 0 0 0 12 0V3a1 1 0 0 0-1-1H7a1 1 0 0 0-1 1z",
    "M6 9H4.5a1 1 0 0 1 0-5H6",
)
val Lucide.Trophy: ImageVector get() = trophyIcon

private val volume2Icon by icon(
    "Volume2",
    "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
    "M16 9a5 5 0 0 1 0 6",
    "M19.364 18.364a9 9 0 0 0 0-12.728",
)
val Lucide.Volume2: ImageVector get() = volume2Icon

private val volumeXIcon by icon(
    "VolumeX",
    "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
    "M22 9L16 15",
    "M16 9L22 15",
)
val Lucide.VolumeX: ImageVector get() = volumeXIcon

private val wavesIcon by icon(
    "Waves",
    "M2 12q2.5 2 5 0t5 0 5 0 5 0",
    "M2 19q2.5 2 5 0t5 0 5 0 5 0",
    "M2 5q2.5 2 5 0t5 0 5 0 5 0",
)
val Lucide.Waves: ImageVector get() = wavesIcon

private val wrenchIcon by icon(
    "Wrench",
    "M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.106-3.105c.32-.322.863-.22.983.218a6 6 0 0 1-8.259 7.057l-7.91 7.91a1 1 0 0 1-2.999-3l7.91-7.91a6 6 0 0 1 7.057-8.259c.438.12.54.662.219.984z",
)
val Lucide.Wrench: ImageVector get() = wrenchIcon
