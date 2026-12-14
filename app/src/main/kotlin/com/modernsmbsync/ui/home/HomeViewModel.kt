package com.modernsmbsync.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.R
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.network.NetworkMonitor
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.messageRes
import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.ui.localfolder.LocalFolderUiState
import com.modernsmbsync.ui.localfolder.describe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID

@Suppress("LongParameterList")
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

    private val server = settingsRepository.smbConnection.map {
        it to (it != null && credentialRepository.hasPassword())
    }

    private val copyStep = MutableStateFlow<CopyStep>(CopyStep.Idle)
    private var preflightJob: Job? = null

    private val copyStatus = combine(
        networkMonitor.isOnline,
        copyStateHolder.isRunning,
        // Don't hold the whole screen back until the database answers.
        operationRepository.latest().onStart { emit(null) },
        copyStep,
        ::CopyStatus,
    )

    val uiState: StateFlow<HomeUiState> = combine(local, server, copyStatus) { local, (connection, hasPassword), copy ->
        HomeUiState(
            local = local,
            smbConnection = connection,
            hasPassword = hasPassword,
            isOnline = copy.isOnline,
            isRunning = copy.isRunning,
            lastOperation = copy.lastOperation,
            copyStep = copy.step,
        )
    }.combine(settingsRepository.pathPattern) { state, pattern -> state.copy(pathPattern = pattern) }
        .combine(settingsRepository.fileFilter) { state, filter -> state.copy(fileFilter = filter) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

    private val effectChannel = Channel<HomeEffect>(Channel.BUFFERED)
    val effects: Flow<HomeEffect> = effectChannel.receiveAsFlow()

    fun onEvent(event: HomeEvent) {
        when (event) {
            HomeEvent.CopyNow -> copyNow()

            HomeEvent.Confirm -> confirm()

            HomeEvent.Dismiss -> {
                preflightJob?.cancel()
                copyStep.value = CopyStep.Idle
            }
        }
    }

    private fun copyNow() {
        val state = uiState.value
        if (!state.canCopy) return
        val local = state.local as LocalFolderUiState.Selected
        val connection = state.smbConnection ?: return
        if (local.fileCount == 0) {
            copyStep.value = CopyStep.Failed(R.string.home_copy_empty)
            return
        }
        copyStep.value = CopyStep.Checking
        preflightJob = viewModelScope.launch {
            val error = preflight(connection)
            copyStep.value = if (error == null) {
                CopyStep.Confirm(local.fileCount, local.totalSizeBytes)
            } else {
                CopyStep.Failed(error.messageRes())
            }
        }
    }

    /** Opens a session and lists the target folder (FR-022); returns the failure, if any. */
    private suspend fun preflight(connection: SmbConnection): SmbErrorType? = try {
        withTimeout(PREFLIGHT_TIMEOUT_MS) {
            val credential =
                credentialRepository.loadPassword() ?: return@withTimeout SmbErrorType.AUTHENTICATION_FAILED
            when (val opened = smbGateway.open(connection, credential)) {
                is SmbResult.Err -> opened.type

                is SmbResult.Ok -> try {
                    (opened.value.listFolders(connection.remotePath) as? SmbResult.Err)?.type
                } finally {
                    withContext(NonCancellable + ioDispatcher) { runCatching { opened.value.close() } }
                }
            }
        }
    } catch (_: TimeoutCancellationException) {
        SmbErrorType.TIMEOUT
    }

    private fun confirm() {
        if (copyStep.value !is CopyStep.Confirm || uiState.value.isRunning) return
        val operationId = newOperationId()
        copyStateHolder.request(operationId)
        copyStep.value = CopyStep.Idle
        effectChannel.trySend(HomeEffect.StartCopy(operationId))
    }

    private data class CopyStatus(
        val isOnline: Boolean,
        val isRunning: Boolean,
        val lastOperation: CopyOperation?,
        val step: CopyStep,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val PREFLIGHT_TIMEOUT_MS = 10_000L
    }
}
