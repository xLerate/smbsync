package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.files
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.part
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.remote
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbErrorType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyEngineFailureTest {
    @Test
    fun authenticationFailureAtConnectFailsFast() = runTest {
        val h = CopyEngineHarness(this, files(3), credentialPassword = "wrong")

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED_WITH_ERRORS, result.status)
        assertEquals(3, result.failedFiles)
        assertEquals(0, result.copiedFiles)
        assertEquals(1, h.logs.all.count { it.severity == LogSeverity.CRITICAL })
        val failed = h.entries(LogAction.FAILED)
        assertEquals(listOf("f1.jpg", "f2.jpg", "f3.jpg"), failed.map { it.filePath })
        assertTrue(failed.all { it.severity == LogSeverity.ERROR && it.message.contains("authentication") })
        assertTrue(h.gateway.calls.none { it.startsWith("upload:") })
    }

    @Test
    fun authenticationExpiryMidRunFailsOnlyThatFile() = runTest {
        val h = CopyEngineHarness(this, files(4))
        h.gateway.failNext(part("f2.jpg"), SmbErrorType.AUTHENTICATION_FAILED)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED_WITH_ERRORS, result.status)
        assertEquals(3, result.copiedFiles)
        val failed = h.entries(LogAction.FAILED).single()
        assertEquals("f2.jpg", failed.filePath)
        assertEquals(LogSeverity.ERROR, failed.severity)
        assertTrue(failed.message, failed.message.contains("authentication error"))
        assertEquals(1, h.uploadsOf("f3.jpg"))
        assertEquals(1, h.uploadsOf("f4.jpg"))
        assertFalse(h.gateway.exists(remote("f2.jpg")))
        h.assertNoPartialFiles()
    }

    @Test
    fun sizeMismatchIsRetriedAndFailsAfterFiveAttempts() = runTest {
        val h = CopyEngineHarness(this, files(2))
        h.gateway.shortenNextUploads(part("f1.jpg"), times = 5)

        val result = h.run()

        assertEquals(1, result.failedFiles)
        assertEquals(1, result.copiedFiles)
        assertEquals(5, h.uploadsOf("f1.jpg"))
        assertEquals(5, h.gateway.calls.count { it == "delete:${part("f1.jpg")}" })
        val mismatches = h.logs.all.filter { it.filePath == "f1.jpg" && it.severity == LogSeverity.ERROR }
        assertEquals(
            listOf(LogAction.RETRYING, LogAction.RETRYING, LogAction.RETRYING, LogAction.RETRYING, LogAction.FAILED),
            mismatches.map {
                it.action
            },
        )
        assertFalse(h.gateway.exists(remote("f1.jpg")))
        h.assertNoPartialFiles()
    }

    @Test
    fun sizeMismatchRecoversOnRetry() = runTest {
        val h = CopyEngineHarness(this, files(1))
        h.gateway.shortenNextUploads(part("f1.jpg"), times = 1)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(2, h.uploadsOf("f1.jpg"))
        h.assertNoPartialFiles()
    }

    @Test
    fun renameTargetCreatedConcurrentlyIsSkipped() = runTest {
        val h = CopyEngineHarness(this, files(1))
        h.gateway.beforeRename = { if (it == remote("f1.jpg")) h.gateway.putFile(remote("f1.jpg"), size = 99) }

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(1, result.skippedFiles)
        assertEquals(LogSeverity.INFO, h.entries(LogAction.SKIPPED).single().severity)
        h.assertNoPartialFiles()
    }

    @Test
    fun accessDeniedFailsOneFileWhileOthersAreCopied() = runTest {
        val h = CopyEngineHarness(this, files(3))
        h.gateway.failNext(part("f2.jpg"), SmbErrorType.ACCESS_DENIED)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED_WITH_ERRORS, result.status)
        assertEquals(2, result.copiedFiles)
        assertEquals(1, result.failedFiles)
        assertEquals(1, h.uploadsOf("f2.jpg"))
        assertEquals("f2.jpg", h.entries(LogAction.FAILED).single().filePath)
        assertEquals(listOf("f1.jpg", "f3.jpg").map(::remote), h.gateway.files())
    }

    @Test
    fun diskFullStopsTheRun() = runTest {
        val h = CopyEngineHarness(this, files(5, size = 100 * 1024))
        h.gateway.diskFullAfterBytes(150 * 1024)

        val result = h.run()

        assertEquals(OperationStatus.STOPPED_DISK_FULL, result.status)
        assertEquals(1, result.copiedFiles)
        assertEquals(4, result.failedFiles)
        val critical = h.logs.all.single { it.severity == LogSeverity.CRITICAL }
        assertTrue(critical.message, critical.message.contains("Remote share is full"))
        val failed = h.entries(LogAction.FAILED)
        assertEquals(listOf("f2.jpg", "f3.jpg", "f4.jpg", "f5.jpg"), failed.map { it.filePath })
        assertTrue(failed.all { it.message.contains("insufficient space") })
        assertTrue(h.gateway.calls.none { it.startsWith("upload:") && (it.contains("f3") || it.contains("f4")) })
        assertEquals(listOf(remote("f1.jpg")), h.gateway.files())
    }
}
