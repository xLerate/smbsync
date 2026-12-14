package com.modernsmbsync.domain.model

data class CopyProgress(
    val operationId: String,
    val phase: CopyPhase,
    val currentFile: String?,
    val processedFiles: Int,
    val totalFiles: Int,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,
    val etaSeconds: Long?,
    val retryAttempt: Int,
    /** READING_DATES only for the time filter (no date variables in the pattern): "Checking file dates…". */
    val datesForFilterOnly: Boolean = false,
) {
    val percent: Int get() = if (totalFiles == 0) 100 else processedFiles * 100 / totalFiles
}

enum class CopyPhase {
    PREPARING,
    READING_DATES,
    SCANNING_REMOTE,
    COPYING,
    WAITING_FOR_NETWORK,
    PAUSED,
    FINISHING,
    DONE,
}
