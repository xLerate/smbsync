package com.modernsmbsync.ui.progress

import com.modernsmbsync.domain.model.CopyProgress

/** [progress] is null until the service reports the requested run. */
data class CopyProgressUiState(val progress: CopyProgress? = null) {
    /** Byte-based like the notification; file-based while sizes are unknown. */
    val percent: Int
        get() = progress?.let {
            if (it.totalBytes > 0) {
                (it.bytesTransferred * PERCENT / it.totalBytes).toInt().coerceIn(0, PERCENT)
            } else {
                it.percent
            }
        } ?: 0

    private companion object {
        const val PERCENT = 100
    }
}

sealed interface CopyProgressEffect {
    data class ShowSummary(val operationId: String) : CopyProgressEffect
}
