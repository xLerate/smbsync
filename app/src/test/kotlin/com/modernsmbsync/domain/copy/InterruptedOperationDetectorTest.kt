package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.fakes.FakeClock
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeOperationRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class InterruptedOperationDetectorTest {
    private val logs = FakeLogRepository()
    private val operations = FakeOperationRepository(logs)
    private val clock = FakeClock(nowEpochMs = 5_000)

    private fun operation(id: String, status: OperationStatus, startedAt: Long) =
        CopyOperation(id, startedAt, null, status, "src", "dst", 10, 100, 3, 0, 0, 30)

    @Test
    fun marksRunningOperationsInterrupted() = runTest {
        operations.start(operation("a", OperationStatus.RUNNING, 1))
        operations.start(operation("b", OperationStatus.RUNNING, 2))
        operations.start(operation("c", OperationStatus.COMPLETED, 3))
        val detector = InterruptedOperationDetector(operations, OperationLogger(logs, clock, backgroundScope), clock)

        val interrupted = detector.run()

        assertEquals(setOf("a", "b"), interrupted.map { it.id }.toSet())
        assertEquals(OperationStatus.INTERRUPTED, operations.get("a")?.status)
        assertEquals(5_000L, operations.get("b")?.finishedAtEpochMs)
        assertEquals(OperationStatus.COMPLETED, operations.get("c")?.status)
        assertEquals(setOf("a", "b"), logs.all.map { it.operationId }.toSet())
        assertEquals(
            listOf(
                LogSeverity.WARNING to LogAction.OPERATION_INTERRUPTED,
                LogSeverity.WARNING to LogAction.OPERATION_INTERRUPTED,
            ),
            logs.all.map { it.severity to it.action },
        )
    }
}
