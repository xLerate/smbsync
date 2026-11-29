package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyProgress
import kotlinx.coroutines.flow.StateFlow

/** The only bridge between CopyService and the UI; there is no service binding. */
class CopyStateHolder {
    val progress: StateFlow<CopyProgress?> get() = TODO()
    val isRunning: StateFlow<Boolean> get() = TODO()
    val lastResult: StateFlow<CopyOperation?> get() = TODO()

    /** Returns false if a copy is already running. */
    fun tryStart(): Boolean = TODO()

    fun update(progress: CopyProgress): Unit = TODO()

    fun finish(result: CopyOperation?): Unit = TODO()
}
