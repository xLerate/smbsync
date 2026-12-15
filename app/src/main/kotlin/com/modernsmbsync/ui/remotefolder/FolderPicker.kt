package com.modernsmbsync.ui.remotefolder

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.ui.components.PickerRow
import com.modernsmbsync.ui.components.PickerScreen
import com.modernsmbsync.ui.components.PickerStatus
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing

@Composable
fun FolderPickerRoute(viewModel: RemoteFolderViewModel, onNavigateUp: () -> Unit, onSelected: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.open() }
    FolderPicker(
        state = state,
        onEvent = { event ->
            val selects = event == RemoteFolderEvent.Select && state.canSelect
            viewModel.onEvent(event)
            if (selects) onSelected()
        },
        onBack = onNavigateUp,
    )
}

/**
 * The share's folders in the common picker layout (R3): breadcrumb, folders, "New folder" and "Use this folder"
 * (FR-030, FR-046). Tapping a folder opens it; "Use this folder" picks the folder shown.
 */
@Composable
fun FolderPicker(
    state: RemoteFolderUiState,
    onEvent: (RemoteFolderEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listing = state.listing
    PickerScreen(
        title = stringResource(R.string.folder_chooser_title),
        tag = "picker_folder",
        status = when (listing) {
            Listing.Loading -> PickerStatus.Loading(stringResource(R.string.remote_folder_loading))
            Listing.NotConfigured -> PickerStatus.Message(stringResource(R.string.remote_folder_not_configured))
            Listing.Empty -> PickerStatus.Message(stringResource(R.string.remote_folder_empty))
            is Listing.Error -> PickerStatus.Error(stringResource(listing.type.messageRes()))
            is Listing.Folders -> PickerStatus.None
        },
        onBack = onBack,
        onRefresh = { onEvent(RemoteFolderEvent.Retry) },
        modifier = modifier,
        header = {
            Header(state)
            Breadcrumb(state, onEvent)
            HorizontalDivider()
        },
        footer = {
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
                    .padding(16.dp)
                    .testTag("folder_select"),
            ) {
                Text(stringResource(R.string.remote_folder_select))
            }
        },
    ) {
        if (listing is Listing.Folders) {
            LazyColumn(Modifier.fillMaxSize()) {
                items(listing.folders, key = { it.path }) { folder ->
                    PickerRow(
                        title = folder.name,
                        tag = "folder_item_${folder.name}",
                        leading = { Icon(Icons.Filled.Folder, contentDescription = null) },
                        onClick = { onEvent(RemoteFolderEvent.Open(folder)) },
                    )
                }
            }
        }
    }
    state.newFolder?.let { NewFolderDialog(it, onEvent) }
}

@Composable
private fun Header(state: RemoteFolderUiState) {
    if (!state.needsSelection) return
    Text(
        text = stringResource(R.string.remote_folder_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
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
                if (index > 0) {
                    Text(
                        "›",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                val label = if (index == 0 && state.sharePath.isNotEmpty()) state.sharePath else crumb.label
                if (index == state.breadcrumb.lastIndex) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                } else {
                    TextButton(onClick = { onEvent(RemoteFolderEvent.NavigateTo(crumb.path)) }) { Text(label) }
                }
            }
        }
    }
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
