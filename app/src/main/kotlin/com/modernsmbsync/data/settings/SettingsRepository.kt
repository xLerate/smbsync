package com.modernsmbsync.data.settings

import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val localFolder: Flow<LocalFolder?>
    val smbConnection: Flow<SmbConnection?>

    suspend fun saveLocalFolder(folder: LocalFolder)

    suspend fun saveSmbConnection(connection: SmbConnection)

    /** Also marks the remote folder as selected. */
    suspend fun saveRemotePath(path: String)
}
