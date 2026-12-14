package com.modernsmbsync.ui.remotefolder

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing

/** The share's folder list with breadcrumb, "New folder" and "Select this folder" (folder chooser, FR-030). */
@Composable
fun FolderBrowser(state: RemoteFolderUiState, onEvent: (RemoteFolderEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Header(state)
        Breadcrumb(state, onEvent)
        HorizontalDivider()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            ListingContent(state.listing, onEvent)
        }
        HorizontalDivider()
        TextButton(
            onClick = { onEvent(RemoteFolderEvent.NewFolder) },
            enabled = state.canCreateFolder,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .testTag("folder_new"),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.remote_folder_new))
        }
        Button(
            onClick = { onEvent(RemoteFolderEvent.Select) },
            enabled = state.canSelect,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(stringResource(R.string.remote_folder_select))
        }
    }
    state.newFolder?.let { NewFolderDialog(it, onEvent) }
}

@Composable
private fun Header(state: RemoteFolderUiState) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (state.sharePath.isNotEmpty()) {
            Text(
                text = stringResource(R.string.remote_folder_header, state.sharePath),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        if (state.needsSelection) {
            Text(
                text = stringResource(R.string.remote_folder_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Breadcrumb(state: RemoteFolderUiState, onEvent: (RemoteFolderEvent) -> Unit) {
    Row(
        modifier = Modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onEvent(RemoteFolderEvent.Up) }, enabled = state.canGoUp) {
            Icon(Icons.Filled.ArrowUpward, stringResource(R.string.remote_folder_up))
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState(), reverseScrolling = true),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.breadcrumb.forEachIndexed { index, crumb ->
                if (index > 0) Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val isCurrent = index == state.breadcrumb.lastIndex
                TextButton(onClick = { onEvent(RemoteFolderEvent.NavigateTo(crumb.path)) }, enabled = !isCurrent) {
                    Text(crumb.label)
                }
            }
        }
    }
}

@Composable
private fun ListingContent(listing: Listing, onEvent: (RemoteFolderEvent) -> Unit) {
    when (listing) {
        Listing.Loading -> CircularProgressIndicator(Modifier.testTag("remote_loading"))

        Listing.NotConfigured -> Message(stringResource(R.string.remote_folder_not_configured))

        Listing.Empty -> Message(stringResource(R.string.remote_folder_empty))

        is Listing.Error -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Message(stringResource(listing.type.messageRes()), isError = true)
            OutlinedButton(onClick = { onEvent(RemoteFolderEvent.Retry) }) {
                Text(stringResource(R.string.remote_folder_retry))
            }
        }

        is Listing.Folders -> LazyColumn(Modifier.fillMaxSize()) {
            items(listing.folders, key = { it.path }) { folder -> FolderRow(folder, onEvent) }
        }
    }
}

@Composable
private fun FolderRow(folder: RemoteFolder, onEvent: (RemoteFolderEvent) -> Unit) {
    ListItem(
        headlineContent = { Text(folder.name) },
        leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
        modifier = Modifier.clickable { onEvent(RemoteFolderEvent.Open(folder)) },
    )
}

@Composable
private fun NewFolderDialog(dialog: NewFolderUi, onEvent: (RemoteFolderEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(RemoteFolderEvent.DismissNewFolder) },
        title = { Text(stringResource(R.string.remote_folder_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = { onEvent(RemoteFolderEvent.NewFolderNameChanged(it)) },
                    label = { Text(stringResource(R.string.remote_folder_new_name)) },
                    isError = dialog.invalidName || dialog.error != null,
                    singleLine = true,
                    modifier = Modifier.testTag("folder_new_name"),
                )
                val error = when {
                    dialog.invalidName -> stringResource(R.string.remote_folder_new_invalid)
                    dialog.error != null -> stringResource(dialog.error.messageRes())
                    else -> null
                }
                if (error != null) {
                    Text(
                        error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("folder_new_error"),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onEvent(RemoteFolderEvent.CreateFolder) }, enabled = dialog.canCreate) {
                Text(stringResource(R.string.remote_folder_new_create))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(RemoteFolderEvent.DismissNewFolder) }) {
                Text(stringResource(R.string.btn_cancel))
            }
        },
    )
}

@Composable
private fun Message(text: String, isError: Boolean = false) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(32.dp),
    )
}
