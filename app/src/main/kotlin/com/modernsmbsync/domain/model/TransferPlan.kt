package com.modernsmbsync.domain.model

/** [lastModifiedMs] is the source's last-modified time; 0 when unknown. [mimeType] is null when unknown. */
data class SourceFile(
    val documentUri: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long = 0,
    val mimeType: String? = null,
)

data class PlannedFile(
    val source: SourceFile,
    val remoteRelativePath: String,
    val renamed: Boolean,
    val alreadyExists: Boolean,
    /** Pattern folder (relative to the target) that must exist before the upload; null without a pattern. */
    val createsFolder: String? = null,
)

data class TransferPlan(val files: List<PlannedFile>, val partFilesRemoved: Int)
