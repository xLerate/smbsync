package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.OP
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.part
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.remote
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

class CopyEngineHappyPathTest {
    private val nested = mapOf("a.jpg" to "aaaa", "sub/b.jpg" to "bb", "sub/deep/c.jpg" to "c")

    @Test
    fun copiesNestedFilesThroughPartFiles() = runTest {
        val h = CopyEngineHarness(this, nested)
        var statusDuringUpload: OperationStatus? = null
        h.gateway.beforeUpload = { statusDuringUpload = h.operations.get(OP)?.status }

        val result = h.run()

        assertEquals(OperationStatus.RUNNING, statusDuringUpload)
        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(result, h.operations.get(OP))
        assertEquals(3, result.totalFiles)
        assertEquals(3, result.copiedFiles)
        assertEquals(7L, result.bytesTransferred)
        assertEquals(listOf("a.jpg", "sub/b.jpg", "sub/deep/c.jpg").map(::remote), h.gateway.files())
        assertEquals(
            listOf("upload:${part("a.jpg")}", "size:${part("a.jpg")}", "rename:${part("a.jpg")}->${remote("a.jpg")}"),
            h.gateway.calls.filter { it.contains("a.jpg") },
        )
        val copied = h.entries(LogAction.COPIED)
        assertEquals(listOf("a.jpg", "sub/b.jpg", "sub/deep/c.jpg"), copied.map { it.filePath })
        assertTrue(copied.all { it.severity == LogSeverity.INFO })
        assertEquals(LogAction.OPERATION_STARTED, h.logs.all.first().action)
        assertEquals(LogAction.OPERATION_FINISHED, h.logs.all.last().action)
        assertTrue(h.credential.password.all { it == '\u0000' })
    }

    @Test
    fun logsTheNegotiatedConnection() = runTest {
        val h = CopyEngineHarness(this, nested)

        h.run()

        val connected = h.entries(LogAction.CONNECTED).single()
        assertEquals(LogSeverity.INFO, connected.severity)
        assertTrue(connected.message, connected.message.contains("SMB 3.1.1"))
        assertTrue(connected.message, connected.message.contains("signing off"))
        assertTrue(connected.message, connected.message.contains("encryption on"))
    }

    @Test
    fun removesLeftoverPartFiles() = runTest {
        val h = CopyEngineHarness(this, nested)
        h.gateway.putFile(part("old.jpg"))

        h.run()

        assertFalse(h.gateway.exists(part("old.jpg")))
        assertEquals(listOf("old.jpg.smbsync.part"), h.entries(LogAction.PART_FILE_REMOVED).map { it.filePath })
    }

    @Test
    fun skipsFilesThatAlreadyExist() = runTest {
        val h = CopyEngineHarness(this, nested)
        h.gateway.putFile(remote("SUB/B.JPG"), size = 2)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(2, result.copiedFiles)
        assertEquals(1, result.skippedFiles)
        assertEquals(result.totalFiles, result.copiedFiles + result.skippedFiles + result.failedFiles)
        assertEquals(0, h.uploadsOf("sub/b.jpg"))
        val skipped = h.entries(LogAction.SKIPPED).single()
        assertEquals("sub/b.jpg", skipped.filePath)
        assertEquals(LogSeverity.INFO, skipped.severity)
        assertTrue(skipped.message, skipped.message.contains("already exists"))
    }

    @Test
    fun progressIsThrottledTo250msPlusPhaseChanges() = runTest {
        val h = CopyEngineHarness(this, CopyEngineHarness.files(count = 20, size = 4 * CHUNK))
        h.gateway.chunkDelayMs = 100

        h.run()

        val phases = h.progress.map { it.second.phase }.fold(listOf<CopyPhase>()) { acc, phase ->
            if (acc.lastOrNull() == phase) acc else acc + phase
        }
        assertEquals(
            listOf(
                CopyPhase.PREPARING,
                CopyPhase.SCANNING_REMOTE,
                CopyPhase.COPYING,
                CopyPhase.FINISHING,
                CopyPhase.DONE,
            ),
            phases,
        )
        h.progress.zipWithNext().filter { (a, b) -> a.second.phase == b.second.phase }.forEach { (a, b) ->
            assertTrue("updates at ${a.first} and ${b.first}", b.first - a.first >= 250)
        }
        assertTrue(h.progress.count { it.second.phase == CopyPhase.COPYING } >= 10)
        val done = h.progress.last().second
        assertEquals(20, done.processedFiles)
        assertEquals(20, done.totalFiles)
        assertEquals(100, done.percent)
    }

    @Test
    fun etaFollowsTheDataModel() = runTest {
        val h = CopyEngineHarness(this, CopyEngineHarness.files(count = 20, size = 4 * CHUNK))
        h.gateway.chunkDelayMs = 100

        h.run()

        val copyingStart = h.progress.first { it.second.phase == CopyPhase.COPYING }.first
        h.progress.forEach { (time, p) ->
            val expected = when {
                p.phase != CopyPhase.COPYING || time - copyingStart < 3_000 || p.bytesPerSecond == 0L -> null
                else -> ceil((p.totalBytes - p.bytesTransferred).toDouble() / p.bytesPerSecond).toLong()
            }
            assertEquals("at $time: $p", expected, p.etaSeconds)
        }
        assertTrue(h.progress.any { it.second.etaSeconds != null })
        assertNull(h.progress.last().second.etaSeconds)
    }

    private companion object {
        const val CHUNK = 64 * 1024
    }
}
