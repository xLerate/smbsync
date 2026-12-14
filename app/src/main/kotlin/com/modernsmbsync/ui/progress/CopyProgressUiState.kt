package com.modernsmbsync.ui.progress

import com.modernsmbsync.domain.copy.RunCommand
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress

/** [progress] is null until the service reports the requested run. */
data class CopyProgressUiState(
    val progress: CopyProgress? = null,
    /** The user's latest pause/stop wish; drives the buttons before the engine reaches the next checkpoint. */
    val command: RunCommand = RunCommand.RUN,
    val confirmStop: Boolean = false,
) {
    /** Byte-based like the notification; file-based while sizes are unknown. */
    val percent: Int
        get() = progress?.let {
            if (it.totalBytes > 0) {
                (it.bytesTransferred * PERCENT / it.totalBytes).toInt().coerceIn(0, PERCENT)
            } else {
                it.percent
            }
        } ?: 0

    val paused: Boolean get() = command == RunCommand.PAUSE

    /** FR-037: Pause/Resume and Stop while the run can still be controlled. */
    val showControls: Boolean
        get() = progress != null && command != RunCommand.STOP &&
            progress.phase != CopyPhase.FINISHING && progress.phase != CopyPhase.DONE

    private companion object {
        const val PERCENT = 100
    }
}

sealed interface CopyProgressEvent {
    data object Pause : CopyProgressEvent

    data object Resume : CopyProgressEvent

    data object Stop : CopyProgressEvent

    data object StopConfirmed : CopyProgressEvent

    data object StopDismissed : CopyProgressEvent
}

sealed interface CopyProgressEffect {
    data class ShowSummary(val operationId: String) : CopyProgressEffect
}
