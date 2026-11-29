package com.modernsmbsync.ui.localfolder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.local.treeDisplayPath
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.domain.model.LocalFolder
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class LocalFolderViewModel(
    private val settingsRepository: SettingsRepository,
    private val localFileRepository: LocalFileRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<LocalFolderUiState>(LocalFolderUiState.Loading)
    val uiState: StateFlow<LocalFolderUiState> = _uiState.asStateFlow()

    private val _effects = Channel<LocalFolderEffect>(Channel.BUFFERED)
    val effects: Flow<LocalFolderEffect> = _effects.receiveAsFlow()

    private var job: Job = viewModelScope.launch {
        _uiState.value = localFileRepository.describe(settingsRepository.localFolder.first())
    }

    fun onEvent(event: LocalFolderEvent) {
        when (event) {
            LocalFolderEvent.PickFolder, LocalFolderEvent.Retry -> _effects.trySend(LocalFolderEffect.LaunchPicker)
            is LocalFolderEvent.FolderPicked -> onFolderPicked(event.treeUri)
        }
    }

    private fun onFolderPicked(treeUri: String?) {
        job.cancel()
        if (treeUri == null) {
            _uiState.value = LocalFolderUiState.PermissionNeeded
            return
        }
        job = viewModelScope.launch {
            _uiState.value = LocalFolderUiState.Loading
            if (!localFileRepository.takePersistablePermission(treeUri)) {
                _uiState.value = LocalFolderUiState.PermissionNeeded
                return@launch
            }
            val folder = LocalFolder(treeUri, treeDisplayPath(treeUri))
            settingsRepository.saveLocalFolder(folder)
            _uiState.value = localFileRepository.describe(folder)
        }
    }
}
