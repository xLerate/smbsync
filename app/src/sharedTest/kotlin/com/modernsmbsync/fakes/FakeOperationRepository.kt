package com.modernsmbsync.fakes

import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory operations; pruning also removes the operations' entries from [logs]. */
class FakeOperationRepository(private val logs: FakeLogRepository? = null) : OperationRepository {
    private val rows = MutableStateFlow<Map<String, CopyOperation>>(emptyMap())

    /** Every [updateCounters] call, to observe how often counters are written. */
    val counterUpdates = mutableListOf<CopyOperation>()

    fun get(id: String): CopyOperation? = rows.value[id]

    override suspend fun start(operation: CopyOperation) {
        rows.update {
            check(operation.id !in it) { "duplicate ${operation.id}" }
            it + (operation.id to operation)
        }
    }

    override suspend fun updateCounters(operation: CopyOperation) {
        synchronized(counterUpdates) { counterUpdates += operation }
        replace(operation)
    }

    override suspend fun finish(operation: CopyOperation) = replace(operation)

    private fun replace(operation: CopyOperation) = rows.update {
        check(operation.id in it) { "unknown ${operation.id}" }
        it + (operation.id to operation)
    }

    override suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperation> {
        val interrupted = rows.value.values.filter { it.status == OperationStatus.RUNNING }
            .map { it.copy(status = OperationStatus.INTERRUPTED, finishedAtEpochMs = nowEpochMs) }
        rows.update { current -> current + interrupted.associateBy { it.id } }
        return interrupted
    }

    override fun observe(id: String): Flow<CopyOperation?> = rows.map { it[id] }.distinctUntilChanged()

    override fun latest(): Flow<CopyOperation?> = recent(1).map { it.firstOrNull() }

    override fun recent(limit: Int): Flow<List<CopyOperation>> =
        rows.map { all -> all.values.sortedByDescending { it.startedAtEpochMs }.take(limit) }

    override suspend fun pruneKeepingLatest(count: Int) {
        val removed = rows.value.values.sortedByDescending { it.startedAtEpochMs }.drop(count).map { it.id }.toSet()
        rows.update { it - removed }
        logs?.deleteOperations(removed)
    }
}
