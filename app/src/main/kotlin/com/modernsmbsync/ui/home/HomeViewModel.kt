package com.modernsmbsync.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.network.NetworkMonitor
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.localfolder.describe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import java.util.UUID

@Suppress("UnusedPrivateProperty")
class HomeViewModel(
    settingsRepository: SettingsRepository,
    localFileRepository: LocalFileRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
    networkMonitor: NetworkMonitor,
    private val copyStateHolder: CopyStateHolder,
    operationRepository: OperationRepository,
    /** Closing an SMB session is blocking network I/O. */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val newOperationId: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    // Recounted on every (re)subscription so the recursive count is fresh when the user returns (FR-003).
    @OptIn(ExperimentalCoroutinesApi::class)
    private val local = settingsRepository.localFolder.transformLatest { folder ->
        emit(LocalFolderUiState.Loading)
        emit(localFileRepository.describe(folder))
    }

    val uiState: StateFlow<HomeUiState> = combine(local, settingsRepository.smbConnection, ::HomeUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    private val effectChannel = Channel<HomeEffect>(Channel.BUFFERED)
    val effects: Flow<HomeEffect> = effectChannel.receiveAsFlow()

    fun onEvent(event: HomeEvent) {
        TODO("T095 $event")
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
