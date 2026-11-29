package com.modernsmbsync.domain.copy

import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.model.TransferPlan
import com.modernsmbsync.fakes.FakeClock
import com.modernsmbsync.fakes.FakeLogRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferPlannerTest {
    private val logs = FakeLogRepository()

    private fun source(path: String) = SourceFile("content://t/document/$path", path, path.length.toLong())

    private suspend fun TestScope.plan(paths: List<String>, index: RemoteIndex = RemoteIndex()): TransferPlan {
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)
        return TransferPlanner(logger).plan("op", paths.map(::source), index).also { logger.flush() }
    }

    @Test
    fun sanitizesAndResolvesPerDirectoryLevel() = runTest {
        val plan = plan(
            listOf("CON.txt", "Photos:old/a.jpg", "Photos:old/b?.jpg", "Photos?old/a.jpg", "a/b/c/d.txt", "z.txt"),
        )

        assertEquals(
            listOf("_CON.txt", "Photos_old/a.jpg", "Photos_old/b_.jpg", "Photos_old_1/a.jpg", "a/b/c/d.txt", "z.txt"),
            plan.files.map { it.remoteRelativePath },
        )
        assertEquals(listOf(true, true, true, true, false, false), plan.files.map { it.renamed })
    }

    @Test
    fun logsOneWarningPerChangedName() = runTest {
        plan(listOf("CON.txt", "Photos:old/a.jpg", "Photos:old/b?.jpg", "Photos?old/a.jpg", "z.txt"))

        assertTrue(logs.all.all { it.severity == LogSeverity.WARNING && it.action == LogAction.RENAMED })
        assertEquals(
            setOf("CON.txt → _CON.txt", "Photos:old → Photos_old", "b?.jpg → b_.jpg", "Photos?old → Photos_old_1"),
            logs.all.map { it.message }.toSet(),
        )
        assertEquals(4, logs.all.size)
    }

    @Test
    fun marksFilesThatAlreadyExist() = runTest {
        val plan = plan(listOf("a:b.txt", "sub/x.jpg", "z.txt"), RemoteIndex(listOf("A_B.TXT", "sub/x.jpg")))
        assertEquals(listOf(true, true, false), plan.files.map { it.alreadyExists })
    }

    @Test
    fun keepsTheDeterministicDepthFirstOrderAndCarriesPartCount() = runTest {
        val paths = listOf("a/1.txt", "a/b/2.txt", "a/c.txt", "b.txt")
        val plan = plan(paths, RemoteIndex(partFilesRemoved = 3))
        assertEquals(paths, plan.files.map { it.source.relativePath })
        assertEquals(3, plan.partFilesRemoved)
    }

    @Test
    fun tenThousandPlannedFilesStayUnder5Mb() = runTest {
        val sources = (0 until 100).flatMap { d ->
            (0 until 100).map { f -> source("dir%03d/file%03d.jpg".format(d, f)) }
        }
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)
        val planner = TransferPlanner(logger)
        val before = usedHeap()

        val plan = planner.plan("op", sources, RemoteIndex())
        val after = usedHeap()

        assertEquals(10_000, plan.files.size)
        assertTrue("retained ${(after - before) / 1024} KiB", after - before < 5L * 1024 * 1024)
    }

    private fun usedHeap(): Long {
        repeat(3) {
            System.gc()
            Thread.sleep(50)
        }
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }
}
