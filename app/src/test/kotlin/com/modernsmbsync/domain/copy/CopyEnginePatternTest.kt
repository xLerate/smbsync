package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.remote
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CopyEnginePatternTest {
    private val files = mapOf("a/IMG_1.jpg" to "one", "b/c/IMG_2.jpg" to "two!", "notes.txt" to "n")
    private val march = FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF)
    private val april = FileDate.Known(LocalDate.of(2025, 4, 1), DateSource.EXIF)

    private suspend fun TestScope.harness(pattern: String, tree: Map<String, String> = files) =
        CopyEngineHarness(this, tree).apply {
            settings.savePathPattern(pattern)
            dates.dates = mapOf("a/IMG_1.jpg" to march, "b/c/IMG_2.jpg" to april)
        }

    private fun CopyEngineHarness.phases() = progress.map { it.second.phase }.distinct()

    private fun CopyEngineHarness.ensureCalls(path: String) = gateway.calls.count { it == "ensureDirectories:$path" }

    @Test
    fun sortsFilesIntoDateFoldersAndFlattensSubfolders() = runTest {
        val h = harness("Photos/{year}/{month}")

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(3, result.copiedFiles)
        assertEquals(
            listOf(
                remote("Photos/2025/03/IMG_1.jpg"),
                remote("Photos/2025/04/IMG_2.jpg"),
                remote("Photos/Unknown date/notes.txt"),
            ),
            h.gateway.files(),
        )
        h.assertNoPartialFiles()
        val fallback = h.entries(LogAction.DATE_FALLBACK).single()
        assertEquals("notes.txt", fallback.filePath)
        assertEquals(LogSeverity.WARNING, fallback.severity)
    }

    @Test
    fun datesAreReadOnlyWhenThePatternHasVariables() = runTest {
        harness("").apply { run("op-empty") }.also { assertTrue(it.dates.requested.isEmpty()) }
        harness("Backup").apply { run("op-fixed") }.also { assertTrue(it.dates.requested.isEmpty()) }
        harness("{year}").apply { run("op-var") }.also {
            assertEquals(listOf("a/IMG_1.jpg", "b/c/IMG_2.jpg", "notes.txt"), it.dates.requested)
        }
    }

    @Test
    fun reportsTheReadingDatesPhaseWithCounts() = runTest {
        val h = harness("Photos/{year}/{month}")

        h.run()

        assertEquals(CopyPhase.READING_DATES, h.phases()[1])
        val reading = h.progress.map { it.second }.filter { it.phase == CopyPhase.READING_DATES }
        assertTrue(reading.none { it.datesForFilterOnly })
        assertTrue(reading.all { it.totalFiles == 3 })
        assertEquals(0, reading.first().processedFiles)
        assertEquals(
            listOf(CopyPhase.PREPARING, CopyPhase.READING_DATES, CopyPhase.SCANNING_REMOTE, CopyPhase.COPYING),
            h.phases().take(4),
        )
    }

    @Test
    fun createsEachFolderOnceAndLogsOnlyNewFolders() = runTest {
        val h = harness("Photos/{year}/{month}", files + ("d/IMG_3.jpg" to "three"))
        h.dates.dates += "d/IMG_3.jpg" to march
        h.gateway.putFile(remote("Photos/2025/03/other.jpg"), 99)

        h.run()

        assertEquals(1, h.ensureCalls(remote("Photos/2025/03")))
        assertEquals(1, h.ensureCalls(remote("Photos/2025/04")))
        val created = h.entries(LogAction.FOLDER_CREATED)
        assertEquals(listOf("Photos/2025/04", "Photos/Unknown date"), created.map { it.filePath })
        assertTrue(created.all { it.severity == LogSeverity.INFO })
    }

    @Test
    fun aRerunSkipsEverythingAndCreatesNothing() = runTest {
        val h = harness("Photos/{year}/{month}")
        h.run("op-1")
        val logsBefore = h.logs.all.size

        val second = h.rerun("op-2")

        assertEquals(3, second.skippedFiles)
        assertEquals(0, second.copiedFiles)
        val secondRun = h.logs.all.drop(logsBefore)
        assertTrue(secondRun.none { it.action == LogAction.FOLDER_CREATED || it.action == LogAction.RENAMED })
        assertEquals(3, h.gateway.files().size)
    }

    @Test
    fun aClashWithADifferentFileIsCopiedUnderANewName() = runTest {
        val h = harness("Photos/{year}/{month}")
        h.gateway.putFile(remote("Photos/2025/03/IMG_1.jpg"), 99)

        val result = h.run()

        assertEquals(3, result.copiedFiles)
        assertTrue(h.gateway.exists(remote("Photos/2025/03/IMG_1_1.jpg")))
        assertEquals("IMG_1.jpg → IMG_1_1.jpg", h.entries(LogAction.RENAMED).single().message.substringBefore(" ("))
    }

    @Test
    fun emptyPatternKeepsTheMirroredBehavior() = runTest {
        val h = harness("")

        val result = h.run()

        assertEquals(3, result.copiedFiles)
        assertEquals(
            listOf(remote("a/IMG_1.jpg"), remote("b/c/IMG_2.jpg"), remote("notes.txt")),
            h.gateway.files(),
        )
        assertTrue(CopyPhase.READING_DATES !in h.phases())
        assertTrue(h.entries(LogAction.FOLDER_CREATED).isEmpty())
        assertTrue(h.entries(LogAction.DATE_FALLBACK).isEmpty())
    }

    @Test
    fun aPatternWithoutVariablesPrefixesTheMirroredPaths() = runTest {
        val h = harness("Backup/Phone")

        h.run("op-1")
        val second = h.rerun("op-2")

        assertEquals(
            listOf(
                remote("Backup/Phone/a/IMG_1.jpg"),
                remote("Backup/Phone/b/c/IMG_2.jpg"),
                remote("Backup/Phone/notes.txt"),
            ),
            h.gateway.files(),
        )
        assertEquals(3, second.skippedFiles)
    }

    @Test
    fun anInvalidSavedPatternCopiesNothing() = runTest {
        val h = harness("Photos/{hour}")

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED_WITH_ERRORS, result.status)
        assertEquals(3, result.failedFiles)
        assertTrue(h.gateway.files().isEmpty())
    }
}
