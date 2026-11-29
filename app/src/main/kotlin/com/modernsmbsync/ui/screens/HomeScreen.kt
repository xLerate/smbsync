package com.modernsmbsync.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Start
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.modernsmbsync.ui.navigation.AppNavigation
import com.modernsmbsync.viewmodel.HomeViewModel
import kotlin.math.log
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(navController: NavController, viewModel: HomeViewModel) {
    val uiState by viewModel.uiState.observeAsState(HomeViewModel.UiState())

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Modern SMB Sync") },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, "Refresh")
                    }
                },
            )
        },
        floatingActionButton = {
            if (uiState.isConfigured) {
                FloatingActionButton(
                    onClick = {
                        navController.navigate(AppNavigation.ROUTE_COPY_PROGRESS)
                    },
                ) {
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
            ConfigurationCard(
                title = "Local Folder",
                icon = Icons.Filled.Folder,
                value = uiState.localFolder?.displayPath() ?: "Not selected",
                details = uiState.localFolder?.let { folder ->
                    "${folder.fileCount()} files, ${formatBytes(folder.totalSizeBytes())}"
                },
                isConfigured = uiState.localFolder?.let { !it.uri().isEmpty() } ?: false,
                onClick = { navController.navigate(AppNavigation.ROUTE_LOCAL_FOLDER) },
            )

            ConfigurationCard(
                title = "SMB Connection",
                icon = Icons.Filled.Cloud,
                value = uiState.smbConnection?.let {
                    "smb://${it.server()}/${it.share()}"
                } ?: "Not configured",
                details = uiState.smbConnection?.remotePath()?.let {
                    "Remote path: $it"
                },
                isConfigured = uiState.smbConnection != null,
                onClick = { navController.navigate(AppNavigation.ROUTE_SMB_CONFIG) },
            )

            ConfigurationCard(
                title = "Remote Folder",
                icon = Icons.Filled.CloudQueue,
                value = uiState.smbConnection?.remotePath() ?: "Not selected",
                details = uiState.smbConnection?.let { conn ->
                    if (conn.remotePath() != null) "Ready to copy" else "Configure SMB connection first"
                } ?: "Configure SMB connection first",
                isConfigured = uiState.smbConnection?.remotePath() != null,
                onClick = {
                    if (uiState.smbConnection != null) {
                        navController.navigate(AppNavigation.ROUTE_REMOTE_FOLDER)
                    }
                },
                enabled = uiState.smbConnection != null,
            )

            Spacer(modifier = Modifier.weight(1f))

            if (uiState.isConfigured) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Ready",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Configuration Complete",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Text(
                            text = "Tap the play button to start copying files",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            } else {
                Card {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "Info",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "Setup Required",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        Text(
                            text = "Configure local folder, SMB connection, and remote folder to begin",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { navController.navigate(AppNavigation.ROUTE_LOG_VIEWER) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.List, "View Logs")
                Spacer(modifier = Modifier.width(8.dp))
                Text("View Operation Logs")
            }
        }
    }
}

@Composable
private fun ConfigurationCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    details: String? = null,
    isConfigured: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Card(
        onClick = onClick,
        enabled = enabled,
    ) {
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
                tint = if (isConfigured) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                details?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Icon(
                imageVector = if (isConfigured) Icons.Filled.CheckCircle else Icons.Filled.ChevronRight,
                contentDescription = if (isConfigured) "Configured" else "Configure",
                tint = if (isConfigured) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val exp = (log(bytes.toDouble(), 1024.0)).toInt()
    val pre = "KMGTPE"[exp - 1]
    return String.format("%.1f %sB", bytes / 1024.0.pow(exp.toDouble()), pre)
}
