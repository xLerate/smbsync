package com.modernsmbsync.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.OperationStatus

@Entity(tableName = "copy_operations")
data class CopyOperationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "started_at") val startedAtEpochMs: Long,
    @ColumnInfo(name = "finished_at") val finishedAtEpochMs: Long?,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "source_display_path") val sourceDisplayPath: String,
    @ColumnInfo(name = "target_display_path") val targetDisplayPath: String,
    @ColumnInfo(name = "total_files") val totalFiles: Int,
    @ColumnInfo(name = "total_bytes") val totalBytes: Long,
    @ColumnInfo(name = "copied_files") val copiedFiles: Int,
    @ColumnInfo(name = "skipped_files") val skippedFiles: Int,
    @ColumnInfo(name = "failed_files") val failedFiles: Int,
    @ColumnInfo(name = "bytes_transferred") val bytesTransferred: Long,
    @ColumnInfo(name = "filtered_files", defaultValue = "0") val filteredFiles: Int = 0,
) {
    fun toDomain() = CopyOperation(
        id = id,
        startedAtEpochMs = startedAtEpochMs,
        finishedAtEpochMs = finishedAtEpochMs,
        status = OperationStatus.valueOf(status),
        sourceDisplayPath = sourceDisplayPath,
        targetDisplayPath = targetDisplayPath,
        totalFiles = totalFiles,
        totalBytes = totalBytes,
        copiedFiles = copiedFiles,
        skippedFiles = skippedFiles,
        failedFiles = failedFiles,
        bytesTransferred = bytesTransferred,
        filteredFiles = filteredFiles,
    )

    companion object {
        fun of(operation: CopyOperation) = with(operation) {
            CopyOperationEntity(
                id, startedAtEpochMs, finishedAtEpochMs, status.name, sourceDisplayPath, targetDisplayPath,
                totalFiles, totalBytes, copiedFiles, skippedFiles, failedFiles, bytesTransferred,
                filteredFiles,
            )
        }
    }
}
