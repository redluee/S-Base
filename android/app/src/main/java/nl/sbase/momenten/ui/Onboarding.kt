package nl.sbase.momenten.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nl.sbase.momenten.R
import nl.sbase.momenten.data.MediaAccess

@Composable
fun PermissionScreen(access: MediaAccess, onAllow: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Page(
        stringResource(R.string.welcome),
        modifier,
        subtitle = stringResource(R.string.welcome_intro),
        header = { Brand("S-Base Momenten", 72.dp) },
    ) {
        Group {
            GroupRow(stringResource(R.string.permission_media), stringResource(R.string.permission_media_detail))
            GroupRow(stringResource(R.string.keep_location), stringResource(R.string.permission_location_detail))
            GroupRow(stringResource(R.string.notifications), stringResource(R.string.notifications_detail))
        }
        if (access == MediaAccess.PARTIAL) {
            Card {
                Text(stringResource(R.string.notice_partial), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        if (access == MediaAccess.FULL) {
            BigButton(stringResource(R.string.action_next), onNext)
        } else {
            BigButton(stringResource(R.string.action_give_access), onAllow)
            TextButton(onNext, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.action_later)) }
        }
    }
}

@Composable
fun PairScreen(
    form: PairForm,
    onEdit: ((PairForm) -> PairForm) -> Unit,
    onScan: () -> Unit,
    onPair: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    var advanced by rememberSaveable { mutableStateOf(false) }
    Page(
        stringResource(R.string.pair_title),
        modifier.imePadding(),
        subtitle = stringResource(R.string.pair_intro),
        header = { Brand("S-Base Momenten", 72.dp) },
    ) {
        Button(onScan, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = !form.busy, colors = tonalColors()) {
            Icon(Icons.qr, null)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.scan), fontSize = 16.sp)
        }
        if (form.fromLink) {
            Card(color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(stringResource(R.string.pair_confirm, form.address))
            }
        }
        OutlinedTextField(
            form.address,
            { value -> onEdit { it.copy(address = value, fromLink = false) } },
            Modifier.fillMaxWidth(),
            enabled = !form.busy,
            singleLine = true,
            label = { Text(stringResource(R.string.address)) },
            placeholder = { Text(stringResource(R.string.address_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        )
        OutlinedTextField(
            form.code,
            { value -> onEdit { it.copy(code = value) } },
            Modifier.fillMaxWidth(),
            enabled = !form.busy,
            singleLine = true,
            label = { Text(stringResource(R.string.code)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
        )
        TextButton({ advanced = !advanced }, Modifier.height(48.dp)) {
            Text(stringResource(if (advanced) R.string.advanced_hide else R.string.advanced_show))
        }
        if (advanced || form.error == PairError.ACCESS) {
            Text(stringResource(R.string.access_intro), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                form.accessId,
                { value -> onEdit { it.copy(accessId = value) } },
                Modifier.fillMaxWidth(),
                enabled = !form.busy,
                singleLine = true,
                label = { Text(stringResource(R.string.access_id)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
            )
            OutlinedTextField(
                form.accessSecret,
                { value -> onEdit { it.copy(accessSecret = value) } },
                Modifier.fillMaxWidth(),
                enabled = !form.busy,
                singleLine = true,
                label = { Text(stringResource(R.string.access_secret)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            )
        }
        form.error?.let {
            Text(
                stringResource(errorText(it)),
                Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (form.busy) {
                CircularProgressIndicator(Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
            }
            BigButton(
                stringResource(R.string.pair),
                onPair,
                enabled = !form.busy && form.address.isNotBlank() && form.code.isNotBlank(),
            )
        }
        if (onBack != null) {
            TextButton(onBack, Modifier.fillMaxWidth().height(48.dp)) { Text(stringResource(R.string.cancel)) }
        }
    }
}

private fun errorText(error: PairError) = when (error) {
    PairError.ADDRESS -> R.string.pair_error_address
    PairError.INSECURE -> R.string.pair_error_insecure
    PairError.CODE -> R.string.pair_error_code
    PairError.TOO_MANY -> R.string.pair_error_too_many
    PairError.ACCESS -> R.string.problem_access
    PairError.UNREACHABLE -> R.string.pair_error_unreachable
    PairError.SERVER -> R.string.pair_error_server
    PairError.SCAN -> R.string.pair_error_scan
}

@Composable
fun ChooseFoldersScreen(
    folders: List<FolderUi>,
    onChange: (id: Long, enabled: Boolean, onlyNew: Boolean) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Page(stringResource(R.string.choose_title), modifier, subtitle = stringResource(R.string.choose_intro)) {
        FolderList(folders, onToggle = { folder, on -> onChange(folder.id, on, false) }, onDetails = {})
        BigButton(stringResource(R.string.action_start), onDone)
    }
}
