package com.modernsmbsync.ui.discovery

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.modernsmbsync.R
import com.modernsmbsync.data.discovery.DiscoveredServer
import com.modernsmbsync.data.discovery.DiscoveryUnavailableReason
import com.modernsmbsync.ui.smbconfig.DiscoveryState

/** Bottom sheet listing servers found on the LAN (FR-001–FR-005); shown unless [state] is Idle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverySheet(
    state: DiscoveryState,
    onPick: (address: String) -> Unit,
    onStop: () -> Unit,
    onRescan: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (state == DiscoveryState.Idle) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag("discovery_sheet"),
    ) {
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.discovery_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, stringResource(R.string.discovery_close))
                }
            }
            when (state) {
                DiscoveryState.Idle -> Unit

                is DiscoveryState.Scanning -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                    Text(
                        stringResource(R.string.discovery_searching),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    ServerList(state.servers, onPick)
                    Actions {
                        TextButton(onClick = onStop, modifier = Modifier.testTag("discovery_stop")) {
                            Text(stringResource(R.string.discovery_stop))
                        }
                    }
                }

                is DiscoveryState.Finished -> if (state.servers.isEmpty()) {
                    Message(stringResource(R.string.discovery_empty))
                    RescanOrManual(onRescan, onDismiss)
                } else {
                    ServerList(state.servers, onPick)
                    Actions {
                        OutlinedButton(onClick = onRescan, modifier = Modifier.testTag("discovery_rescan")) {
                            Text(stringResource(R.string.discovery_rescan))
                        }
                    }
                }

                is DiscoveryState.Unavailable -> {
                    Message(
                        stringResource(
                            when (state.reason) {
                                DiscoveryUnavailableReason.NO_LOCAL_NETWORK -> R.string.discovery_no_network
                                DiscoveryUnavailableReason.FAILED -> R.string.discovery_failed
                            },
                        ),
                    )
                    RescanOrManual(onRescan, onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ServerList(servers: List<DiscoveredServer>, onPick: (String) -> Unit) {
    Column {
        servers.forEach { server ->
            ListItem(
                headlineContent = { Text(server.displayName) },
                supportingContent = if (server.displayName != server.address) {
                    { Text(server.address) }
                } else {
                    null
                },
                trailingContent = if (server.isCurrent) {
                    { CurrentBadge() }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick(server.address) }
                    .testTag("discovery_item_${server.address}"),
            )
        }
    }
}

@Composable
private fun CurrentBadge() {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            stringResource(R.string.discovery_current),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun Message(text: String) {
    Text(text, modifier = Modifier.padding(16.dp))
}

@Composable
private fun RescanOrManual(onRescan: () -> Unit, onManual: () -> Unit) {
    Actions {
        TextButton(onClick = onManual) { Text(stringResource(R.string.discovery_enter_manually)) }
        OutlinedButton(onClick = onRescan, modifier = Modifier.testTag("discovery_rescan")) {
            Text(stringResource(R.string.discovery_rescan))
        }
    }
}

@Composable
private fun Actions(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) { content() }
}
