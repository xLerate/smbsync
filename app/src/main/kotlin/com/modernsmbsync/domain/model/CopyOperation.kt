package com.modernsmbsync.domain.model

data class CopyOperation(
    val id: String,
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long?,
    val status: OperationStatus,
    val sourceDisplayPath: String,
    val targetDisplayPath: String,
    val totalFiles: Int,
    val totalBytes: Long,
    val copiedFiles: Int,
    val skippedFiles: Int,
    val failedFiles: Int,
    val bytesTransferred: Long,
    val filteredFiles: Int = 0,
)

enum class OperationStatus {
    RUNNING,
    COMPLETED,
    COMPLETED_WITH_ERRORS,
    STOPPED_DISK_FULL,
    INTERRUPTED,
    STOPPED_BY_USER,
}
