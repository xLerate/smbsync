package com.modernsmbsync.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.repository.SmbRepository
import kotlinx.coroutines.launch

class RemoteFolderViewModel(
    private val smbRepository: SmbRepository
) : ViewModel() {

    data class BrowseItem(
        val name: String,
        val isDirectory: Boolean,
        val size: Long = 0
    )

    data class UiState(
        val currentPath: String = "",
        val items: List<BrowseItem> = emptyList(),
        val isLoading: Boolean = false,
        val errorMessage: String? = null
    )

    private val _uiState = MutableLiveData(UiState())
    val uiState: LiveData<UiState> = _uiState

    private val pathStack = mutableListOf<String>()

    fun loadRootFolder() {
        loadFolder("")
    }

    fun navigateToFolder(folderName: String) {
        val newPath = if (_uiState.value?.currentPath.isNullOrEmpty()) {
            folderName
        } else {
            "${_uiState.value?.currentPath}/$folderName"
        }
        pathStack.add(_uiState.value?.currentPath ?: "")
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
            _uiState.value = _uiState.value?.copy(isLoading = true, errorMessage = null)
            
            try {
                // TODO: Implement actual SMB folder listing
                // For now, return empty list
                val items = emptyList<BrowseItem>()
                
                _uiState.value = _uiState.value?.copy(
                    currentPath = path,
                    items = items,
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

    fun selectFolder(onSelected: (String) -> Unit) {
        _uiState.value?.currentPath?.let { onSelected(it) }
    }
}
