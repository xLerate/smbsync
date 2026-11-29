package com.modernsmbsync.ui.smbconfig

import androidx.lifecycle.ViewModel
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

@Suppress("UnusedPrivateProperty")
class SmbConfigViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
) : ViewModel() {
    val uiState: StateFlow<SmbConfigUiState> get() = TODO("T053")
    val effects: Flow<SmbConfigEffect> get() = TODO("T053")

    fun onEvent(event: SmbConfigEvent): Unit = TODO("T053 $event")
}
