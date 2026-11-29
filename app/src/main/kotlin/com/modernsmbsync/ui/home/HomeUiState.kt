package com.modernsmbsync.ui.home

import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.ui.localfolder.LocalFolderUiState

data class HomeUiState(
    val local: LocalFolderUiState = LocalFolderUiState.Loading,
    val smbConnection: SmbConnection? = null,
) {
    val serverPath: String? get() = smbConnection?.displayPath()

    val remoteFolderPath: String? get() = null

    val isConfigured: Boolean get() = local is LocalFolderUiState.Selected && smbConnection != null
}
