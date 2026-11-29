package com.modernsmbsync.ui.remotefolder

import androidx.lifecycle.ViewModel
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

@Suppress("UnusedPrivateProperty", "UNUSED_PARAMETER")
class RemoteFolderViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
    private val closeDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    val uiState: StateFlow<RemoteFolderUiState> = MutableStateFlow(RemoteFolderUiState())
    val effects: Flow<RemoteFolderEffect> = emptyFlow()

    fun onEvent(event: RemoteFolderEvent) = Unit
}
