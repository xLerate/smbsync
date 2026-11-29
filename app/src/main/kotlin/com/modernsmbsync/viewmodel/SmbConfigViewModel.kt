package com.modernsmbsync.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.domain.model.ConnectionTestResult
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbCredential
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SmbConfigViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
) : ViewModel() {

    enum class ConnectionState { UNTESTED, TESTING, CONNECTED, FAILED }

    private val _server = MutableLiveData("")
    val server: LiveData<String> = _server

    private val _share = MutableLiveData("")
    val share: LiveData<String> = _share

    private val _username = MutableLiveData("")
    val username: LiveData<String> = _username

    private val _password = MutableLiveData("")
    val password: LiveData<String> = _password

    private val _domain = MutableLiveData("")
    val domain: LiveData<String> = _domain

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    private val _connectionState = MutableLiveData(ConnectionState.UNTESTED)
    val connectionState: LiveData<ConnectionState> = _connectionState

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
                    host = _server.value ?: "",
                    share = _share.value ?: "",
                    domain = _domain.value ?: "",
                    username = _username.value ?: "",
                    remotePath = "",
                )

                val credential = SmbCredential((_password.value ?: "").toCharArray())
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
                    host = _server.value ?: "",
                    share = _share.value ?: "",
                    domain = _domain.value ?: "",
                    username = _username.value ?: "",
                    remotePath = "",
                )

                settingsRepository.saveSmbConnection(connection)
                credentialRepository.savePassword((_password.value ?: "").toCharArray())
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
