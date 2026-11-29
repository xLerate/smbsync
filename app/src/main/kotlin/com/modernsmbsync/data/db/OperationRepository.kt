package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.CopyOperation
import kotlinx.coroutines.flow.Flow

interface OperationRepository {
    suspend fun start(operation: CopyOperation)

    suspend fun updateCounters(operation: CopyOperation)

    suspend fun finish(operation: CopyOperation)

    /** Turns every RUNNING row into INTERRUPTED and returns the updated rows (FR-037). */
    suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperation>

    fun observe(id: String): Flow<CopyOperation?>

    fun latest(): Flow<CopyOperation?>

    /** Newest first. */
    fun recent(limit: Int): Flow<List<CopyOperation>>

    /** Deletes all but the [count] newest operations; their log entries cascade. */
    suspend fun pruneKeepingLatest(count: Int)
}
