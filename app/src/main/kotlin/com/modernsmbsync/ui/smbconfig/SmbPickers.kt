package com.modernsmbsync.ui.smbconfig

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.modernsmbsync.R
import com.modernsmbsync.data.discovery.DiscoveryUnavailableReason
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.ui.components.EnterManuallyRow
import com.modernsmbsync.ui.components.PickerRow
import com.modernsmbsync.ui.components.PickerScreen
import com.modernsmbsync.ui.components.PickerStatus

/** Servers found on the local network (FR-001–FR-005); the same picker layout as shares and folders (R3). */
@Composable
internal fun ServerPicker(state: DiscoveryState, onEvent: (SmbConfigEvent) -> Unit) {
    val close = { onEvent(SmbConfigEvent.DismissDiscovery) }
    val servers = when (state) {
        is DiscoveryState.Scanning -> state.servers
        is DiscoveryState.Finished -> state.servers
        else -> emptyList()
    }
    val status = when (state) {
        DiscoveryState.Idle -> PickerStatus.None

        is DiscoveryState.Scanning -> PickerStatus.Loading(stringResource(R.string.discovery_searching))

        is DiscoveryState.Finished ->
            if (servers.isEmpty()) PickerStatus.Message(stringResource(R.string.discovery_empty)) else PickerStatus.None

        is DiscoveryState.Unavailable -> PickerStatus.Error(
            stringResource(
                when (state.reason) {
                    DiscoveryUnavailableReason.NO_LOCAL_NETWORK -> R.string.discovery_no_network
                    DiscoveryUnavailableReason.FAILED -> R.string.discovery_failed
                },
            ),
        )
    }
    PickerScreen(
        title = stringResource(R.string.discovery_title),
        tag = "picker_server",
        status = status,
        onBack = close,
        onRefresh = { onEvent(SmbConfigEvent.FindServers) },
        onStop = { onEvent(SmbConfigEvent.StopDiscovery) },
        footer = { EnterManuallyRow(close) },
    ) {
        LazyColumn {
            items(servers, key = { it.address }) { server ->
                PickerRow(
                    title = server.displayName,
                    supporting = server.address.takeIf { it != server.displayName },
                    current = server.isCurrent,
                    tag = "discovery_item_${server.address}",
                    onClick = { onEvent(SmbConfigEvent.ServerPicked(server.address)) },
                )
            }
        }
    }
}

/** The shares the user may see on the server (FR-004, FR-004a). */
@Composable
internal fun SharePicker(state: ShareListState, selected: String, onEvent: (SmbConfigEvent) -> Unit) {
    val close = { onEvent(SmbConfigEvent.DismissSharePicker) }
    val status = when (state) {
        ShareListState.Idle, is ShareListState.Loaded -> PickerStatus.None

        ShareListState.Loading -> PickerStatus.Loading(stringResource(R.string.share_picker_loading))

        ShareListState.Empty -> PickerStatus.Message(stringResource(R.string.share_picker_empty))

        is ShareListState.Failed -> PickerStatus.Error(
            stringResource(
                if (state.type == SmbErrorType.ACCESS_DENIED) {
                    R.string.share_picker_access_denied
                } else {
                    state.type.messageRes()
                },
            ),
        )
    }
    PickerScreen(
        title = stringResource(R.string.share_picker_title),
        tag = "picker_share",
        status = status,
        onBack = close,
        onRefresh = { onEvent(SmbConfigEvent.ChooseShare) },
        footer = { EnterManuallyRow(close) },
    ) {
        val shares = (state as? ShareListState.Loaded)?.shares.orEmpty()
        LazyColumn {
            items(shares, key = { it.name }) { share ->
                PickerRow(
                    title = share.name,
                    supporting = share.remark.takeIf { it.isNotEmpty() },
                    current = share.name.equals(selected, ignoreCase = true),
                    tag = "share_item_${share.name}",
                    onClick = { onEvent(SmbConfigEvent.SharePicked(share.name)) },
                )
            }
        }
    }
}
