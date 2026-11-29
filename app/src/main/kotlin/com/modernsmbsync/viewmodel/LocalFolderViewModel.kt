package com.modernsmbsync.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.model.LocalFolder
import com.modernsmbsync.repository.ConfigRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LocalFolderViewModel(
    private val configRepository: ConfigRepository
) : ViewModel() {

    data class UiState(
        val selectedPath: String? = null,
        val isLoading: Boolean = false,
        val errorMessage: String? = null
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
                    val folder = LocalFolder(
                        path,
                        path,
                        0,
                        0
                    )
                    withContext(Dispatchers.IO) {
                        configRepository.saveLocalFolder(folder).get()
                    }
                }
                _uiState.value = _uiState.value?.copy(isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value?.copy(
                    isLoading = false,
                    errorMessage = e.message
                )
            }
        }
    }

    fun loadConfiguration() {
        viewModelScope.launch {
            _uiState.value = _uiState.value?.copy(isLoading = true)
            
            try {
                val folder = withContext(Dispatchers.IO) {
                    configRepository.getLocalFolder().get()
                }
                _uiState.value = _uiState.value?.copy(
                    selectedPath = folder?.uri(),
                    isLoading = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value?.copy(
                    isLoading = false,
                    errorMessage = e.message
                )
            }
        }
    }
}
