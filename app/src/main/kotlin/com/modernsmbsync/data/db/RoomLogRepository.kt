package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.OutputStream

class RoomLogRepository(database: AppDatabase, private val io: CoroutineDispatcher) : LogRepository {
    private val dao = database.operationLogDao()

    override suspend fun append(entries: List<OperationLogEntry>) = dao.insertAll(entries.map(OperationLogEntity::of))

    override fun entries(operationId: String, severities: Set<LogSeverity>): Flow<List<OperationLogEntry>> =
        dao.entries(operationId, severities.map { it.name }).map { rows -> rows.map { it.toDomain() } }

    override suspend fun export(operationId: String, output: OutputStream) {
        val rows = dao.all(operationId)
        withContext(io) {
            val writer = output.bufferedWriter()
            rows.forEach { writer.append(it.toDomain().toExportLine()).append('\n') }
            writer.flush()
        }
    }
}
