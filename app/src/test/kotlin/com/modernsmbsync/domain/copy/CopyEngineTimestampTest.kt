package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.remote
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** FR-038: copied files keep the source's last-modified time. */
class CopyEngineTimestampTest {
    private val files = mapOf("a.jpg" to "aaaa", "sub/b.jpg" to "bb")

    @Test
    fun copiedFilesKeepTheSourceLastModifiedTime() = runTest {
        val h = CopyEngineHarness(this, files)
        h.local.lastModified = mapOf("a.jpg" to A_MS, "sub/b.jpg" to B_MS)

        h.run()

        assertEquals(A_MS, h.gateway.lastModified(remote("a.jpg")))
        assertEquals(B_MS, h.gateway.lastModified(remote("sub/b.jpg")))
    }

    @Test
    fun unknownSourceTimeLeavesTheServerTime() = runTest {
        val h = CopyEngineHarness(this, files)
        h.local.lastModified = mapOf("a.jpg" to A_MS)

        h.run()

        assertEquals(0L, h.gateway.lastModified(remote("sub/b.jpg")))
        assertTrue(h.gateway.calls.none { it.startsWith("setLastModified:") && it.contains("b.jpg") })
    }

    @Test
    fun rejectedTimestampIsAWarningAndTheFileStillCounts() = runTest {
        val h = CopyEngineHarness(this, files)
        h.local.lastModified = mapOf("a.jpg" to A_MS, "sub/b.jpg" to B_MS)
        h.gateway.rejectTimestamps = true

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(2, result.copiedFiles)
        assertEquals(listOf("a.jpg", "sub/b.jpg").map(::remote), h.gateway.files())
        val warnings = h.entries(LogAction.TIMESTAMP_NOT_SET)
        assertEquals(listOf("a.jpg", "sub/b.jpg"), warnings.map { it.filePath })
        assertTrue(warnings.all { it.severity == LogSeverity.WARNING })
    }

    private companion object {
        const val A_MS = 1_600_000_000_000L
        const val B_MS = 1_650_000_000_500L
    }
}
