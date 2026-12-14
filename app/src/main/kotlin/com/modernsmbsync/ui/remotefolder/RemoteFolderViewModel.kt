package com.modernsmbsync.ui.remotefolder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.credentials.CredentialRepository
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.media.MediaDateReader
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.data.smb.SmbGateway
import com.modernsmbsync.data.smb.SmbSession
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.naming.CollisionResolver
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.TargetPathResolver
import com.modernsmbsync.ui.remotefolder.RemoteFolderUiState.Listing
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/** Browses the saved share's folders over one session, which is reopened only after a connection error. */
class RemoteFolderViewModel(
    private val settingsRepository: SettingsRepository,
    private val credentialRepository: CredentialRepository,
    private val smbGateway: SmbGateway,
    /** Closing an SMB session is blocking network I/O. */
    private val closeDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Sources for the pattern preview's sample file (FR-019); without them the preview uses [today]. */
    private val localFileRepository: LocalFileRepository? = null,
    private val mediaDateReader: MediaDateReader? = null,
    /** Earlier copies make a pattern change ask first (FR-024). */
    private val operationRepository: OperationRepository? = null,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val state = MutableStateFlow(RemoteFolderUiState())
    val uiState: StateFlow<RemoteFolderUiState> = state.asStateFlow()

    private val effectChannel = Channel<RemoteFolderEffect>(Channel.BUFFERED)
    val effects: Flow<RemoteFolderEffect> = effectChannel.receiveAsFlow()

    private var session: SmbSession? = null
    private var listJob: Job? = null

    private var host = ""
    private var savedPattern = ""
    private var sample: Sample? = null
    private var sampleDate: FileDate? = null
    private var sampleJob: Job? = null

    /** The newest local file, or null when there is none. */
    private class Sample(val file: SourceFile?)

    init {
        list("")
        viewModelScope.launch {
            host = settingsRepository.smbConnection.first()?.host.orEmpty()
            savedPattern = settingsRepository.pathPattern.first()
            if (savedPattern.isNotEmpty()) {
                state.update {
                    it.copy(
                        pattern = validated(
                            it.pattern.copy(
                                text = savedPattern,
                                selectionStart = savedPattern.length,
                                selectionEnd = savedPattern.length,
                                expanded = true,
                            ),
                        ),
                    )
                }
                refreshPreview()
            }
        }
    }

    fun onEvent(event: RemoteFolderEvent) {
        val current = state.value
        when (event) {
            is RemoteFolderEvent.Open -> list(event.folder.path)

            is RemoteFolderEvent.NavigateTo -> list(event.path)

            RemoteFolderEvent.Up -> if (current.canGoUp) list(current.path.substringBeforeLast('/', ""))

            RemoteFolderEvent.Retry -> list(current.path)

            RemoteFolderEvent.Select -> if (current.canSelect) select(current.path)

            RemoteFolderEvent.TogglePattern -> updatePattern { it.copy(expanded = !it.expanded) }

            is RemoteFolderEvent.PatternChanged -> {
                updatePattern {
                    validated(
                        it.copy(
                            text = event.text,
                            selectionStart = event.selectionStart,
                            selectionEnd = event.selectionEnd,
                        ),
                    )
                }
                refreshPreview()
            }

            is RemoteFolderEvent.InsertVariable -> {
                updatePattern {
                    val start = minOf(it.selectionStart, it.selectionEnd).coerceIn(0, it.text.length)
                    val end = maxOf(it.selectionStart, it.selectionEnd).coerceIn(start, it.text.length)
                    val token = event.variable.placeholder
                    val cursor = start + token.length
                    validated(
                        it.copy(
                            text = it.text.replaceRange(start, end, token),
                            selectionStart = cursor,
                            selectionEnd = cursor,
                        ),
                    )
                }
                refreshPreview()
            }

            RemoteFolderEvent.ConfirmPatternChange -> {
                updatePattern { it.copy(showChangeDialog = false) }
                if (current.canSelect) save(current.path)
            }

            RemoteFolderEvent.DismissPatternChange -> updatePattern { it.copy(showChangeDialog = false) }
        }
    }

    private fun updatePattern(transform: (PatternUiState) -> PatternUiState) =
        state.update { it.copy(pattern = transform(it.pattern)) }

    private fun validated(pattern: PatternUiState): PatternUiState =
        pattern.copy(error = PathPattern.parse(pattern.text.trim()) as? PatternResult.Invalid)

    private fun refreshPreview() {
        val parsed = (PathPattern.parse(state.value.pattern.text.trim()) as? PatternResult.Valid)?.pattern
        if (parsed == null || parsed.isEmpty) {
            updatePattern { it.copy(preview = PatternPreview.Hidden) }
            return
        }
        val current = sample
        val date = sampleDate
        if (current == null || (parsed.hasVariables && date == null)) {
            updatePattern { it.copy(preview = PatternPreview.Loading) }
            loadSample(parsed.hasVariables)
            return
        }
        updatePattern { it.copy(preview = PatternPreview.Ready(previewPath(parsed, current.file, date))) }
    }

    private fun loadSample(needDate: Boolean) {
        if (sampleJob?.isActive == true) return
        sampleJob = viewModelScope.launch {
            val loaded = sample ?: Sample(newestLocalFile()).also { sample = it }
            if (needDate && sampleDate == null) {
                val file = loaded.file
                sampleDate = if (file != null && mediaDateReader != null) {
                    mediaDateReader.dateOf(file)
                } else {
                    FileDate.Known(today(), DateSource.LAST_MODIFIED)
                }
            }
            sampleJob = null
            refreshPreview()
        }
    }

    private suspend fun newestLocalFile(): SourceFile? {
        val repository = localFileRepository ?: return null
        val folder = settingsRepository.localFolder.first() ?: return null
        return try {
            repository.listFilesRecursive(folder.treeUri).maxByOrNull { it.lastModifiedMs }
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            null
        }
    }

    private fun previewPath(pattern: PathPattern, file: SourceFile?, date: FileDate?): String {
        val tail = if (pattern.hasVariables) {
            val folder = TargetPathResolver.targetFor(pattern, date ?: FileDate.Unknown).folder
            val name = file?.relativePath?.substringAfterLast('/') ?: SAMPLE_NAME
            "$folder/${CollisionResolver.safeName(name)}"
        } else {
            "${TargetPathResolver.targetFor(pattern, FileDate.Unknown).folder}/${file?.relativePath ?: SAMPLE_NAME}"
        }
        val segments = listOf(state.value.share) + state.value.path.split('/') + tail.split('/')
        return "\\\\" + (listOf(host) + segments.filter { it.isNotEmpty() }).joinToString("\\")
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
        val connection = settingsRepository.smbConnection.first() ?: return null
        state.update {
            it.copy(share = connection.share, host = connection.host, needsSelection = !connection.remoteFolderSelected)
        }
        val credential = credentialRepository.loadPassword() ?: return null
        return smbGateway.open(connection, credential)
    }

    private fun select(path: String) {
        viewModelScope.launch {
            val pattern = state.value.pattern.text.trim()
            if (pattern != savedPattern && operationRepository?.latest()?.first() != null) {
                updatePattern { it.copy(showChangeDialog = true) }
            } else {
                save(path)
            }
        }
    }

    private fun save(path: String) {
        viewModelScope.launch {
            val pattern = state.value.pattern.text.trim()
            settingsRepository.saveRemotePath(path)
            settingsRepository.savePathPattern(pattern)
            savedPattern = pattern
            effectChannel.send(RemoteFolderEffect.Selected)
        }
    }

    private fun dropSession() {
        val stale = session ?: return
        session = null
        CoroutineScope(closeDispatcher).launch { runCatching { stale.close() } }
    }

    override fun onCleared() = dropSession()

    private companion object {
        const val LIST_TIMEOUT_MS = 10_000L
        const val SAMPLE_NAME = "IMG_0001.jpg"

        /** Errors about the folder itself; the session stays usable. */
        val SESSION_INTACT = setOf(SmbErrorType.PATH_NOT_FOUND, SmbErrorType.ACCESS_DENIED)

        fun normalize(path: String) = path.replace('\\', '/').split('/').filter { it.isNotEmpty() }.joinToString("/")
    }
}
