package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.part
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.remote
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbErrorType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyEngineRetryTest {
    @Test
    fun transientFailureSucceedsOnTheThirdAttempt() = runTest {
        val h = CopyEngineHarness(this, mapOf("a.jpg" to "aaaa"))
        h.gateway.failNext(part("a.jpg"), SmbErrorType.TIMEOUT, times = 2)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(1, result.copiedFiles)
        assertEquals(3, h.uploadsOf("a.jpg"))
        val retries = h.entries(LogAction.RETRYING)
        assertEquals(2, retries.size)
        assertTrue(retries.all { it.severity == LogSeverity.WARNING && it.filePath == "a.jpg" })
        h.assertNoPartialFiles()
    }

    @Test
    fun exhaustedAttemptsFailTheFileAndTheEngineContinues() = runTest {
        val h = CopyEngineHarness(this, mapOf("a.jpg" to "aaaa", "b.jpg" to "bb"))
        h.gateway.failNext(part("a.jpg"), SmbErrorType.TIMEOUT, times = 5)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED_WITH_ERRORS, result.status)
        assertEquals(1, result.failedFiles)
        assertEquals(1, result.copiedFiles)
        assertEquals(5, h.uploadsOf("a.jpg"))
        assertEquals(4, h.entries(LogAction.RETRYING).size)
        val failed = h.entries(LogAction.FAILED).single()
        assertEquals("a.jpg", failed.filePath)
        assertEquals(LogSeverity.ERROR, failed.severity)
        assertTrue(h.gateway.exists(remote("b.jpg")))
        h.assertNoPartialFiles()
    }

    @Test
    fun networkLossWaitsWithoutConsumingAttempts() = runTest {
        val h = CopyEngineHarness(this, mapOf("a.jpg" to "x".repeat(256 * 1024), "b.jpg" to "bb"))
        h.gateway.chunkDelayMs = 100
        var dropped = false
        h.gateway.beforeUpload = {
            if (!dropped) {
                dropped = true
                h.gateway.goOffline()
                h.network.isOnline.value = false
            }
        }
        launch {
            delay(RESTORED_AT)
            h.gateway.goOnline()
            h.network.isOnline.value = true
        }

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(2, result.copiedFiles)
        val waiting = h.entries(LogAction.WAITING_FOR_NETWORK).single()
        assertEquals(LogSeverity.ERROR, waiting.severity)
        assertTrue(h.entries(LogAction.FAILED).isEmpty())
        assertTrue(h.progress.any { it.second.phase == CopyPhase.WAITING_FOR_NETWORK })
        assertEquals(LogSeverity.INFO, h.entries(LogAction.NETWORK_RESTORED).single().severity)
        val copiedA = h.entries(LogAction.COPIED).first { it.filePath == "a.jpg" }
        assertTrue(copiedA.timestampEpochMs - (VirtualClock.BASE + RESTORED_AT) <= 30_000)
        assertEquals(1, h.uploadsOf("b.jpg"))
        val lastUploadOfA = h.gateway.calls.lastIndexOf("upload:${part("a.jpg")}")
        val renameOfA = h.gateway.calls.indexOfFirst { it.startsWith("rename:${part("a.jpg")}") }
        assertTrue(lastUploadOfA < renameOfA)
        h.assertNoPartialFiles()
    }

    private companion object {
        /** Longer than the sum of all five backoffs, so consumed attempts would fail the file. */
        const val RESTORED_AT = 120_000L
    }
}
