package com.modernsmbsync.domain.copy

import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.LogRepository
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import kotlinx.coroutines.CoroutineScope

/** Buffers log entries and writes them in batches of [BATCH_SIZE] or after [FLUSH_DELAY_MS]. */
class OperationLogger(private val logs: LogRepository, private val clock: Clock, private val scope: CoroutineScope) {
    /** Not suspending, so it also works in cancelled coroutines; [flush] persists the rest. */
    fun log(operationId: String, severity: LogSeverity, action: LogAction, filePath: String?, message: String): Unit =
        TODO()

    suspend fun flush(): Unit = TODO()

    companion object {
        const val BATCH_SIZE = 100
        const val FLUSH_DELAY_MS = 1_000L
    }
}
