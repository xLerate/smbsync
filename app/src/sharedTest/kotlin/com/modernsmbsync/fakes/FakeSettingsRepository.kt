package com.modernsmbsync.fakes

import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** The filter defaults to All so tests that predate the filter copy every file. */
class FakeSettingsRepository(
    localFolder: LocalFolder? = null,
    smbConnection: SmbConnection? = null,
    fileFilter: FileFilter = FileFilter.ALL,
) : SettingsRepository {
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

    val fileFilterState = MutableStateFlow(fileFilter)

    override val fileFilter: StateFlow<FileFilter> = fileFilterState

    override suspend fun saveFileFilter(filter: FileFilter) {
        val types = filter.types
        fileFilterState.value = if (types is TypeSelection.Selected) {
            filter.copy(types = types.copy(extensions = types.extensions.map(FileFilter::normalize).toSet()))
        } else {
            filter
        }
    }
}
