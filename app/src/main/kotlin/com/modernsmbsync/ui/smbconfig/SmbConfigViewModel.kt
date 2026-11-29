package com.modernsmbsync.ui.smbconfig

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbValidationError.Field
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SmbConfigViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
) : ViewModel() {
    private val state = MutableStateFlow(SmbConfigUiState())
    val uiState: StateFlow<SmbConfigUiState> = state.asStateFlow()

    private val effectChannel = Channel<SmbConfigEffect>(Channel.BUFFERED)
    val effects: Flow<SmbConfigEffect> = effectChannel.receiveAsFlow()

    private var saved: SmbConnection? = null
    private var testJob: Job? = null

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
        }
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
            settingsRepository.saveSmbConnection(current.toConnection(remotePathFor(current.toConnection())))
            if (!current.showsStoredPasswordPlaceholder) {
                val password = current.password.toCharArray()
                credentialRepository.savePassword(password)
                password.fill('\u0000')
            }
            effectChannel.send(SmbConfigEffect.Saved)
        }
    }

    /** The selected remote folder only stays valid on the same server and share. */
    private fun remotePathFor(connection: SmbConnection): String = saved
        ?.takeIf { it.host.equals(connection.host, ignoreCase = true) }
        ?.takeIf { it.share.equals(connection.share, ignoreCase = true) }
        ?.remotePath
        .orEmpty()

    private companion object {
        const val TEST_TIMEOUT_MS = 10_000L
    }
}
