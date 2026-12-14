package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.OP
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.files
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.part
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbErrorType
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** US5, FR-037–FR-040: pause, resume and stop never leave partial files on the server. */
class CopyEnginePauseStopTest {
    private fun TestScope.startMidUpload(): Pair<CopyEngineHarness, Job> {
        val h = CopyEngineHarness(this, files(2, size = 4 * 64 * 1024))
        h.gateway.chunkDelayMs = 100
        val job = launch { h.run() }
        advanceTimeBy(250)
        assertTrue(h.gateway.exists(part("f1.jpg")))
        return h to job
    }

    @Test
    fun pauseAbortsTheUploadWithinAChunkAndRemovesThePartFile() = runTest {
        val (h, job) = startMidUpload()

        h.runControl.pause()
        advanceTimeBy(100)
        runCurrent()

        assertFalse(h.gateway.exists(part("f1.jpg")))
        assertEquals(CopyPhase.PAUSED, h.progress.last().second.phase)
        assertEquals(LogSeverity.INFO, h.entries(LogAction.PAUSED).single().severity)
        assertTrue(job.isActive)
        job.cancel()
    }

    @Test
    fun aPausedRunNeverStopsByItself() = runTest {
        val (h, job) = startMidUpload()
        h.runControl.pause()

        advanceTimeBy(24 * 60 * 60 * 1000L)

        assertTrue(job.isActive)
        assertEquals(OperationStatus.RUNNING, h.operations.get(OP)?.status)
        job.cancel()
    }

    @Test
    fun resumeRestartsTheSameFileAndFinishesWithoutCountingARetry() = runTest {
        val (h, job) = startMidUpload()
        h.runControl.pause()
        advanceTimeBy(5_000)

        h.runControl.resume()
        job.join()

        val op = h.operations.get(OP)!!
        assertEquals(OperationStatus.COMPLETED, op.status)
        assertEquals(2, op.copiedFiles)
        assertEquals(2, h.uploadsOf("f1.jpg"))
        assertEquals(1, h.entries(LogAction.RESUMED).size)
        assertTrue(h.entries(LogAction.RETRYING).isEmpty())
        h.assertNoPartialFiles()
    }

    @Test
    fun stopWhileCopyingEndsAsStoppedByUserAndCopiesNothingMore() = runTest {
        val (h, job) = startMidUpload()

        h.runControl.stop()
        job.join()

        val op = h.operations.get(OP)!!
        assertEquals(OperationStatus.STOPPED_BY_USER, op.status)
        assertEquals(0, op.copiedFiles)
        assertEquals(0, h.uploadsOf("f2.jpg"))
        assertEquals(LogSeverity.WARNING, h.entries(LogAction.STOPPED).single().severity)
        h.assertNoPartialFiles()
        assertTrue(h.credential.password.all { it == '\u0000' })
    }

    @Test
    fun stopWhilePausedEndsTheRun() = runTest {
        val (h, job) = startMidUpload()
        h.runControl.pause()
        advanceTimeBy(1_000)

        h.runControl.stop()
        job.join()

        assertEquals(OperationStatus.STOPPED_BY_USER, h.operations.get(OP)?.status)
        assertEquals(1, h.entries(LogAction.PAUSED).size)
        assertEquals(1, h.entries(LogAction.STOPPED).size)
        h.assertNoPartialFiles()
    }

    @Test
    fun pauseDuringARetryDelayIsHonoredBeforeTheNextAttempt() = runTest {
        val h = CopyEngineHarness(this, mapOf("a.jpg" to "x"))
        h.gateway.failNext(part("a.jpg"), SmbErrorType.TIMEOUT, times = 1)
        val job = launch { h.run() }
        runCurrent()
        assertEquals(1, h.uploadsOf("a.jpg"))

        h.runControl.pause()
        advanceTimeBy(60_000)

        assertEquals(1, h.uploadsOf("a.jpg"))
        assertEquals(CopyPhase.PAUSED, h.progress.last().second.phase)
        h.runControl.resume()
        job.join()
        assertEquals(OperationStatus.COMPLETED, h.operations.get(OP)?.status)
    }

    @Test
    fun aNewRunStartsRunningEvenAfterAnEarlierStop() = runTest {
        val h = CopyEngineHarness(this, files(1))
        h.runControl.stop()

        h.run()

        assertEquals(OperationStatus.COMPLETED, h.operations.get(OP)?.status)
    }
}
