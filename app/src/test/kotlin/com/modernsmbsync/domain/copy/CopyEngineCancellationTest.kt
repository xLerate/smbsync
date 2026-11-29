package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.OP
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.files
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.part
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyEngineCancellationTest {
    private suspend fun TestScope.cancelMidUpload(cause: CancellationException?): CopyEngineHarness {
        val h = CopyEngineHarness(this, files(2, size = 4 * 64 * 1024))
        h.gateway.chunkDelayMs = 100
        var partSeen = false
        h.gateway.beforeUpload = { partSeen = true }
        val job = launch { h.run() }
        advanceTimeBy(250)
        assertTrue(partSeen && h.gateway.exists(part("f1.jpg")))
        job.cancel(cause)
        job.join()
        return h
    }

    @Test
    fun cancellationDeletesThePartFileAndInterrupts() = runTest {
        val h = cancelMidUpload(null)

        assertEquals(OperationStatus.INTERRUPTED, h.operations.get(OP)?.status)
        assertNotNull(h.operations.get(OP)?.finishedAtEpochMs)
        h.assertNoPartialFiles()
        val interrupted = h.entries(LogAction.OPERATION_INTERRUPTED).single()
        assertEquals(LogSeverity.WARNING, interrupted.severity)
        assertTrue(h.credential.password.all { it == '\u0000' })
    }

    @Test
    fun timeLimitIsLoggedAsCritical() = runTest {
        val h = cancelMidUpload(CopyTimeLimitException())

        assertEquals(OperationStatus.INTERRUPTED, h.operations.get(OP)?.status)
        val critical = h.logs.all.single { it.severity == LogSeverity.CRITICAL }
        assertTrue(critical.message, critical.message.contains("Android time limit reached"))
        h.assertNoPartialFiles()
    }
}
