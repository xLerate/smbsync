package com.modernsmbsync.ui.progress

import com.modernsmbsync.domain.model.CopyProgress

/** [progress] is null until the service reports the requested run. */
data class CopyProgressUiState(val progress: CopyProgress? = null) {
    /** Byte-based like the notification; file-based while sizes are unknown. */
    val percent: Int
        get() = TODO("T096")
}

sealed interface CopyProgressEffect {
    data class ShowSummary(val operationId: String) : CopyProgressEffect
}
