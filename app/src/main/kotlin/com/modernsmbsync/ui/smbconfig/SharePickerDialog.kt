package com.modernsmbsync.ui.smbconfig

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbErrorType

/** Share picker (FR-004, FR-004a); shown unless [state] is Idle. */
@Composable
fun SharePickerDialog(state: ShareListState, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    if (state == ShareListState.Idle) return
    val closesWithOk = state is ShareListState.Empty || state is ShareListState.Failed
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("share_picker"),
        title = { Text(stringResource(R.string.share_picker_title)) },
        text = {
            when (state) {
                ShareListState.Idle -> Unit

                ShareListState.Loading -> Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text(stringResource(R.string.share_picker_loading))
                }

                is ShareListState.Loaded -> ShareList(state.shares, selected, onPick)

                ShareListState.Empty -> Text(stringResource(R.string.share_picker_empty))

                is ShareListState.Failed -> Text(
                    stringResource(
                        if (state.type == SmbErrorType.ACCESS_DENIED) {
                            R.string.share_picker_access_denied
                        } else {
                            state.type.messageRes()
                        },
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (closesWithOk) R.string.share_picker_ok else R.string.smb_config_cancel))
            }
        },
    )
}

@Composable
private fun ShareList(shares: List<ShareInfo>, selected: String, onPick: (String) -> Unit) {
    Column(modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
        shares.forEach { share ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(share.name) }
                    .padding(vertical = 4.dp)
                    .testTag("share_item_${share.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = share.name.equals(selected, ignoreCase = true), onClick = null)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(share.name, style = MaterialTheme.typography.bodyLarge)
                    if (share.remark.isNotEmpty()) {
                        Text(
                            share.remark,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
