package com.modernsmbsync.fakes

import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.domain.model.CopyOperation
import kotlinx.coroutines.flow.Flow

/** In-memory operations; pruning also removes the operations' entries from [logs]. */
class FakeOperationRepository(private val logs: FakeLogRepository? = null) : OperationRepository {
    override suspend fun start(operation: CopyOperation): Unit = TODO()

    override suspend fun updateCounters(operation: CopyOperation): Unit = TODO()

    override suspend fun finish(operation: CopyOperation): Unit = TODO()

    override suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperation> = TODO()

    override fun latest(): Flow<CopyOperation?> = TODO()

    override fun recent(limit: Int): Flow<List<CopyOperation>> = TODO()

    override suspend fun pruneKeepingLatest(count: Int): Unit = TODO()
}
