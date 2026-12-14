package com.modernsmbsync.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.modernsmbsync.domain.copy.CopyStateHolder
import com.modernsmbsync.domain.copy.RunControl
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CopyProgressViewModel(copyStateHolder: CopyStateHolder, private val runControl: RunControl) : ViewModel() {
    private val confirmStop = MutableStateFlow(false)

    val uiState: StateFlow<CopyProgressUiState> =
        combine(copyStateHolder.progress, runControl.command, confirmStop, ::CopyProgressUiState)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CopyProgressUiState())

    fun onEvent(event: CopyProgressEvent) {
        when (event) {
            CopyProgressEvent.Pause -> runControl.pause()

            CopyProgressEvent.Resume -> runControl.resume()

            CopyProgressEvent.Stop -> confirmStop.value = true

            CopyProgressEvent.StopDismissed -> confirmStop.value = false

            CopyProgressEvent.StopConfirmed -> {
                confirmStop.value = false
                runControl.stop()
            }
        }
    }

    private val effectChannel = Channel<CopyProgressEffect>(Channel.BUFFERED)
    val effects: Flow<CopyProgressEffect> = effectChannel.receiveAsFlow()

    init {
        // Results of earlier runs are ignored: until CopyService starts, lastResult still holds the previous run.
        viewModelScope.launch {
            val finishedId = combine(
                copyStateHolder.requestedId,
                copyStateHolder.isRunning,
                copyStateHolder.lastResult,
            ) { requested, running, last ->
                last?.id?.takeIf { !running && it == requested }
            }.filterNotNull().first()
            effectChannel.send(CopyProgressEffect.ShowSummary(finishedId))
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
