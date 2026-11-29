package com.modernsmbsync.data.local.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import com.modernsmbsync.data.local.database.entity.OperationLogEntity;
import java.util.List;

@Dao
public interface OperationLogDao {
    
    @Insert
    void insert(OperationLogEntity log);
    
    @Query("SELECT * FROM operation_logs WHERE operation_id = :opId ORDER BY timestamp ASC")
    List<OperationLogEntity> getLogsForOperation(String opId);
    
    @Query("SELECT * FROM operation_logs WHERE severity = :severity AND operation_id = :opId ORDER BY timestamp ASC")
    List<OperationLogEntity> getLogsBySeverity(String severity, String opId);
    
    @Query("SELECT * FROM operation_logs ORDER BY timestamp DESC LIMIT :limit")
    List<OperationLogEntity> getRecentLogs(int limit);
    
    @Query("SELECT * FROM operation_logs WHERE severity = :severity ORDER BY timestamp DESC LIMIT :limit")
    List<OperationLogEntity> getRecentLogsBySeverity(String severity, int limit);
    
    @Query("SELECT COUNT(*) FROM operation_logs WHERE operation_id = :opId AND severity = :severity")
    int getLogCount(String opId, String severity);
    
    @Query("DELETE FROM operation_logs WHERE timestamp < :cutoff")
    int deleteOldLogs(long cutoff);
    
    @Query("DELETE FROM operation_logs WHERE operation_id = :opId")
    int deleteLogsForOperation(String opId);
    
    @Query("DELETE FROM operation_logs")
    int deleteAllLogs();
}
