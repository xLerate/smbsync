package com.modernsmbsync.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SmbConfigViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
) : ViewModel() {

    enum class ConnectionState { UNTESTED, TESTING, CONNECTED, FAILED }

    private val _server = MutableStateFlow("")
    val server: StateFlow<String> = _server.asStateFlow()

    private val _share = MutableStateFlow("")
    val share: StateFlow<String> = _share.asStateFlow()

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _password = MutableStateFlow("")
    val password: StateFlow<String> = _password.asStateFlow()

    private val _domain = MutableStateFlow("")
    val domain: StateFlow<String> = _domain.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _connectionState = MutableStateFlow(ConnectionState.UNTESTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    fun updateServer(value: String) {
        _server.value = value
    }

    fun updateShare(value: String) {
        _share.value = value
    }

    fun updateUsername(value: String) {
        _username.value = value
    }

    fun updatePassword(value: String) {
        _password.value = value
    }

    fun updateDomain(value: String) {
        _domain.value = value
    }

    fun testConnection() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            try {
                val connection = SmbConnection(
                    host = _server.value,
                    share = _share.value,
                    domain = _domain.value,
                    username = _username.value,
                    remotePath = "",
                )

                val credential = SmbCredential((_password.value).toCharArray())
                when (val result = smbGateway.testConnection(connection, credential)) {
                    is ConnectionTestResult.Success -> _connectionState.value = ConnectionState.CONNECTED

                    is ConnectionTestResult.Failure -> {
                        _connectionState.value = ConnectionState.FAILED
                        _errorMessage.value = result.message
                    }
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message
                _connectionState.value = ConnectionState.FAILED
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun saveConfiguration() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null

            try {
                val connection = SmbConnection(
                    host = _server.value,
                    share = _share.value,
                    domain = _domain.value,
                    username = _username.value,
                    remotePath = "",
                )

                settingsRepository.saveSmbConnection(connection)
                credentialRepository.savePassword((_password.value).toCharArray())
            } catch (e: Exception) {
                _errorMessage.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadConfiguration() {
        viewModelScope.launch {
            _isLoading.value = true

            try {
                val connection = settingsRepository.smbConnection.first()
                val storedPassword = credentialRepository.loadPassword()?.password?.let(::String)

                connection?.let {
                    _server.value = it.host
                    _share.value = it.share
                    _username.value = it.username
                    _password.value = storedPassword ?: ""
                    _domain.value = it.domain
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }
}
