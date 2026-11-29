package com.modernsmbsync.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.model.SmbConnection
import com.modernsmbsync.repository.ConfigRepository
import com.modernsmbsync.repository.SmbRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SmbConfigViewModel(
    private val configRepository: ConfigRepository,
    private val smbRepository: SmbRepository
) : ViewModel() {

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

    private val _connectionState = MutableLiveData(SmbConnection.ConnectionState.UNTESTED)
    val connectionState: LiveData<SmbConnection.ConnectionState> = _connectionState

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
                    _server.value ?: "",
                    _share.value ?: "",
                    _username.value ?: "",
                    _domain.value ?: "",
                    "",
                    SmbConnection.ConnectionState.UNTESTED,
                    null
                )
                
                val result = withContext(Dispatchers.IO) {
                    smbRepository.testConnection(connection, _password.value ?: "").get()
                }
                
                _connectionState.value = if (result.success()) {
                    SmbConnection.ConnectionState.CONNECTED
                } else {
                    SmbConnection.ConnectionState.FAILED
                }
                if (!result.success()) {
                    _errorMessage.value = result.message()
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message
                _connectionState.value = SmbConnection.ConnectionState.FAILED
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
                    _server.value ?: "",
                    _share.value ?: "",
                    _username.value ?: "",
                    _domain.value ?: "",
                    "",
                    _connectionState.value ?: SmbConnection.ConnectionState.UNTESTED,
                    null
                )
                
                withContext(Dispatchers.IO) {
                    configRepository.saveSmbConnection(connection).get()
                    configRepository.saveSmbPassword(_password.value ?: "").get()
                }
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
                val connection = withContext(Dispatchers.IO) {
                    configRepository.getSmbConnection().get()
                }
                val storedPassword = withContext(Dispatchers.IO) {
                    configRepository.getSmbPassword().get()
                }
                
                connection?.let {
                    _server.value = it.server()
                    _share.value = it.share()
                    _username.value = it.username()
                    _password.value = storedPassword ?: ""
                    _domain.value = it.domain() ?: ""
                    _connectionState.value = it.connectionState()
                }
            } catch (e: Exception) {
                _errorMessage.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }
}
