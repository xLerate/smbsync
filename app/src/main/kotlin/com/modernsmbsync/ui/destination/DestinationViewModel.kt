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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/** The Destination hub and its pattern and filter editors, which save only with Save (FR-045, FR-047). */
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

    private val effectChannel = Channel<DestinationEffect>(Channel.BUFFERED)
    val effects: Flow<DestinationEffect> = effectChannel.receiveAsFlow()

    private var connection: SmbConnection? = null
    private var sample: Sample? = null
    private var sampleDate: FileDate? = null
    private var sampleJob: Job? = null

    /** The newest local file, or null when there is none. */
    private class Sample(val file: SourceFile?)

    init {
        viewModelScope.launch {
            val pattern = settingsRepository.pathPattern.first()
            val filter = settingsRepository.fileFilter.first()
            state.update {
                it.copy(
                    savedPattern = pattern,
                    savedFilter = filter,
                    pattern = validated(PatternUiState(pattern, pattern.length, pattern.length)),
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
            savedStateHandle.getStateFlow(KEY_SAVED, false).collect { saved ->
                if (saved) {
                    savedStateHandle[KEY_SAVED] = false
                    state.update { it.copy(savedMessage = true) }
                }
            }
        }
    }

    fun onEvent(event: DestinationEvent) {
        when (event) {
            // Navigation is handled by the screen's route.
            DestinationEvent.OpenShare, DestinationEvent.OpenFolder -> Unit

            DestinationEvent.OpenPattern -> {
                val saved = state.value.savedPattern
                updatePattern { validated(PatternUiState(saved, saved.length, saved.length)) }
                refreshPreview()
            }

            DestinationEvent.OpenFilter -> state.update { current ->
                current.copy(filter = current.savedFilter?.let(FilterUi::of) ?: FilterUi())
            }

            is DestinationEvent.FolderSelected -> {
                state.update { it.copy(savedMessage = true) }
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

            DestinationEvent.SavePattern -> savePattern()

            DestinationEvent.NoticeDismissed -> {
                state.update { it.copy(patternNotice = false) }
                effectChannel.trySend(DestinationEffect.EditorDone)
            }

            DestinationEvent.SaveFilter -> saveFilter()

            DestinationEvent.SavedMessageShown -> state.update { it.copy(savedMessage = false) }

            is DestinationEvent.ToggleAllTypes -> editFilter { it.copy(allTypes = event.on) }

            is DestinationEvent.ToggleKind -> editFilter {
                it.copy(kinds = if (event.kind in it.kinds) it.kinds - event.kind else it.kinds + event.kind)
            }

            is DestinationEvent.ExtensionsChanged -> editFilter { it.copy(extensions = event.text) }

            DestinationEvent.ExtensionsCommitted -> editFilter {
                it.copy(extensions = FileFilter.formatExtensions(FileFilter.parseExtensions(it.extensions)))
            }

            is DestinationEvent.RangeSelected -> editFilter { it.copy(range = event.range) }

            is DestinationEvent.CustomFrom -> editFilter { it.copy(range = TimeRangeKind.CUSTOM, from = event.date) }

            is DestinationEvent.CustomTo -> editFilter { it.copy(range = TimeRangeKind.CUSTOM, to = event.date) }
        }
    }

    /** Updates the draft and shows its error; nothing is saved before Save (FR-047). */
    private fun editFilter(transform: (FilterUi) -> FilterUi) {
        val edited = transform(state.value.filter)
        state.update { it.copy(filter = edited.copy(error = edited.toFilter()?.validate())) }
    }

    private fun saveFilter() {
        val current = state.value
        if (!current.canSaveFilter) return
        val filter = current.filter.toFilter() ?: return
        state.update {
            it.copy(savedFilter = filter, filter = FilterUi.of(filter), savedMessage = true)
        }
        viewModelScope.launch(NonCancellable) {
            settingsRepository.saveFileFilter(filter)
            effectChannel.send(DestinationEffect.EditorDone)
        }
    }

    /** Saves a valid, changed pattern; with earlier copies the FR-024 notice closes the editor when dismissed. */
    private fun savePattern() {
        val current = state.value
        if (!current.canSavePattern) return
        val text = current.pattern.text.trim()
        state.update { it.copy(savedPattern = text, savedMessage = true) }
        viewModelScope.launch(NonCancellable) {
            settingsRepository.savePathPattern(text)
            if (operationRepository?.latest()?.first() != null) {
                state.update { it.copy(patternNotice = true) }
            } else {
                effectChannel.send(DestinationEffect.EditorDone)
            }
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

    companion object {
        /** Set on the hub's back stack entry by screens that saved something, to show "Saved" (R7). */
        const val KEY_SAVED = "saved"
        private const val SAMPLE_NAME = "IMG_0001.jpg"
    }
}
