package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.copy.CopyEngineHarness.Companion.remote
import com.modernsmbsync.domain.filter.FileFilter
import com.modernsmbsync.domain.filter.TimeRange
import com.modernsmbsync.domain.filter.TypeSelection
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.OperationStatus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CopyEngineFilterTest {
    private val files = mapOf("a/IMG_1.jpg" to "one", "clip.mp4" to "video!", "notes.txt" to "n", "scan.pdf" to "pdf")

    /** The run resolves relative ranges from the clock in the device zone. */
    private val today = Instant.ofEpochMilli(VirtualClock.BASE).atZone(ZoneId.systemDefault()).toLocalDate()

    private fun known(date: LocalDate) = FileDate.Known(date, DateSource.EXIF)

    private val imagesAndVideos = TypeSelection.Selected(setOf(MediaKind.IMAGE, MediaKind.VIDEO), emptySet())

    private suspend fun TestScope.harness(filter: FileFilter, pattern: String = "") =
        CopyEngineHarness(this, files).apply {
            settings.saveFileFilter(filter)
            settings.savePathPattern(pattern)
        }

    @Test
    fun theTypeFilterSkipsOtherFilesAndCountsThem() = runTest {
        val h = harness(FileFilter.NEW_SETUP_DEFAULT)

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(2, result.copiedFiles)
        assertEquals(2, result.filteredFiles)
        assertEquals(0, result.failedFiles)
        assertEquals(2, result.totalFiles)
        assertEquals(9L, result.totalBytes)
        assertEquals(listOf(remote("a/IMG_1.jpg"), remote("clip.mp4")), h.gateway.files())
        assertEquals(result, h.operations.get(result.id))
        assertTrue(h.dates.requested.isEmpty())
        assertTrue(h.logs.all.none { it.filePath == "notes.txt" || it.filePath == "scan.pdf" })
    }

    @Test
    fun extraExtensionsAreIncluded() = runTest {
        val h = harness(FileFilter(TypeSelection.Selected(setOf(MediaKind.IMAGE), setOf("pdf")), TimeRange.All))

        val result = h.run()

        assertEquals(listOf(remote("a/IMG_1.jpg"), remote("scan.pdf")), h.gateway.files())
        assertEquals(2, result.filteredFiles)
    }

    @Test
    fun aTimeRangeReadsDatesWithoutAPatternAndSkipsOldAndUndatedFiles() = runTest {
        val h = harness(FileFilter(TypeSelection.All, TimeRange.Last7Days))
        h.dates.dates = mapOf(
            "a/IMG_1.jpg" to known(today.minusDays(2)),
            "clip.mp4" to known(today.minusDays(40)),
            "scan.pdf" to known(today),
        )

        val result = h.run()

        assertEquals(listOf(remote("a/IMG_1.jpg"), remote("scan.pdf")), h.gateway.files())
        assertEquals(2, result.copiedFiles)
        assertEquals(2, result.filteredFiles)
        assertEquals(2, result.totalFiles)
        val phases = h.progress.map { it.second.phase }.distinct()
        assertEquals(
            listOf(CopyPhase.PREPARING, CopyPhase.READING_DATES, CopyPhase.SCANNING_REMOTE, CopyPhase.COPYING),
            phases.take(4),
        )
        assertTrue(
            h.progress.map {
                it.second
            }.filter { it.phase == CopyPhase.READING_DATES }.all { it.datesForFilterOnly },
        )
        assertEquals(listOf("a/IMG_1.jpg", "clip.mp4", "notes.txt", "scan.pdf"), h.dates.requested)
    }

    @Test
    fun datesAreReadOnlyForFilesThatPassTheTypeFilterAndReusedForThePattern() = runTest {
        val h = harness(FileFilter(imagesAndVideos, TimeRange.ThisYear), pattern = "{year}")
        h.dates.dates = mapOf("a/IMG_1.jpg" to known(today), "clip.mp4" to known(today.minusYears(1)))

        val result = h.run()

        assertEquals(listOf("a/IMG_1.jpg", "clip.mp4"), h.dates.requested)
        assertEquals(listOf(remote("${today.year}/IMG_1.jpg")), h.gateway.files())
        assertEquals(3, result.filteredFiles)
    }

    @Test
    fun oneInfoEntryReportsTheFilteredCountAndTheFilter() = runTest {
        val h = harness(FileFilter.NEW_SETUP_DEFAULT)

        h.run()

        val entry = h.entries(LogAction.FILTERED).single()
        assertEquals(LogSeverity.INFO, entry.severity)
        assertTrue(entry.message, entry.message.contains("2"))
        assertTrue(entry.message, entry.message.contains("Images, Videos · All time"))
    }

    @Test
    fun whenEverythingIsFilteredOutNothingIsCopiedAndAWarningIsLogged() = runTest {
        val h = harness(FileFilter(TypeSelection.Selected(emptySet(), setOf("raw")), TimeRange.All))

        val result = h.run()

        assertEquals(OperationStatus.COMPLETED, result.status)
        assertEquals(0, result.copiedFiles)
        assertEquals(0, result.failedFiles)
        assertEquals(4, result.filteredFiles)
        assertEquals(0, result.totalFiles)
        assertTrue(h.gateway.files().isEmpty())
        val entry = h.entries(LogAction.FILTERED).single()
        assertEquals(LogSeverity.WARNING, entry.severity)
        assertTrue(entry.message, entry.message.startsWith("No files match the filter"))
    }

    @Test
    fun withoutARestrictiveFilterNothingIsFilteredOrLogged() = runTest {
        val h = harness(FileFilter.ALL)

        val result = h.run()

        assertEquals(4, result.copiedFiles)
        assertEquals(0, result.filteredFiles)
        assertTrue(h.entries(LogAction.FILTERED).isEmpty())
        assertTrue(h.dates.requested.isEmpty())
    }

    @Test
    fun theFilterNeverDeletesRemoteFiles() = runTest {
        val h = harness(FileFilter.NEW_SETUP_DEFAULT)
        h.gateway.putFile(remote("notes.txt"), 1)
        h.gateway.putFile(remote("old/scan.pdf"), 3)

        h.run()

        assertTrue(h.gateway.exists(remote("notes.txt")))
        assertTrue(h.gateway.exists(remote("old/scan.pdf")))
        assertTrue(h.gateway.calls.none { it.startsWith("delete:") && !it.endsWith(RemoteScanner.PART_SUFFIX) })
    }
}
