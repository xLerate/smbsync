package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** contracts/repository-interfaces.md › OperationRepository; run against Room and the fake. */
abstract class OperationRepositoryContract {
    abstract val operations: OperationRepository

    /** Shares storage with [operations], to observe the log cascade. */
    abstract val logs: LogRepository

    @Test
    fun startedOperationIsTheLatestAndRunning() = runTest {
        assertNull(operations.latest().first())
        operations.start(operation("a", startedAt = 10))
        assertEquals(operation("a", startedAt = 10), operations.latest().first())
        assertEquals(OperationStatus.RUNNING, operations.latest().first()?.status)
    }

    @Test
    fun countersAndFinishArePersisted() = runTest {
        val running = operation("a", startedAt = 10)
        operations.start(running)
        val progressed = running.copy(copiedFiles = 3, skippedFiles = 1, bytesTransferred = 3_000)
        operations.updateCounters(progressed)
        assertEquals(progressed, operations.latest().first())
        val finished = progressed.copy(
            status = OperationStatus.COMPLETED_WITH_ERRORS,
            finishedAtEpochMs = 99,
            copiedFiles = 7,
            failedFiles = 2,
            filteredFiles = 4,
        )
        operations.finish(finished)
        assertEquals(finished, operations.latest().first())
    }

    @Test
    fun markRunningAsInterruptedUpdatesOnlyRunningRows() = runTest {
        operations.start(operation("a", startedAt = 10))
        operations.start(operation("b", startedAt = 20))
        val done = operation("c", startedAt = 30).copy(status = OperationStatus.COMPLETED, finishedAtEpochMs = 40)
        operations.start(done)
        operations.finish(done)

        val interrupted = operations.markRunningAsInterrupted(nowEpochMs = 1_000)

        assertEquals(setOf("a", "b"), interrupted.map { it.id }.toSet())
        assertTrue(interrupted.all { it.status == OperationStatus.INTERRUPTED && it.finishedAtEpochMs == 1_000L })
        assertEquals(
            listOf(OperationStatus.COMPLETED, OperationStatus.INTERRUPTED, OperationStatus.INTERRUPTED),
            operations.recent(10).first().map { it.status },
        )
        assertEquals(emptyList<CopyOperation>(), operations.markRunningAsInterrupted(nowEpochMs = 2_000))
    }

    @Test
    fun recentIsNewestFirstAndLimited() = runTest {
        listOf(20L, 10L, 40L, 30L).forEach { operations.start(operation("op$it", startedAt = it)) }
        assertEquals(listOf("op40", "op30", "op20"), operations.recent(3).first().map { it.id })
    }

    @Test
    fun pruneKeepsTheNewestAndCascadesTheirLogs() = runTest {
        (1..25).forEach { i ->
            operations.start(operation("op$i", startedAt = i.toLong()))
            logs.append(listOf(entry("op$i")))
        }

        operations.pruneKeepingLatest(20)

        assertEquals((25 downTo 6).map { "op$it" }, operations.recent(100).first().map { it.id })
        (1..5).forEach { assertEquals(emptyList<OperationLogEntry>(), logs.entries("op$it", ALL).first()) }
        assertEquals(1, logs.entries("op6", ALL).first().size)
    }

    private fun entry(opId: String) =
        OperationLogEntry(0, opId, 1, LogSeverity.INFO, LogAction.OPERATION_STARTED, null, "Started")

    companion object {
        val ALL = LogSeverity.entries.toSet()

        fun operation(id: String, startedAt: Long) = CopyOperation(
            id = id,
            startedAtEpochMs = startedAt,
            finishedAtEpochMs = null,
            status = OperationStatus.RUNNING,
            sourceDisplayPath = "Internal storage/DCIM",
            targetDisplayPath = "\\\\nas\\data\\photos",
            totalFiles = 10,
            totalBytes = 10_000,
            copiedFiles = 0,
            skippedFiles = 0,
            failedFiles = 0,
            bytesTransferred = 0,
        )
    }
}
