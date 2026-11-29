package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.flow.Flow
import java.io.OutputStream

interface LogRepository {
    suspend fun append(entries: List<OperationLogEntry>)

    /** Only the requested [severities], ascending by timestamp (FR-029). */
    fun entries(operationId: String, severities: Set<LogSeverity>): Flow<List<OperationLogEntry>>

    /** One line per entry, e.g. `2026-11-29T10:15:02Z INFO COPIED Photos/a.jpg - Copied (2.1 MB)` (R14). */
    suspend fun export(operationId: String, output: OutputStream)
}
