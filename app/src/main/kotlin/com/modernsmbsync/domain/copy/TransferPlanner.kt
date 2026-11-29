package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.model.TransferPlan

/** Maps source paths to sanitized, collision-free remote paths per directory level (FR-036, FR-025). */
class TransferPlanner(private val logger: OperationLogger) {
    fun plan(operationId: String, files: List<SourceFile>, index: RemoteIndex): TransferPlan = TODO()
}
