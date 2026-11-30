package com.modernsmbsync.domain.model

/** [lastModifiedMs] is the source's last-modified time; 0 when unknown. */
data class SourceFile(
    val documentUri: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long = 0,
)

data class PlannedFile(
    val source: SourceFile,
    val remoteRelativePath: String,
    val renamed: Boolean,
    val alreadyExists: Boolean,
)

data class TransferPlan(val files: List<PlannedFile>, val partFilesRemoved: Int)
