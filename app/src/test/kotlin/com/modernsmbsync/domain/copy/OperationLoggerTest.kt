package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import com.modernsmbsync.fakes.FakeClock
import com.modernsmbsync.fakes.FakeLogRepository
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OperationLoggerTest {
    private val logs = FakeLogRepository()
    private val clock = FakeClock(1_000)

    private fun TestScope.logger() = OperationLogger(logs, clock, backgroundScope)

    private fun OperationLogger.info(path: String) = log("op", LogSeverity.INFO, LogAction.COPIED, path, "Copied")

    @Test
    fun writesABatchOf100Entries() = runTest {
        val logger = logger()
        repeat(99) { logger.info("f$it") }
        runCurrent()
        assertEquals(emptyList<Int>(), logs.appendBatches)

        logger.info("f99")
        runCurrent()

        assertEquals(listOf(100), logs.appendBatches)
        assertEquals((0..99).map { "f$it" }, logs.all.map { it.filePath })
    }

    @Test
    fun writesPendingEntriesAfterOneSecond() = runTest {
        val logger = logger()
        logger.info("a")
        advanceTimeBy(999)
        runCurrent()
        assertEquals(emptyList<Int>(), logs.appendBatches)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf(1), logs.appendBatches)

        logger.info("b")
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(listOf(1, 1), logs.appendBatches)
    }

    @Test
    fun flushWritesTheRemainder() = runTest {
        val logger = logger()
        repeat(3) { logger.info("f$it") }
        logger.flush()
        assertEquals(listOf(3), logs.appendBatches)
        logger.flush()
        assertEquals(listOf(3), logs.appendBatches)
    }

    @Test
    fun entriesCarryTheClockTimeAndFields() = runTest {
        val logger = logger()
        clock.nowEpochMs = 42
        logger.log("op7", LogSeverity.WARNING, LogAction.RENAMED, "a_b", "a:b → a_b")
        logger.flush()
        assertEquals(
            listOf(OperationLogEntry(1, "op7", 42, LogSeverity.WARNING, LogAction.RENAMED, "a_b", "a:b → a_b")),
            logs.all,
        )
    }

    @Test
    fun entriesLoggedDuringCancellationAreWritten() = runTest {
        val logger = logger()
        val job = launch {
            try {
                logger.info("before")
                awaitCancellation()
            } finally {
                logger.log("op", LogSeverity.WARNING, LogAction.OPERATION_INTERRUPTED, null, "Interrupted")
                logger.flush()
            }
        }
        runCurrent()

        job.cancelAndJoin()

        assertEquals(listOf("before", null), logs.all.map { it.filePath })
    }
}
