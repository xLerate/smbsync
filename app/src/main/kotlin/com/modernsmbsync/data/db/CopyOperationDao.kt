package com.modernsmbsync.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CopyOperationDao {
    @Insert
    suspend fun insert(operation: CopyOperationEntity)

    @Update
    suspend fun update(operation: CopyOperationEntity)

    @Query("SELECT * FROM copy_operations WHERE status = :status")
    suspend fun withStatus(status: String): List<CopyOperationEntity>

    @Query("UPDATE copy_operations SET status = :to, finished_at = :finishedAt WHERE status = :from")
    suspend fun updateStatus(from: String, to: String, finishedAt: Long)

    @Transaction
    suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperationEntity> {
        val running = withStatus(RUNNING)
        updateStatus(RUNNING, INTERRUPTED, nowEpochMs)
        return running.map { it.copy(status = INTERRUPTED, finishedAtEpochMs = nowEpochMs) }
    }

    @Query("SELECT * FROM copy_operations WHERE id = :id")
    fun observe(id: String): Flow<CopyOperationEntity?>

    @Query("SELECT * FROM copy_operations ORDER BY started_at DESC LIMIT :limit")
    fun recent(limit: Int): Flow<List<CopyOperationEntity>>

    @Query(
        "DELETE FROM copy_operations WHERE id NOT IN " +
            "(SELECT id FROM copy_operations ORDER BY started_at DESC LIMIT :count)",
    )
    suspend fun pruneKeepingLatest(count: Int)

    private companion object {
        const val RUNNING = "RUNNING"
        const val INTERRUPTED = "INTERRUPTED"
    }
}
