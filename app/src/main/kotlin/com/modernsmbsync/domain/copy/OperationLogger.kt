package com.modernsmbsync.domain.copy

import com.modernsmbsync.core.Clock
import com.modernsmbsync.data.db.LogRepository
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Buffers log entries and writes them in batches of [BATCH_SIZE] or after [FLUSH_DELAY_MS]. */
class OperationLogger(private val logs: LogRepository, private val clock: Clock, private val scope: CoroutineScope) {
    private val lock = Any()
    private val writeMutex = Mutex()
    private var buffer = ArrayList<OperationLogEntry>()
    private var timer: Job? = null

    /** Not suspending, so it also works in cancelled coroutines; [flush] persists the rest. */
    fun log(operationId: String, severity: LogSeverity, action: LogAction, filePath: String?, message: String) {
        val entry = OperationLogEntry(0, operationId, clock.nowEpochMs(), severity, action, filePath, message)
        val full = synchronized(lock) {
            buffer += entry
            val full = buffer.size >= BATCH_SIZE
            if (!full && timer == null) {
                timer = scope.launch {
                    delay(FLUSH_DELAY_MS)
                    flush()
                }
            }
            full
        }
        if (full) scope.launch { flush() }
    }

    suspend fun flush() = withContext(NonCancellable) {
        writeMutex.withLock {
            val batch = synchronized(lock) {
                timer?.cancel()
                timer = null
                buffer.also { buffer = ArrayList() }
            }
            if (batch.isNotEmpty()) logs.append(batch)
        }
    }

    companion object {
        const val BATCH_SIZE = 100
        const val FLUSH_DELAY_MS = 1_000L
    }
}
