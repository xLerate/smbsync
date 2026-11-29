package com.modernsmbsync.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.model.RemoteFolder
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RemoteFolderViewModel(
    private val smbGateway: SmbGateway,
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
) : ViewModel() {

    data class BrowseItem(val name: String, val isDirectory: Boolean, val size: Long = 0)

    data class UiState(
        val currentPath: String = "",
        val items: List<BrowseItem> = emptyList(),
        val isLoading: Boolean = false,
        val errorMessage: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val pathStack = mutableListOf<String>()

    fun loadRootFolder() {
        loadFolder("")
    }

    fun navigateToFolder(folderName: String) {
        val newPath = if (_uiState.value.currentPath.isEmpty()) {
            folderName
        } else {
            "${_uiState.value.currentPath}/$folderName"
        }
        pathStack.add(_uiState.value.currentPath)
        loadFolder(newPath)
    }

    fun navigateUp() {
        if (pathStack.isNotEmpty()) {
            val previousPath = pathStack.removeAt(pathStack.size - 1)
            loadFolder(previousPath)
        }
    }

    private fun loadFolder(path: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)

            try {
                when (val result = listFolders(path)) {
                    is SmbResult.Ok -> _uiState.value = _uiState.value.copy(
                        currentPath = path,
                        items = result.value.map { BrowseItem(it.name, isDirectory = true) },
                        isLoading = false,
                    )

                    is SmbResult.Err -> _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = result.message,
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message,
                )
            }
        }
    }

    private suspend fun listFolders(path: String): SmbResult<List<RemoteFolder>> {
        val connection = settingsRepository.smbConnection.first()
            ?: return SmbResult.Err(SmbErrorType.UNKNOWN, "No SMB connection configured")
        val credential = credentialRepository.loadPassword() ?: SmbCredential(CharArray(0))
        return when (val opened = smbGateway.open(connection, credential)) {
            is SmbResult.Ok -> opened.value.use { it.listFolders(path) }
            is SmbResult.Err -> opened
        }
    }

    fun selectFolder(onSelected: (String) -> Unit) {
        onSelected(_uiState.value.currentPath)
    }
}
