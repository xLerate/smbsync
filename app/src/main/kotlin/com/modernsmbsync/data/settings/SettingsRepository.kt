package com.modernsmbsync.data.settings

import com.modernsmbsync.domain.filter.FileFilter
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

    /** The folder pattern below the remote folder (FR-016); "" means mirror the local folder. */
    val pathPattern: Flow<String>

    suspend fun savePathPattern(pattern: String)

    /** Which files a copy includes (FR-032); missing settings read as [FileFilter.NEW_SETUP_DEFAULT]. */
    val fileFilter: Flow<FileFilter>

    /** Saves a valid filter; extensions are stored normalized. */
    suspend fun saveFileFilter(filter: FileFilter)
}
