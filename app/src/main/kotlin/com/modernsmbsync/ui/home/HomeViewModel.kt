package com.modernsmbsync.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.localfolder.describe
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

class HomeViewModel(settingsRepository: SettingsRepository, localFileRepository: LocalFileRepository) :
    ViewModel() {

    // Recounted on every (re)subscription so the recursive count is fresh when the user returns (FR-003).
    @OptIn(ExperimentalCoroutinesApi::class)
    private val local = settingsRepository.localFolder.transformLatest { folder ->
        emit(LocalFolderUiState.Loading)
        emit(localFileRepository.describe(folder))
    }

    val uiState: StateFlow<HomeUiState> = combine(local, settingsRepository.smbConnection, ::HomeUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
