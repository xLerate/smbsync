package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

/** SC-002: the engine retains nothing per file beyond the run (contract behavior 14). */
class CopyEngineScaleTest {
    private fun copy(count: Int) = runTest(timeout = 5.minutes) {
        val files = (1..count).associate { "d${it % 100}/f$it.jpg" to "x" }
        val result = CopyEngineHarness(this, files).run()
        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(count, result.copiedFiles)
    }

    private fun retainedHeap(): Long {
        val runtime = Runtime.getRuntime()
        repeat(3) {
            System.gc()
            Thread.sleep(50)
        }
        return runtime.totalMemory() - runtime.freeMemory()
    }

    @Test
    fun retainedHeapDoesNotGrowWithFileCount() {
        copy(1_000)
        val after1k = retainedHeap()
        copy(10_000)
        val after10k = retainedHeap()

        val growthMb = (after10k - after1k) / (1024.0 * 1024.0)
        assertTrue("retained heap grew by %.1f MB".format(growthMb), growthMb < 10)
    }
}
