package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The only bridge between CopyService and the UI; there is no service binding. */
class CopyStateHolder {
    private val _progress = MutableStateFlow<CopyProgress?>(null)
    private val _isRunning = MutableStateFlow(false)
    private val _lastResult = MutableStateFlow<CopyOperation?>(null)
    private val _requestedId = MutableStateFlow<String?>(null)

    val progress: StateFlow<CopyProgress?> = _progress.asStateFlow()
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    val lastResult: StateFlow<CopyOperation?> = _lastResult.asStateFlow()

    /** The run the UI asked for last; the progress screen ignores results of other runs. */
    val requestedId: StateFlow<String?> = _requestedId.asStateFlow()

    /** Called by the UI right before it starts CopyService with [operationId]. */
    fun request(operationId: String) {
        _progress.value = null
        _requestedId.value = operationId
    }

    /** Returns false if a copy is already running. */
    fun tryStart(): Boolean {
        if (!_isRunning.compareAndSet(expect = false, update = true)) return false
        _progress.value = null
        return true
    }

    fun update(progress: CopyProgress) {
        _progress.value = progress
    }

    fun finish(result: CopyOperation?) {
        _lastResult.value = result
        _isRunning.value = false
    }
}
