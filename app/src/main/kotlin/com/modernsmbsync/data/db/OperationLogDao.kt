package com.modernsmbsync.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OperationLogDao {
    @Insert
    suspend fun insertAll(entries: List<OperationLogEntity>)

    @Query(
        "SELECT * FROM operation_logs WHERE operation_id = :opId AND severity IN (:severities) " +
            "ORDER BY timestamp DESC, id DESC",
    )
    fun entries(opId: String, severities: List<String>): Flow<List<OperationLogEntity>>

    @Query("SELECT * FROM operation_logs WHERE operation_id = :opId ORDER BY timestamp ASC, id ASC")
    suspend fun all(opId: String): List<OperationLogEntity>
}
