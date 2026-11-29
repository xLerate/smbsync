package com.modernsmbsync.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface OperationLogDao {
    @Insert
    suspend fun insert(entry: OperationLogEntity): Long

    @Query("SELECT * FROM operation_logs WHERE operation_id = :opId ORDER BY timestamp ASC")
    suspend fun getLogsForOperation(opId: String): List<OperationLogEntity>

    @Query("SELECT * FROM operation_logs WHERE severity = :severity AND operation_id = :opId ORDER BY timestamp ASC")
    suspend fun getLogsBySeverity(severity: String, opId: String): List<OperationLogEntity>

    @Query("SELECT COUNT(*) FROM operation_logs WHERE operation_id = :opId AND severity = :severity")
    suspend fun getLogCount(opId: String, severity: String): Int

    @Query("DELETE FROM operation_logs WHERE timestamp < :cutoff")
    suspend fun deleteOldLogs(cutoff: Long): Int

    @Query("DELETE FROM operation_logs WHERE operation_id = :opId")
    suspend fun deleteLogsForOperation(opId: String): Int
}
