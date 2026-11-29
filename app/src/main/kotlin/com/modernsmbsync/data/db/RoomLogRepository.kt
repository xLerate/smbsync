package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import java.io.OutputStream

class RoomLogRepository(private val database: AppDatabase, private val io: CoroutineDispatcher) : LogRepository {
    override suspend fun append(entries: List<OperationLogEntry>): Unit = TODO()

    override fun entries(operationId: String, severities: Set<LogSeverity>): Flow<List<OperationLogEntry>> = TODO()

    override suspend fun export(operationId: String, output: OutputStream): Unit = TODO()
}
