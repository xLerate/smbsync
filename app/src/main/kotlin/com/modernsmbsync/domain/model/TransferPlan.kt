package com.modernsmbsync.domain.model

data class SourceFile(val documentUri: String, val relativePath: String, val sizeBytes: Long)

data class PlannedFile(
    val source: SourceFile,
    val remoteRelativePath: String,
    val renamed: Boolean,
    val alreadyExists: Boolean,
)

data class TransferPlan(val files: List<PlannedFile>, val partFilesRemoved: Int)
