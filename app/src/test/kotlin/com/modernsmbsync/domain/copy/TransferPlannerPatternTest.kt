package com.modernsmbsync.domain.copy

import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.model.TransferPlan
import com.modernsmbsync.domain.pattern.PathPattern
import com.modernsmbsync.domain.pattern.PatternResult
import com.modernsmbsync.domain.pattern.TargetPathResolver
import com.modernsmbsync.fakes.FakeClock
import com.modernsmbsync.fakes.FakeLogRepository
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TransferPlannerPatternTest {
    private val logs = FakeLogRepository()
    private val pattern = (PathPattern.parse("Photos/{year}/{month}") as PatternResult.Valid).pattern
    private val march = FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF)
    private val april = FileDate.Known(LocalDate.of(2025, 4, 1), DateSource.EXIF)

    private data class Local(val path: String, val size: Long, val date: FileDate, val mimeType: String? = null)

    private fun source(file: Local) =
        SourceFile("content://t/document/${file.path}", file.path, file.size, 0, file.mimeType)

    private suspend fun TestScope.plan(files: List<Local>, index: RemoteIndex = RemoteIndex()): TransferPlan {
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)
        val resolved = files.map { source(it) to TargetPathResolver.targetFor(pattern, it.date) }
        return TransferPlanner(logger).planWithPattern("op", resolved, index).also { logger.flush() }
    }

    private fun TransferPlan.paths() = files.map { it.remoteRelativePath }

    private fun messages(action: LogAction) = logs.all.filter { it.action == action }.map { it.message }

    @Test
    fun flattensLocalSubfoldersIntoTheResolvedFolders() = runTest {
        val plan = plan(
            listOf(Local("a/IMG_1.jpg", 3, march), Local("b/c/IMG_2.jpg", 3, march), Local("IMG_3.jpg", 3, april)),
        )

        assertEquals(
            listOf("IMG_3.jpg", "a/IMG_1.jpg", "b/c/IMG_2.jpg"),
            plan.files.map { it.source.relativePath },
        )
        assertEquals(
            listOf("Photos/2025/04/IMG_3.jpg", "Photos/2025/03/IMG_1.jpg", "Photos/2025/03/IMG_2.jpg"),
            plan.paths(),
        )
        assertEquals(listOf("Photos/2025/04", "Photos/2025/03", "Photos/2025/03"), plan.files.map { it.createsFolder })
        assertTrue(plan.files.none { it.renamed || it.alreadyExists })
        assertTrue(logs.all.isEmpty())
    }

    @Test
    fun sameNameAndSameSizeOnTheServerIsSkipped() = runTest {
        val plan = plan(listOf(Local("IMG.jpg", 3, march)), RemoteIndex(mapOf("photos/2025/03/img.JPG" to 3L)))

        assertEquals(listOf("Photos/2025/03/IMG.jpg"), plan.paths())
        assertTrue(plan.files.single().alreadyExists)
        assertTrue(logs.all.isEmpty())
    }

    @Test
    fun sameNameWithDifferentSizeIsCopiedUnderTheNextFreeName() = runTest {
        val index = RemoteIndex(mapOf("Photos/2025/03/IMG.jpg" to 9L, "Photos/2025/03/IMG_1.jpg" to 8L))

        val plan = plan(listOf(Local("IMG.jpg", 3, march)), index)

        assertEquals(listOf("Photos/2025/03/IMG_2.jpg"), plan.paths())
        assertEquals(listOf(true), plan.files.map { it.renamed })
        assertEquals(listOf(false), plan.files.map { it.alreadyExists })
        val renamed = logs.all.single { it.action == LogAction.RENAMED }
        assertEquals(LogSeverity.WARNING, renamed.severity)
        assertEquals("IMG.jpg", renamed.filePath)
        assertTrue(renamed.message, renamed.message.startsWith("IMG.jpg → IMG_2.jpg"))
    }

    @Test
    fun anEarlierRenamedCopyWithTheSameSizeIsSkipped() = runTest {
        val index = RemoteIndex(mapOf("Photos/2025/03/IMG.jpg" to 9L, "Photos/2025/03/IMG_1.jpg" to 3L))

        val plan = plan(listOf(Local("IMG.jpg", 3, march)), index)

        assertEquals(listOf("Photos/2025/03/IMG_1.jpg"), plan.paths())
        assertTrue(plan.files.single().alreadyExists)
        assertTrue(messages(LogAction.RENAMED).isEmpty())
    }

    @Test
    fun namesClaimedInThisRunCountLikeServerFiles() = runTest {
        // Given in reverse order: processing follows the sorted original paths.
        val plan = plan(
            listOf(
                Local("c/IMG.jpg", 3, march),
                Local("b/IMG.jpg", 5, march),
                Local("a/IMG.jpg", 3, march),
                Local("d/IMG.jpg", 3, april),
            ),
        )

        assertEquals(
            listOf("a/IMG.jpg", "b/IMG.jpg", "c/IMG.jpg", "d/IMG.jpg"),
            plan.files.map {
                it.source.relativePath
            },
        )
        assertEquals(
            listOf(
                "Photos/2025/03/IMG.jpg",
                "Photos/2025/03/IMG_1.jpg",
                "Photos/2025/03/IMG.jpg",
                "Photos/2025/04/IMG.jpg",
            ),
            plan.paths(),
        )
        assertEquals(listOf(false, false, true, false), plan.files.map { it.alreadyExists })
        assertEquals(1, messages(LogAction.RENAMED).size)
    }

    @Test
    fun aRerunAfterTheFirstCopySkipsEverythingAndRenamesNothing() = runTest {
        val files = listOf(Local("a/IMG.jpg", 3, march), Local("b/IMG.jpg", 5, march), Local("x.jpg", 1, april))
        val first = plan(files)
        val index = RemoteIndex(first.files.associate { it.remoteRelativePath to it.source.sizeBytes })
        logs.all.size.let { before ->
            val second = plan(files, index)

            assertEquals(first.paths(), second.paths())
            assertTrue(second.files.all { it.alreadyExists })
            assertEquals(before, logs.all.size)
        }
    }

    @Test
    fun sanitizesFileAndFolderNamesAndLogsEachChangeOnce() = runTest {
        val odd = (PathPattern.parse("Photos: {year}") as PatternResult.Valid).pattern
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)
        val resolved = listOf("a:b.jpg", "c.jpg").map {
            source(Local(it, 1, march)) to TargetPathResolver.targetFor(odd, march)
        }

        val plan = TransferPlanner(logger).planWithPattern("op", resolved, RemoteIndex())
        logger.flush()

        assertEquals(listOf("Photos_ 2025/a_b.jpg", "Photos_ 2025/c.jpg"), plan.paths())
        assertEquals(listOf(true, false), plan.files.map { it.renamed })
        assertEquals(setOf("Photos: 2025 → Photos_ 2025", "a:b.jpg → a_b.jpg"), messages(LogAction.RENAMED).toSet())
        assertEquals(2, messages(LogAction.RENAMED).size)
    }

    @Test
    fun dateFallbacksOfPhotosVideosAndUnknownDatesAreLogged() = runTest {
        val modified = FileDate.Known(LocalDate.of(2024, 12, 24), DateSource.LAST_MODIFIED)

        val plan = plan(
            listOf(
                Local("nodate.jpg", 1, modified, "image/jpeg"),
                Local("clip.mp4", 1, modified, "video/mp4"),
                Local("notes.txt", 1, modified, "text/plain"),
                Local("scan.pdf", 1, FileDate.Unknown, "application/pdf"),
                Local("photo.jpg", 1, march, "image/jpeg"),
            ),
        )

        assertEquals(
            listOf(
                "Photos/2024/12/clip.mp4",
                "Photos/2024/12/nodate.jpg",
                "Photos/2024/12/notes.txt",
                "Photos/2025/03/photo.jpg",
                "Photos/Unknown date/scan.pdf",
            ),
            plan.paths(),
        )
        val fallbacks = logs.all.filter { it.action == LogAction.DATE_FALLBACK }
        assertEquals(listOf("clip.mp4", "nodate.jpg", "scan.pdf"), fallbacks.map { it.filePath })
        assertTrue(fallbacks.all { it.severity == LogSeverity.WARNING })
        assertTrue(fallbacks[0].message, fallbacks[0].message.contains("2024-12-24"))
        assertTrue(fallbacks[2].message, fallbacks[2].message.contains("Unknown date"))
    }

    @Test
    fun mirrorPlanningIsUnchangedAndCreatesNoFolders() = runTest {
        val logger = OperationLogger(logs, FakeClock(), backgroundScope)
        val files = listOf("a/IMG.jpg", "b/IMG.jpg").map { source(Local(it, 1, march)) }

        val plan = TransferPlanner(logger).plan("op", files, RemoteIndex(listOf("a/img.jpg")))

        assertEquals(listOf("a/IMG.jpg", "b/IMG.jpg"), plan.paths())
        assertEquals(listOf(true, false), plan.files.map { it.alreadyExists })
        assertEquals(listOf(null, null), plan.files.map { it.createsFolder })
    }
}
