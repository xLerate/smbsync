package com.modernsmbsync.ui.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.R
import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.LogRepository
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Suppress("LongParameterList")
class LogViewerViewModel(
    private val operationId: String,
    private val logRepository: LogRepository,
    private val clock: Clock,
    /** Opens the SAF document for writing; null if it cannot be opened. */
    private val openOutput: (uri: String) -> OutputStream?,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(zone)
    private val fileNameFormat = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").withZone(zone)

    private val selected = MutableStateFlow(LogViewerUiState().selected)
    private val exportMessage = MutableStateFlow<Int?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val rows = selected.flatMapLatest { severities ->
        logRepository.entries(operationId, severities).map { entries -> entries.map(::toRow) }
    }

    val uiState: StateFlow<LogViewerUiState> = combine(selected, rows, exportMessage, ::LogViewerUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), LogViewerUiState())

    private val effectChannel = Channel<LogViewerEffect>(Channel.BUFFERED)
    val effects: Flow<LogViewerEffect> = effectChannel.receiveAsFlow()

    fun onEvent(event: LogViewerEvent) {
        when (event) {
            is LogViewerEvent.ToggleSeverity -> selected.update {
                if (event.severity in it) it - event.severity else it + event.severity
            }

            LogViewerEvent.Export -> {
                val stamp = fileNameFormat.format(Instant.ofEpochMilli(clock.nowEpochMs()))
                effectChannel.trySend(LogViewerEffect.ChooseExportFile("smbsync-log-$stamp.txt"))
            }

            is LogViewerEvent.ExportTo -> event.uri?.let(::export)

            LogViewerEvent.MessageShown -> exportMessage.value = null
        }
    }

    private fun export(uri: String) {
        viewModelScope.launch {
            val ok = try {
                withContext(ioDispatcher) {
                    openOutput(uri)?.use { logRepository.export(operationId, it) } != null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                false
            } catch (_: SecurityException) {
                false
            }
            exportMessage.value = if (ok) R.string.logs_export_done else R.string.logs_export_failed
        }
    }

    private fun toRow(entry: OperationLogEntry) = LogRow(
        id = entry.id,
        severity = entry.severity,
        time = timeFormat.format(Instant.ofEpochMilli(entry.timestampEpochMs)),
        path = entry.filePath,
        message = entry.message,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
