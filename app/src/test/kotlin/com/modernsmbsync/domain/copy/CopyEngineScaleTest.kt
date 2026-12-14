package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** SC-002: the engine retains nothing per file beyond the run (contract behavior 14). */
class CopyEngineScaleTest {
    private fun copy(count: Int, pattern: String = "") = runTest(timeout = 5.minutes) {
        val files = (1..count).associate { "d${it % 100}/f$it.jpg" to "x" }
        val harness = CopyEngineHarness(this, files).apply {
            settings.savePathPattern(pattern)
            dates.dates = files.keys.associateWith { path ->
                val n = path.substringAfter("/f").substringBefore('.').toInt()
                FileDate.Known(LocalDate.of(2025, 1 + n % 12, 1 + n % 28), DateSource.EXIF)
            }
        }
        val result = harness.run()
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

    @Test
    fun patternModeRetainedHeapDoesNotGrowWithFileCount() {
        copy(1_000, PATTERN)
        val after1k = retainedHeap()
        copy(10_000, PATTERN)
        val after10k = retainedHeap()

        val growthMb = (after10k - after1k) / (1024.0 * 1024.0)
        assertTrue("retained heap grew by %.1f MB".format(growthMb), growthMb < 10)
    }

    /** plan.md performance goal: the pattern adds at most 30 s for 1,500 files; with fakes this guards against super-linear work. */
    @Test
    fun patternAddsLittleTimeFor1500Files() {
        copy(1_500)
        val plain = measureTime { copy(1_500) }
        val withPattern = measureTime { copy(1_500, PATTERN) }

        assertTrue("pattern added ${withPattern - plain}", withPattern - plain < 30.seconds)
    }

    private companion object {
        const val PATTERN = "Photos/{year}/{month}/{day}"
    }
}
