package com.modernsmbsync.data.local.database.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import com.modernsmbsync.data.model.LogSeverity;
import com.modernsmbsync.data.model.OperationLog;
import java.time.Instant;

@Entity(
    tableName = "operation_logs",
    indices = {
        @Index(value = "operation_id"),
        @Index(value = {"operation_id", "severity"}),
        @Index(value = "timestamp")
    }
)
public class OperationLogEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;
    
    @ColumnInfo(name = "operation_id")
    public String operationId;
    
    @ColumnInfo(name = "timestamp")
    public long timestamp;
    
    @ColumnInfo(name = "severity")
    public String severity;
    
    @ColumnInfo(name = "file_path")
    public String filePath;
    
    @ColumnInfo(name = "action")
    public String action;
    
    @ColumnInfo(name = "reason")
    public String reason;
    
    public OperationLogEntity() {}
    
    public OperationLogEntity(String operationId, LogSeverity severity, 
                              String filePath, String action, String reason) {
        this.operationId = operationId;
        this.timestamp = System.currentTimeMillis();
        this.severity = severity.name();
        this.filePath = filePath;
        this.action = action;
        this.reason = reason;
    }
    
    public OperationLog toDomainModel() {
        return new OperationLog(
            operationId,
            Instant.ofEpochMilli(timestamp),
            LogSeverity.valueOf(severity),
            filePath,
            action,
            reason
        );
    }
}
