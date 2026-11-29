package com.modernsmbsync.domain.model

data class OperationLogEntry(
    val id: Long,
    val operationId: String,
    val timestampEpochMs: Long,
    val severity: LogSeverity,
    val action: LogAction,
    val filePath: String?,
    val message: String,
)
