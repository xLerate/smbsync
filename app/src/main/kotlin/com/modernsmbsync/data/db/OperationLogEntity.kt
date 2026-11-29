package com.modernsmbsync.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "operation_logs",
    indices = [
        Index(value = ["operation_id"]),
        Index(value = ["operation_id", "severity"]),
        Index(value = ["timestamp"]),
    ],
)
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "operation_id") val operationId: String,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "severity") val severity: String,
    @ColumnInfo(name = "file_path") val filePath: String?,
    @ColumnInfo(name = "action") val action: String?,
    @ColumnInfo(name = "reason") val reason: String?,
)
