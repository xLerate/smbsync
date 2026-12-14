package com.modernsmbsync.domain.copy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class RunCommand { RUN, PAUSE, STOP }

/** The user's pause/resume/stop wish for the running copy (US5, data-model.md › RunCommand). */
class RunControl {
    private val state = MutableStateFlow(RunCommand.RUN)
    val command: StateFlow<RunCommand> = state.asStateFlow()

    fun pause() {
        state.compareAndSet(RunCommand.RUN, RunCommand.PAUSE)
    }

    fun resume() {
        state.compareAndSet(RunCommand.PAUSE, RunCommand.RUN)
    }

    fun stop() {
        state.value = RunCommand.STOP
    }

    fun reset() {
        state.value = RunCommand.RUN
    }
}
