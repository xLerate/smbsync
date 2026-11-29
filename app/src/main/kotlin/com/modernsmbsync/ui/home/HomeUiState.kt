package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.ui.localfolder.LocalFolderUiState

data class HomeUiState(
    val local: LocalFolderUiState = LocalFolderUiState.Loading,
    val smbConnection: SmbConnection? = null,
) {
    val serverPath: String? get() = smbConnection?.copy(remotePath = "")?.displayPath()

    /** Null while no server is saved or the share root is selected. */
    val remoteFolderPath: String? get() = smbConnection?.takeIf { it.remotePath.isNotEmpty() }?.displayPath()

    val isConfigured: Boolean get() = local is LocalFolderUiState.Selected && smbConnection != null
}
