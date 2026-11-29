package com.modernsmbsync.fakes

import com.modernsmbsync.data.db.LogRepository
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.flow.Flow
import java.io.OutputStream

class FakeLogRepository : LogRepository {
    /** Sizes of every [append] call, to observe batching. */
    val appendBatches: List<Int> get() = TODO()

    /** Everything appended so far, in append order. */
    val all: List<OperationLogEntry> get() = TODO()

    fun deleteOperations(operationIds: Set<String>): Unit = TODO()

    override suspend fun append(entries: List<OperationLogEntry>): Unit = TODO()

    override fun entries(operationId: String, severities: Set<LogSeverity>): Flow<List<OperationLogEntry>> = TODO()

    override suspend fun export(operationId: String, output: OutputStream): Unit = TODO()
}
