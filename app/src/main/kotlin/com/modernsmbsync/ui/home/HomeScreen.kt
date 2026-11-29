package com.modernsmbsync.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.modernsmbsync.R
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.localfolder.messageRes
import com.modernsmbsync.ui.navigation.Routes

@Composable
fun HomeRoute(viewModel: HomeViewModel, onNavigate: (String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(state = state, onNavigate = onNavigate)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UnusedParameter") onEvent: (HomeEvent) -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Modern SMB Sync") }) },
        floatingActionButton = {
            if (state.isConfigured) {
                FloatingActionButton(onClick = { onNavigate(Routes.COPY_PROGRESS) }) {
                    Icon(Icons.Filled.PlayArrow, "Start Copy")
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LocalFolderCard(state.local, onClick = { onNavigate(Routes.LOCAL_FOLDER) })

            ConfigurationCard(
                title = stringResource(R.string.smb_config_title),
                icon = Icons.Filled.Cloud,
                value = state.serverPath ?: stringResource(R.string.server_not_configured),
                valueTag = "home_server_path".takeIf { state.serverPath != null },
                details = null,
                isConfigured = state.serverPath != null,
                onClick = { onNavigate(Routes.SMB_CONFIG) },
            )

            val hasServer = state.smbConnection != null
            ConfigurationCard(
                title = stringResource(R.string.remote_folder_title),
                icon = Icons.Filled.CloudQueue,
                value = when {
                    !hasServer -> stringResource(R.string.remote_folder_not_configured)
                    else -> state.remoteFolderPath ?: stringResource(R.string.remote_folder_share_root)
                },
                valueTag = "home_remote_path".takeIf { hasServer },
                details = null,
                isConfigured = hasServer,
                onClick = { onNavigate(Routes.REMOTE_FOLDER) },
                enabled = hasServer,
            )

            Spacer(modifier = Modifier.weight(1f))

            StatusCard(isConfigured = state.isConfigured)
        }
    }
}

@Composable
private fun LocalFolderCard(local: LocalFolderUiState, onClick: () -> Unit) {
    val selected = local as? LocalFolderUiState.Selected
    ConfigurationCard(
        title = stringResource(R.string.local_folder_title),
        icon = Icons.Filled.Folder,
        value = when (local) {
            is LocalFolderUiState.Selected -> local.displayPath
            LocalFolderUiState.Loading -> stringResource(R.string.local_folder_loading)
            else -> stringResource(R.string.local_folder_not_selected)
        },
        valueTag = "home_local_path".takeIf { selected != null },
        details = when (local) {
            is LocalFolderUiState.Selected ->
                pluralStringResource(R.plurals.local_folder_file_count, local.fileCount, local.fileCount)

            is LocalFolderUiState.NotSelected ->
                stringResource(local.reason?.messageRes() ?: R.string.local_folder_select_home)

            LocalFolderUiState.PermissionNeeded -> stringResource(R.string.local_folder_select_home)

            LocalFolderUiState.Loading -> null
        },
        detailsTag = "home_local_count".takeIf { selected != null },
        isConfigured = selected != null,
        onClick = onClick,
    )
}

@Composable
private fun StatusCard(isConfigured: Boolean) {
    Card(
        colors = if (isConfigured) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isConfigured) Icons.Filled.CheckCircle else Icons.Filled.Info,
                    contentDescription = if (isConfigured) "Ready" else "Info",
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = if (isConfigured) "Configuration Complete" else "Setup Required",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                text = if (isConfigured) {
                    "Tap the play button to start copying files"
                } else {
                    "Configure local folder, SMB connection, and remote folder to begin"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun tintFor(isConfigured: Boolean) =
    if (isConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

@Composable
private fun ConfigurationCard(
    title: String,
    icon: ImageVector,
    value: String,
    details: String?,
    isConfigured: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    valueTag: String? = null,
    detailsTag: String? = null,
) {
    Card(onClick = onClick, enabled = enabled) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                modifier = Modifier.size(40.dp),
                tint = tintFor(isConfigured),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = valueTag?.let { Modifier.testTag(it) } ?: Modifier,
                )
                details?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = detailsTag?.let { tag -> Modifier.testTag(tag) } ?: Modifier,
                    )
                }
            }
            Icon(
                imageVector = if (isConfigured) Icons.Filled.CheckCircle else Icons.Filled.ChevronRight,
                contentDescription = if (isConfigured) "Configured" else "Configure",
                tint = tintFor(isConfigured),
            )
        }
    }
}
