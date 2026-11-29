package com.modernsmbsync.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.SmbConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HomeViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {

    data class UiState(
        val localFolder: LocalFolder? = null,
        val smbConnection: SmbConnection? = null,
        val isConfigured: Boolean = false,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun loadConfiguration() {
        viewModelScope.launch {
            try {
                val localFolder = settingsRepository.localFolder.first()
                val smbConnection = settingsRepository.smbConnection.first()

                _uiState.value = UiState(
                    localFolder = localFolder,
                    smbConnection = smbConnection,
                    isConfigured = localFolder != null && smbConnection != null,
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
