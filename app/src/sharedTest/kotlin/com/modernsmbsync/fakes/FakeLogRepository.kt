package com.modernsmbsync.fakes

import com.modernsmbsync.data.db.LogRepository
import com.modernsmbsync.data.db.toExportLine
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.io.OutputStream

class FakeLogRepository : LogRepository {
    private val rows = MutableStateFlow<List<OperationLogEntry>>(emptyList())
    private val batches = mutableListOf<Int>()
    private var nextId = 1L

    /** When true, [export] fails like a full or vanished destination. */
    var failExport = false

    /** Sizes of every [append] call, to observe batching. */
    val appendBatches: List<Int> get() = synchronized(batches) { batches.toList() }

    /** Everything appended so far, in append order. */
    val all: List<OperationLogEntry> get() = rows.value

    fun deleteOperations(operationIds: Set<String>) = rows.update { list ->
        list.filterNot {
            it.operationId in
                operationIds
        }
    }

    override suspend fun append(entries: List<OperationLogEntry>) {
        synchronized(batches) {
            batches += entries.size
            val withIds = entries.map { it.copy(id = nextId++) }
            rows.update { it + withIds }
        }
    }

    override fun entries(operationId: String, severities: Set<LogSeverity>): Flow<List<OperationLogEntry>> =
        rows.map { list ->
            list.filter { it.operationId == operationId && it.severity in severities }
                .sortedWith(compareByDescending<OperationLogEntry> { it.timestampEpochMs }.thenByDescending { it.id })
        }

    override suspend fun export(operationId: String, output: OutputStream) {
        if (failExport) throw IOException("fake export failure")
        val writer = output.bufferedWriter()
        rows.value.filter { it.operationId == operationId }.sortedBy { it.timestampEpochMs }
            .forEach { writer.append(it.toExportLine()).append('\n') }
        writer.flush()
    }
}
