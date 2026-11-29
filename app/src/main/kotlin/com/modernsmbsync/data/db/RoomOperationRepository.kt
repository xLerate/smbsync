package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.CopyOperation
import kotlinx.coroutines.flow.Flow

class RoomOperationRepository(private val database: AppDatabase) : OperationRepository {
    override suspend fun start(operation: CopyOperation): Unit = TODO()

    override suspend fun updateCounters(operation: CopyOperation): Unit = TODO()

    override suspend fun finish(operation: CopyOperation): Unit = TODO()

    override suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperation> = TODO()

    override fun latest(): Flow<CopyOperation?> = TODO()

    override fun recent(limit: Int): Flow<List<CopyOperation>> = TODO()

    override suspend fun pruneKeepingLatest(count: Int): Unit = TODO()
}
