package com.modernsmbsync.domain.copy

import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.OperationRepository
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity

/** Marks operations left RUNNING by a dead process as INTERRUPTED; never starts a copy (FR-037). */
class InterruptedOperationDetector(
    private val operations: OperationRepository,
    private val logger: OperationLogger,
    private val clock: Clock,
) {
    suspend fun run(): List<CopyOperation> {
        val interrupted = operations.markRunningAsInterrupted(clock.nowEpochMs())
        interrupted.forEach {
            logger.log(
                it.id,
                LogSeverity.WARNING,
                LogAction.OPERATION_INTERRUPTED,
                null,
                "Copy was interrupted because the app was stopped",
            )
        }
        logger.flush()
        return interrupted
    }
}
