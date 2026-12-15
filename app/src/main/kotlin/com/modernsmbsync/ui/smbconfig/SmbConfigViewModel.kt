package com.modernsmbsync.ui.smbconfig

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.discovery.DiscoveredServer
import com.modernsmbsync.data.discovery.DiscoveryUpdate
import com.modernsmbsync.data.discovery.ServerDiscovery
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.model.SmbValidationError.Field
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SmbConfigViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
    private val serverDiscovery: ServerDiscovery = NoServerDiscovery,
) : ViewModel() {
    private val state = MutableStateFlow(SmbConfigUiState())
    val uiState: StateFlow<SmbConfigUiState> = state.asStateFlow()

    private val effectChannel = Channel<SmbConfigEffect>(Channel.BUFFERED)
    val effects: Flow<SmbConfigEffect> = effectChannel.receiveAsFlow()

    private var saved: SmbConnection? = null
    private var testJob: Job? = null
    private var discoveryJob: Job? = null
    private var shareJob: Job? = null

    init {
        viewModelScope.launch {
            val connection = settingsRepository.smbConnection.first()
            saved = connection
            val hasPassword = credentialRepository.hasPassword()
            state.update {
                it.copy(
                    host = connection?.host.orEmpty(),
                    share = connection?.share.orEmpty(),
                    domain = connection?.domain.orEmpty(),
                    username = connection?.username.orEmpty(),
                    hasStoredPassword = hasPassword,
                    isLoading = false,
                    original = connection,
                )
            }
        }
    }

    fun onEvent(event: SmbConfigEvent) {
        when (event) {
            is SmbConfigEvent.HostChanged -> edit(Field.HOST) { copy(host = event.value) }

            is SmbConfigEvent.ShareChanged -> edit(Field.SHARE) { copy(share = event.value) }

            is SmbConfigEvent.DomainChanged -> edit(null) { copy(domain = event.value) }

            is SmbConfigEvent.UsernameChanged -> edit(Field.USERNAME) { copy(username = event.value) }

            is SmbConfigEvent.PasswordChanged -> edit(null) { copy(password = event.value, passwordEdited = true) }

            SmbConfigEvent.TestConnection -> testConnection()

            SmbConfigEvent.Save -> save(confirmed = false)

            SmbConfigEvent.ConfirmSave -> save(confirmed = true)

            SmbConfigEvent.DismissWarning -> state.update { it.copy(showUntestedWarning = false) }

            SmbConfigEvent.FindServers -> findServers()

            SmbConfigEvent.StopDiscovery -> stopDiscovery()

            SmbConfigEvent.DismissDiscovery -> closeDiscovery()

            is SmbConfigEvent.ServerPicked -> {
                closeDiscovery()
                edit(Field.HOST) { copy(host = event.address) }
            }

            SmbConfigEvent.ChooseShare -> chooseShare()

            is SmbConfigEvent.SharePicked -> {
                closeSharePicker()
                edit(Field.SHARE) { copy(share = event.name) }
                testConnection()
            }

            SmbConfigEvent.DismissSharePicker -> closeSharePicker()
        }
    }

    /** Discovery never reads credentials (FR-007); the saved server is marked as current. */
    private fun findServers() {
        discoveryJob?.cancel()
        state.update { it.copy(discovery = DiscoveryState.Scanning(emptyList())) }
        discoveryJob = viewModelScope.launch {
            val savedHost = settingsRepository.smbConnection.first()?.host?.trim().orEmpty()
            var servers = emptyList<DiscoveredServer>()
            var unavailable: DiscoveryUpdate.Unavailable? = null
            serverDiscovery.discover(ServerDiscovery.DEFAULT_TIMEOUT_MS).collect { update ->
                when (update) {
                    is DiscoveryUpdate.Servers -> {
                        servers = update.servers.map { it.copy(isCurrent = it.matches(savedHost)) }
                        state.update { it.copy(discovery = DiscoveryState.Scanning(servers)) }
                    }

                    is DiscoveryUpdate.Unavailable -> unavailable = update
                }
            }
            state.update {
                it.copy(
                    discovery = unavailable?.let { u -> DiscoveryState.Unavailable(u.reason) }
                        ?: DiscoveryState.Finished(servers),
                )
            }
        }
    }

    private fun DiscoveredServer.matches(savedHost: String) = savedHost.isNotEmpty() &&
        (address.equals(savedHost, ignoreCase = true) || displayName.equals(savedHost, ignoreCase = true))

    /** Ends the scan early but keeps the picker and the servers found so far. */
    private fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
        state.update {
            val scanning = it.discovery as? DiscoveryState.Scanning ?: return@update it
            it.copy(discovery = DiscoveryState.Finished(scanning.servers))
        }
    }

    private fun closeDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
        state.update { it.copy(discovery = DiscoveryState.Idle) }
    }

    private fun chooseShare() {
        val current = state.value
        if (!current.canChooseShare) return
        state.update { it.copy(shareList = ShareListState.Loading) }
        shareJob = viewModelScope.launch {
            val credential = credentialFor(current)
            val result = try {
                withTimeoutOrNull(TEST_TIMEOUT_MS) {
                    smbGateway.listShares(
                        current.host.trim(),
                        current.domain.trim(),
                        current.username.trim(),
                        credential,
                    )
                }
            } finally {
                credential.wipe()
            }
            state.update {
                it.copy(
                    shareList = when (result) {
                        null -> ShareListState.Failed(SmbErrorType.TIMEOUT)

                        is SmbResult.Err -> ShareListState.Failed(result.type)

                        is SmbResult.Ok -> if (result.value.isEmpty()) {
                            ShareListState.Empty
                        } else {
                            ShareListState.Loaded(
                                result.value,
                            )
                        }
                    },
                )
            }
        }
    }

    private fun closeSharePicker() {
        shareJob?.cancel()
        shareJob = null
        state.update { it.copy(shareList = ShareListState.Idle) }
    }

    /** Any edit invalidates a previous test result. */
    private fun edit(field: Field?, change: SmbConfigUiState.() -> SmbConfigUiState) {
        testJob?.cancel()
        state.update {
            it.change().copy(touched = it.touched + listOfNotNull(field), test = ConnectionTestState.NotTested)
        }
    }

    private fun testConnection() {
        val current = state.value
        if (!current.canTest) return
        state.update { it.copy(test = ConnectionTestState.Testing) }
        testJob = viewModelScope.launch {
            val credential = credentialFor(current)
            val result = withTimeoutOrNull(TEST_TIMEOUT_MS) {
                smbGateway.testConnection(current.toConnection(), credential)
            }
            credential.wipe()
            state.update {
                it.copy(
                    test = when (result) {
                        null -> ConnectionTestState.Failed(SmbErrorType.TIMEOUT)

                        is ConnectionTestResult.Success ->
                            ConnectionTestState.Success(result.dialect, result.signed, result.encrypted)

                        is ConnectionTestResult.Failure -> ConnectionTestState.Failed(result.reason)
                    },
                )
            }
        }
    }

    private suspend fun credentialFor(current: SmbConfigUiState): SmbCredential =
        if (current.showsStoredPasswordPlaceholder) {
            credentialRepository.loadPassword() ?: SmbCredential(CharArray(0))
        } else {
            SmbCredential(current.password.toCharArray())
        }

    private fun save(confirmed: Boolean) {
        val current = state.value
        if (!current.canSave) return
        if (!confirmed && current.test == ConnectionTestState.NotTested) {
            state.update { it.copy(showUntestedWarning = true) }
            return
        }
        state.update { it.copy(showUntestedWarning = false) }
        viewModelScope.launch {
            val edited = current.toConnection()
            val previous = saved
            val folderReset = previous == null ||
                !previous.host.equals(edited.host, ignoreCase = true) ||
                !previous.share.equals(edited.share, ignoreCase = true)
            settingsRepository.saveSmbConnection(connectionToSave(edited))
            if (!current.showsStoredPasswordPlaceholder) {
                val password = current.password.toCharArray()
                credentialRepository.savePassword(password)
                password.fill('\u0000')
            }
            effectChannel.send(SmbConfigEffect.Saved(folderReset))
        }
    }

    /** A new server starts without a selected folder; an edited one keeps it only on the same share (FR-012). */
    private fun connectionToSave(edited: SmbConnection): SmbConnection =
        saved?.withServer(edited.host, edited.share, edited.domain, edited.username)
            ?: edited.copy(remoteFolderSelected = false)

    private companion object {
        const val TEST_TIMEOUT_MS = 10_000L
    }
}

private object NoServerDiscovery : ServerDiscovery {
    override fun discover(timeoutMs: Long) = emptyFlow<DiscoveryUpdate>()
}
