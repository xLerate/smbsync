package com.modernsmbsync.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry

@Entity(
    tableName = "operation_logs",
    foreignKeys = [
        ForeignKey(
            entity = CopyOperationEntity::class,
            parentColumns = ["id"],
            childColumns = ["operation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["operation_id", "severity"]),
        Index(value = ["timestamp"]),
    ],
)
data class OperationLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "operation_id") val operationId: String,
    @ColumnInfo(name = "timestamp") val timestamp: Long,
    @ColumnInfo(name = "severity") val severity: String,
    @ColumnInfo(name = "action") val action: String,
    @ColumnInfo(name = "file_path") val filePath: String?,
    @ColumnInfo(name = "message") val message: String,
) {
    fun toDomain() = OperationLogEntry(
        id = id,
        operationId = operationId,
        timestampEpochMs = timestamp,
        severity = LogSeverity.valueOf(severity),
        action = LogAction.valueOf(action),
        filePath = filePath,
        message = message,
    )

    companion object {
        fun of(entry: OperationLogEntry) = OperationLogEntity(
            operationId = entry.operationId,
            timestamp = entry.timestampEpochMs,
            severity = entry.severity.name,
            action = entry.action.name,
            filePath = entry.filePath,
            message = entry.message,
        )
    }
}
