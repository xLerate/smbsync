package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.CopyOperation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomOperationRepository(database: AppDatabase) : OperationRepository {
    private val dao = database.copyOperationDao()

    override suspend fun start(operation: CopyOperation) = dao.insert(CopyOperationEntity.of(operation))

    override suspend fun updateCounters(operation: CopyOperation) = dao.update(CopyOperationEntity.of(operation))

    override suspend fun finish(operation: CopyOperation) = dao.update(CopyOperationEntity.of(operation))

    override suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperation> =
        dao.markRunningAsInterrupted(nowEpochMs).map { it.toDomain() }

    override fun observe(id: String): Flow<CopyOperation?> = dao.observe(id).map { it?.toDomain() }

    override fun latest(): Flow<CopyOperation?> = dao.recent(1).map { it.firstOrNull()?.toDomain() }

    override fun recent(limit: Int): Flow<List<CopyOperation>> = dao.recent(limit).map { rows ->
        rows.map { it.toDomain() }
    }

    override suspend fun pruneKeepingLatest(count: Int) = dao.pruneKeepingLatest(count)
}
