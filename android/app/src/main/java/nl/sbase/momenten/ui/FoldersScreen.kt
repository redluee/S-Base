package nl.sbase.momenten.ui

import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import nl.sbase.momenten.R
import java.util.Date

@Composable
fun FoldersScreen(
    folders: List<FolderUi>,
    onChange: (id: Long, enabled: Boolean, onlyNew: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var asking by rememberSaveable { mutableStateOf<Long?>(null) }
    Page(stringResource(R.string.tab_folders), modifier, subtitle = stringResource(R.string.folders_intro)) {
        if (folders.isEmpty()) {
            Card { Text(stringResource(R.string.folders_empty)) }
        } else {
            FolderList(folders, onToggle = { folder, on ->
                if (on) asking = folder.id else onChange(folder.id, false, false)
            }, onDetails = { asking = it.id })
        }
    }
    folders.firstOrNull { it.id == asking }?.let { folder ->
        ModeDialog(folder, onDismiss = { asking = null }) { onlyNew ->
            onChange(folder.id, true, onlyNew)
            asking = null
        }
    }
}

@Composable
fun FolderList(folders: List<FolderUi>, onToggle: (FolderUi, Boolean) -> Unit, onDetails: (FolderUi) -> Unit) {
    val context = LocalContext.current
    Group {
        folders.forEach { folder ->
            val count = pluralStringResource(R.plurals.files, folder.count, number(folder.count))
            val size = Formatter.formatShortFileSize(context, folder.bytes)
            val mode = when {
                folder.enabled && folder.sinceSeconds > 0 -> stringResource(
                    R.string.only_new_since,
                    DateFormat.getMediumDateFormat(context).format(Date(folder.sinceSeconds * 1000)),
                )
                folder.enabled -> stringResource(R.string.everything)
                folder.isNew -> stringResource(R.string.new_folder)
                folder.camera -> stringResource(R.string.default_on)
                else -> null
            }
            val description = stringResource(R.string.folder_switch, folder.name)
            GroupRow(
                title = folder.name,
                subtitle = "$count · $size" + (mode?.let { "\n$it" } ?: ""),
                onClick = { if (folder.enabled) onDetails(folder) else onToggle(folder, true) },
                leading = {
                    Thumbnail(
                        folder.cover,
                        null,
                        RoundedCornerShape(16.dp),
                        Modifier.size(56.dp),
                        alpha = if (folder.enabled) 1f else 0.55f,
                    )
                },
                trailing = {
                    Switch(
                        folder.enabled,
                        { onToggle(folder, it) },
                        Modifier.semantics { contentDescription = description },
                    )
                },
            )
        }
    }
}

@Composable
private fun ModeDialog(folder: FolderUi, onDismiss: () -> Unit, onChoose: (onlyNew: Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(folder.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.mode_question), color = MaterialTheme.colorScheme.onSurfaceVariant)
                BigButton(stringResource(R.string.mode_all), { onChoose(false) })
                BigButton(stringResource(R.string.mode_new), { onChoose(true) }, colors = tonalColors())
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
