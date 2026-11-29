package com.modernsmbsync.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.domain.model.LocalFolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class LocalFolderViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    data class UiState(
        val selectedPath: String? = null,
        val isLoading: Boolean = false,
        val errorMessage: String? = null,
    )

    private val _uiState = MutableLiveData(UiState())
    val uiState: LiveData<UiState> = _uiState

    fun selectFolder(uri: String) {
        _uiState.value = _uiState.value?.copy(selectedPath = uri)
    }

    fun saveSelection() {
        viewModelScope.launch {
            _uiState.value = _uiState.value?.copy(isLoading = true, errorMessage = null)

            try {
                _uiState.value?.selectedPath?.let { path ->
                    val folder = LocalFolder(treeUri = path, displayPath = path)
                    settingsRepository.saveLocalFolder(folder)
                }
                _uiState.value = _uiState.value?.copy(isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value?.copy(
                    isLoading = false,
                    errorMessage = e.message,
                )
            }
        }
    }

    fun loadConfiguration() {
        viewModelScope.launch {
            _uiState.value = _uiState.value?.copy(isLoading = true)

            try {
                val folder = settingsRepository.localFolder.first()
                _uiState.value = _uiState.value?.copy(
                    selectedPath = folder?.treeUri,
                    isLoading = false,
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value?.copy(
                    isLoading = false,
                    errorMessage = e.message,
                )
            }
        }
    }
}
