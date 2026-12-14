package com.modernsmbsync.fakes

import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(localFolder: LocalFolder? = null, smbConnection: SmbConnection? = null) :
    SettingsRepository {
    private val folderState = MutableStateFlow(localFolder)
    private val connectionState = MutableStateFlow(smbConnection)
    private val patternState = MutableStateFlow("")

    override val localFolder: StateFlow<LocalFolder?> = folderState
    override val smbConnection: StateFlow<SmbConnection?> = connectionState

    override suspend fun saveLocalFolder(folder: LocalFolder) {
        folderState.value = folder
    }

    override suspend fun saveSmbConnection(connection: SmbConnection) {
        connectionState.value = connection
    }

    override suspend fun saveRemotePath(path: String) {
        connectionState.update { it?.copy(remotePath = path, remoteFolderSelected = true) }
    }

    override val pathPattern: StateFlow<String> = patternState

    override suspend fun savePathPattern(pattern: String) {
        patternState.value = pattern
    }
}
