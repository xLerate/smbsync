package com.modernsmbsync.ui.destination

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.data.local.LocalFileRepository
import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.media.MediaDateReader
import com.modernsmbsync.data.settings.SettingsRepository
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TimeRangeKind
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.naming.CollisionResolver
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.TargetPathResolver
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/** Edits the copy destination in place (FR-028–FR-036); the root folder is chosen in the folder chooser. */
class DestinationViewModel(
    private val settingsRepository: SettingsRepository,
    private val savedStateHandle: SavedStateHandle,
    /** Sources for the pattern preview's sample file (FR-019); without them the preview uses [today]. */
    private val localFileRepository: LocalFileRepository? = null,
    private val mediaDateReader: MediaDateReader? = null,
    /** Earlier copies make a saved pattern change show a notice (FR-024). */
    private val operationRepository: OperationRepository? = null,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {
    private val state = MutableStateFlow(DestinationUiState())
    val uiState: StateFlow<DestinationUiState> = state.asStateFlow()

    private var connection: SmbConnection? = null
    private var savedPattern = ""
    private var savedFilter: FileFilter? = null
    private var sample: Sample? = null
    private var sampleDate: FileDate? = null
    private var sampleJob: Job? = null

    /** The newest local file, or null when there is none. */
    private class Sample(val file: SourceFile?)

    init {
        viewModelScope.launch {
            savedPattern = settingsRepository.pathPattern.first()
            val filter = settingsRepository.fileFilter.first()
            savedFilter = filter
            state.update {
                it.copy(
                    pattern = validated(PatternUiState(savedPattern, savedPattern.length, savedPattern.length)),
                    filter = FilterUi.of(filter),
                )
            }
            settingsRepository.smbConnection.collect { saved ->
                connection = saved
                state.update {
                    it.copy(
                        share = saved?.let { c -> ShareUi("\\\\${c.host}\\${c.share}", c.username) },
                        folder = if (saved?.remoteFolderSelected == true) {
                            FolderUi.Selected(saved.remotePath)
                        } else {
                            FolderUi.NotSelected
                        },
                    )
                }
                refreshPreview()
            }
        }
        viewModelScope.launch {
            savedStateHandle.getStateFlow(KEY_OPEN_FOLDER_CHOOSER, false).collect { open ->
                if (open) {
                    savedStateHandle[KEY_OPEN_FOLDER_CHOOSER] = false
                    state.update { it.copy(chooserOpen = true) }
                }
            }
        }
    }

    fun onEvent(event: DestinationEvent) {
        when (event) {
            // Navigation is handled by the screen's route.
            DestinationEvent.OpenShare -> Unit

            DestinationEvent.OpenFolderChooser ->
                if (state.value.sectionsEnabled) state.update { it.copy(chooserOpen = true) }

            DestinationEvent.CloseFolderChooser -> state.update { it.copy(chooserOpen = false) }

            is DestinationEvent.FolderSelected -> {
                state.update { it.copy(chooserOpen = false) }
                viewModelScope.launch(NonCancellable) { settingsRepository.saveRemotePath(event.path) }
            }

            is DestinationEvent.PatternChanged -> {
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

            is DestinationEvent.InsertVariable -> {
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

            DestinationEvent.PatternCommitted -> commitPattern()

            DestinationEvent.NoticeDismissed -> state.update { it.copy(patternNotice = false) }

            is DestinationEvent.ToggleAllTypes -> applyFilter { it.copy(allTypes = event.on) }

            is DestinationEvent.ToggleKind -> applyFilter {
                it.copy(kinds = if (event.kind in it.kinds) it.kinds - event.kind else it.kinds + event.kind)
            }

            is DestinationEvent.ExtensionsChanged -> state.update {
                it.copy(filter = it.filter.copy(extensions = event.text))
            }

            DestinationEvent.ExtensionsCommitted -> applyFilter {
                it.copy(extensions = FileFilter.formatExtensions(FileFilter.parseExtensions(it.extensions)))
            }

            is DestinationEvent.RangeSelected -> applyFilter { it.copy(range = event.range) }

            is DestinationEvent.CustomFrom -> applyFilter { it.copy(range = TimeRangeKind.CUSTOM, from = event.date) }

            is DestinationEvent.CustomTo -> applyFilter { it.copy(range = TimeRangeKind.CUSTOM, to = event.date) }
        }
    }

    /** Saves a valid filter right away; otherwise shows the error and keeps the last valid one (FR-036). */
    private fun applyFilter(transform: (FilterUi) -> FilterUi) {
        val edited = transform(state.value.filter)
        val filter = edited.toFilter()
        val error = filter?.validate()
        state.update { it.copy(filter = edited.copy(error = error)) }
        if (filter == null || error != null || filter == savedFilter) return
        savedFilter = filter
        viewModelScope.launch(NonCancellable) { settingsRepository.saveFileFilter(filter) }
    }

    /** Saves a valid, changed pattern; runs even while the screen is being left. */
    private fun commitPattern() {
        val pattern = state.value.pattern
        val text = pattern.text.trim()
        if (pattern.error != null || text == savedPattern) return
        savedPattern = text
        viewModelScope.launch(NonCancellable) {
            settingsRepository.savePathPattern(text)
            if (operationRepository?.latest()?.first() != null) state.update { it.copy(patternNotice = true) }
        }
    }

    private fun updatePattern(transform: (PatternUiState) -> PatternUiState) =
        state.update { it.copy(pattern = transform(it.pattern)) }

    private fun validated(pattern: PatternUiState): PatternUiState =
        pattern.copy(error = PathPattern.parse(pattern.text.trim()) as? PatternResult.Invalid)

    private fun refreshPreview() {
        val parsed = (PathPattern.parse(state.value.pattern.text.trim()) as? PatternResult.Valid)?.pattern
        if (parsed == null || parsed.isEmpty || connection == null) {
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
        val saved = connection ?: return ""
        val root = if (saved.remoteFolderSelected) saved.remotePath else ""
        val segments = listOf(saved.share) + root.split('/') + tail.split('/')
        return "\\\\" + (listOf(saved.host) + segments.filter { it.isNotEmpty() }).joinToString("\\")
    }

    override fun onCleared() = commitPattern()

    companion object {
        /** Set on this screen's back stack entry after a server or share change (folder reset). */
        const val KEY_OPEN_FOLDER_CHOOSER = "openFolderChooser"
        private const val SAMPLE_NAME = "IMG_0001.jpg"
    }
}
