package com.modernsmbsync.ui.logs

import androidx.lifecycle.ViewModel
import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.LogRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.io.OutputStream
import java.time.ZoneId

@Suppress("UnusedPrivateProperty", "LongParameterList")
class LogViewerViewModel(
    private val operationId: String,
    private val logRepository: LogRepository,
    private val clock: Clock,
    /** Opens the SAF document for writing; null if it cannot be opened. */
    private val openOutput: (uri: String) -> OutputStream?,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    val uiState: StateFlow<LogViewerUiState> = MutableStateFlow(LogViewerUiState())

    val effects: Flow<LogViewerEffect> = emptyFlow()

    fun onEvent(event: LogViewerEvent) {
        TODO("T098 $event")
    }
}
