package com.modernsmbsync.ui.logs

import androidx.annotation.StringRes
import com.modernsmbsync.domain.model.LogSeverity

data class LogViewerUiState(
    val selected: Set<LogSeverity> = DEFAULT_SEVERITIES,
    val entries: List<LogRow> = emptyList(),
    /** Snackbar text for the last export; cleared by [LogViewerEvent.MessageShown]. */
    @param:StringRes val exportMessage: Int? = null,
)

/** FR-042: Info is hidden when the log opens; the choice is not persisted. */
val DEFAULT_SEVERITIES: Set<LogSeverity> = setOf(LogSeverity.WARNING, LogSeverity.ERROR, LogSeverity.CRITICAL)

/** One entry with its time already formatted, so composition does no formatting (SC-011). */
data class LogRow(val id: Long, val severity: LogSeverity, val time: String, val path: String?, val message: String)

sealed interface LogViewerEvent {
    data class ToggleSeverity(val severity: LogSeverity) : LogViewerEvent

    data object Export : LogViewerEvent

    /** The SAF destination, or null when the picker was cancelled. */
    data class ExportTo(val uri: String?) : LogViewerEvent

    data object MessageShown : LogViewerEvent
}

sealed interface LogViewerEffect {
    data class ChooseExportFile(val defaultName: String) : LogViewerEffect
}
