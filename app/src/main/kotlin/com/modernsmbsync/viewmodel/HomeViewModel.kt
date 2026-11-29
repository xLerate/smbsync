package com.modernsmbsync.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.model.SmbConnection
import com.modernsmbsync.data.model.LocalFolder
import com.modernsmbsync.repository.ConfigRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeViewModel(
    private val configRepository: ConfigRepository
) : ViewModel() {

    data class UiState(
        val localFolder: LocalFolder? = null,
        val smbConnection: SmbConnection? = null,
        val isConfigured: Boolean = false
    )

    private val _uiState = MutableLiveData(UiState())
    val uiState: LiveData<UiState> = _uiState

    fun loadConfiguration() {
        viewModelScope.launch {
            try {
                val localFolder = withContext(Dispatchers.IO) {
                    configRepository.getLocalFolder().get()
                }
                val smbConnection = withContext(Dispatchers.IO) {
                    configRepository.getSmbConnection().get()
                }
                
                _uiState.value = UiState(
                    localFolder = localFolder,
                    smbConnection = smbConnection,
                    isConfigured = localFolder != null && smbConnection != null
                )
            } catch (e: Exception) {
                _uiState.value = UiState()
            }
        }
    }
    
    fun refresh() {
        loadConfiguration()
    }
}
