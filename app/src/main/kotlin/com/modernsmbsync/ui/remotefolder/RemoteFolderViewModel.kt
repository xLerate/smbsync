package com.modernsmbsync.ui.remotefolder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.naming.FileNameSanitizer
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Browses the saved share's folders for the folder chooser (FR-030) over one session, which is reopened only after
 * a connection error or a server/share change. Selecting reports the path through [onSelected]; it saves nothing.
 */
class RemoteFolderViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
    /** Closing an SMB session is blocking network I/O. */
    private val closeDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onSelected: (String) -> Unit = {},
) : ViewModel() {
    private val state = MutableStateFlow(RemoteFolderUiState())
    val uiState: StateFlow<RemoteFolderUiState> = state.asStateFlow()

    private var session: SmbSession? = null
    private var sessionTarget: Pair<String, String>? = null
    private var listJob: Job? = null
    private var openJob: Job? = null

    /** Starts browsing at the saved folder, or at the share root when none is selected. */
    fun open() {
        listJob?.cancel()
        openJob?.cancel()
        state.value = RemoteFolderUiState()
        openJob = viewModelScope.launch {
            val connection = settingsRepository.smbConnection.first()
            if (connection == null) {
                state.update { it.copy(listing = Listing.NotConfigured) }
                return@launch
            }
            if (sessionTarget != null && sessionTarget != connection.target()) dropSession()
            state.update {
                it.copy(
                    share = connection.share,
                    host = connection.host,
                    needsSelection = !connection.remoteFolderSelected,
                )
            }
            list(if (connection.remoteFolderSelected) connection.remotePath else "")
        }
    }

    fun onEvent(event: RemoteFolderEvent) {
        val current = state.value
        when (event) {
            is RemoteFolderEvent.Open -> list(event.folder.path)

            is RemoteFolderEvent.NavigateTo -> list(event.path)

            RemoteFolderEvent.Up -> if (current.canGoUp) list(current.path.substringBeforeLast('/', ""))

            RemoteFolderEvent.Retry -> list(current.path)

            RemoteFolderEvent.Select -> if (current.canSelect) onSelected(current.path)

            RemoteFolderEvent.NewFolder -> if (current.canCreateFolder) {
                state.update {
                    it.copy(newFolder = NewFolderUi())
                }
            }

            is RemoteFolderEvent.NewFolderNameChanged -> state.update {
                it.copy(
                    newFolder = it.newFolder?.copy(
                        name = event.name,
                        invalidName = !isValidName(event.name),
                        error = null,
                    ),
                )
            }

            RemoteFolderEvent.CreateFolder -> createFolder()

            RemoteFolderEvent.DismissNewFolder -> state.update { it.copy(newFolder = null) }
        }
    }

    private fun createFolder() {
        val dialog = state.value.newFolder?.takeIf { it.canCreate } ?: return
        val name = dialog.name.trim()
        val path = listOf(state.value.path, name).filter { it.isNotEmpty() }.joinToString("/")
        state.update { it.copy(newFolder = dialog.copy(creating = true)) }
        viewModelScope.launch {
            val result = withTimeoutOrNull(LIST_TIMEOUT_MS) {
                when (val opened = session?.let { SmbResult.Ok(it) } ?: openSession()) {
                    null -> SmbResult.Err(SmbErrorType.UNKNOWN, "not configured")
                    is SmbResult.Err -> opened
                    is SmbResult.Ok -> opened.value.also { session = it }.ensureDirectories(path)
                }
            } ?: SmbResult.Err(SmbErrorType.TIMEOUT, "timeout")
            when (result) {
                is SmbResult.Ok -> {
                    state.update { it.copy(newFolder = null) }
                    list(path)
                }

                is SmbResult.Err -> state.update {
                    it.copy(newFolder = it.newFolder?.copy(creating = false, error = result.type))
                }
            }
        }
    }

    private fun list(path: String) {
        if (state.value.listing == Listing.NotConfigured) return
        val target = normalize(path)
        listJob?.cancel()
        state.update { it.copy(path = target, listing = Listing.Loading) }
        listJob = viewModelScope.launch {
            val listing = withTimeoutOrNull(LIST_TIMEOUT_MS) { load(target) }
                ?: Listing.Error(SmbErrorType.TIMEOUT).also { dropSession() }
            state.update { it.copy(listing = listing) }
        }
    }

    private suspend fun load(path: String): Listing {
        val reused = session != null
        val current = session ?: when (val opened = openSession()) {
            null -> return Listing.NotConfigured
            is SmbResult.Err -> return Listing.Error(opened.type)
            is SmbResult.Ok -> opened.value.also { session = it }
        }
        return when (val result = current.listFolders(path)) {
            is SmbResult.Ok -> if (result.value.isEmpty()) {
                Listing.Empty
            } else {
                Listing.Folders(result.value.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }))
            }

            is SmbResult.Err -> when {
                result.type in SESSION_INTACT -> Listing.Error(result.type)

                else -> {
                    dropSession()
                    // An idle session may have been dropped by the server or the OS: reconnect once.
                    if (reused) load(path) else Listing.Error(result.type)
                }
            }
        }
    }

    /** Returns null when no connection or password is saved. */
    private suspend fun openSession(): SmbResult<SmbSession>? {
        val connection: SmbConnection = settingsRepository.smbConnection.first() ?: return null
        state.update {
            it.copy(share = connection.share, host = connection.host, needsSelection = !connection.remoteFolderSelected)
        }
        val credential = credentialRepository.loadPassword() ?: return null
        sessionTarget = connection.target()
        return smbGateway.open(connection, credential)
    }

    private fun dropSession() {
        val stale = session ?: return
        session = null
        CoroutineScope(closeDispatcher).launch { runCatching { stale.close() } }
    }

    override fun onCleared() = dropSession()

    private companion object {
        const val LIST_TIMEOUT_MS = 10_000L

        /** Errors about the folder itself; the session stays usable. */
        val SESSION_INTACT = setOf(SmbErrorType.PATH_NOT_FOUND, SmbErrorType.ACCESS_DENIED)

        fun SmbConnection.target() = host.lowercase() to share.lowercase()

        fun normalize(path: String) = path.replace('\\', '/').split('/').filter { it.isNotEmpty() }.joinToString("/")

        /** One folder name that the server accepts unchanged. */
        fun isValidName(name: String): Boolean {
            val trimmed = name.trim()
            return trimmed.isEmpty() ||
                (trimmed != "." && trimmed != ".." && FileNameSanitizer.sanitize(trimmed) == trimmed)
        }
    }
}
