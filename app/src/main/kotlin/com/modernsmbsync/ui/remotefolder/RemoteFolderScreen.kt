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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing

@Composable
fun RemoteFolderRoute(
    viewModel: RemoteFolderViewModel,
    onNavigateUp: () -> Unit,
    onSelected: () -> Unit,
    onChangeServer: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { if (it == RemoteFolderEffect.Selected) onSelected() }
    }
    RemoteFolderScreen(
        state = state,
        onEvent = viewModel::onEvent,
        onNavigateUp = onNavigateUp,
        onChangeServer = onChangeServer,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemoteFolderScreen(
    state: RemoteFolderUiState,
    onEvent: (RemoteFolderEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
    onChangeServer: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.remote_folder_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                    }
                },
            )
        },
        bottomBar = {
            Button(
                onClick = { onEvent(RemoteFolderEvent.Select) },
                enabled = state.canSelect,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(stringResource(R.string.remote_folder_select))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            ShareHeader(state, onChangeServer)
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
            PatternSection(state.pattern, onEvent)
        }
    }
}

/** Shows which share is browsed; Change reopens the server form (FR-015). */
@Composable
private fun ShareHeader(state: RemoteFolderUiState, onChangeServer: () -> Unit) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.remote_folder_header, state.sharePath),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onChangeServer, modifier = Modifier.testTag("remote_change_server")) {
                Text(stringResource(R.string.remote_folder_change))
            }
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
private fun Message(text: String, isError: Boolean = false) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(32.dp),
    )
}
