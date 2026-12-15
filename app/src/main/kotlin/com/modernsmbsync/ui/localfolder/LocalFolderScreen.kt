package com.modernsmbsync.ui.localfolder

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.ui.components.readableWidth
import com.modernsmbsync.util.FileUtils

@Composable
fun LocalFolderRoute(viewModel: LocalFolderViewModel, onNavigateUp: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        viewModel.onEvent(LocalFolderEvent.FolderPicked(uri?.toString()))
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect {
            try {
                picker.launch(null)
            } catch (_: ActivityNotFoundException) {
                viewModel.onEvent(LocalFolderEvent.FolderPicked(null))
            }
        }
    }
    LocalFolderScreen(state = state, onEvent = viewModel::onEvent, onNavigateUp = onNavigateUp)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalFolderScreen(
    state: LocalFolderUiState,
    onEvent: (LocalFolderEvent) -> Unit,
    modifier: Modifier = Modifier,
    onNavigateUp: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.local_folder_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .readableWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (state) {
                LocalFolderUiState.Loading -> CircularProgressIndicator(Modifier.testTag("local_loading"))

                is LocalFolderUiState.Selected -> SelectedFolderCard(state)

                is LocalFolderUiState.NotSelected -> {
                    Text(
                        stringResource(R.string.local_folder_not_selected),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    state.reason?.let { Text(stringResource(it.messageRes())) }
                }

                LocalFolderUiState.PermissionNeeded -> {
                    Text(stringResource(R.string.local_folder_permission_needed))
                    OutlinedButton(onClick = { onEvent(LocalFolderEvent.Retry) }) {
                        Text(stringResource(R.string.local_folder_retry))
                    }
                }
            }
            Button(onClick = { onEvent(LocalFolderEvent.PickFolder) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.local_folder_select))
            }
        }
    }
}

@Composable
private fun SelectedFolderCard(state: LocalFolderUiState.Selected) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                state.displayPath,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("local_path"),
            )
            Text(
                pluralStringResource(R.plurals.local_folder_file_count, state.fileCount, state.fileCount),
                modifier = Modifier.testTag("local_count"),
            )
            Text(FileUtils.formatFileSize(state.totalSizeBytes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun NotSelectedReason.messageRes(): Int = when (this) {
    NotSelectedReason.ACCESS_REMOVED -> R.string.local_folder_access_removed
    NotSelectedReason.READ_FAILED -> R.string.local_folder_read_failed
}
