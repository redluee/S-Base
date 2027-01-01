package nl.sbase.app

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import nl.sbase.core.app.LocalCore
import nl.sbase.core.app.Modules
import nl.sbase.core.text.t
import nl.sbase.core.ui.LocalNavigate
import nl.sbase.core.ui.LocalNotices
import nl.sbase.core.ui.ModuleBadge
import nl.sbase.core.ui.SbRow
import nl.sbase.core.ui.SbSheet

private data class Target(val module: String, val text: String, val open: () -> Unit)

/** Asks where something from another app should go. */
@Composable
fun ShareSheet(shared: Shared, onClose: () -> Unit) {
    val core = LocalCore.current
    val navigate = LocalNavigate.current
    val notices = LocalNotices.current
    val targets = when (shared) {
        is Shared.Text -> listOf(
            Target("todo", t("shell.shareTask")) { navigate("/todo?add=1&text=${Uri.encode(shared.text)}") },
            Target("lists", t("shell.shareList")) { navigate("/lists?share=${Uri.encode(shared.text)}") },
        )
        is Shared.Files -> buildList {
            val file = Uri.encode(shared.uris.first().toString())
            val isMedia = shared.mime.startsWith("image/") || shared.mime.startsWith("video/") || shared.mime == "*/*"
            val isReceipt = shared.uris.size == 1 && (shared.mime.startsWith("image/") || shared.mime == "application/pdf")
            if (isMedia) add(Target("photos", t("shell.sharePhotos")) { sendToPhotos(core, notices, shared.uris, navigate) })
            if (isReceipt) add(Target("cashflow", t("shell.shareExpense")) { navigate("/cashflow/expenses?share=$file") })
            if (!isMedia && !isReceipt) add(Target("finance", t("shell.shareImport")) { navigate("/finance?import=$file") })
        }
    }.filter { target -> core.session.account?.let { Modules.byId(target.module)?.isOpenTo(it) } == true }
    SbSheet(onClose, title = t("shell.shareTitle")) {
        Column {
            for (target in targets) SbRow(
                target.text, leading = { ModuleBadge(Modules.byId(target.module)!!) },
                onClick = {
                    onClose()
                    target.open()
                },
            )
        }
    }
}
