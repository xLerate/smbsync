package com.modernsmbsync.data.media

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.fakes.TestJpeg
import com.modernsmbsync.testutil.testAppDispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AndroidMediaDateReaderTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val contents = mutableMapOf<String, ByteArray>()
    private val videoDates = mutableMapOf<String, String?>()
    private val opened = mutableListOf<String>()

    private fun TestScope.reader(zone: ZoneId = berlin, video: VideoDateSource = VideoDateSource { videoDates[it] }) =
        AndroidMediaDateReader(
            openInput = { uri ->
                opened += uri
                contents[uri]?.inputStream() ?: throw FileNotFoundException(uri)
            },
            videoDates = video,
            dispatchers = testAppDispatchers(StandardTestDispatcher(testScheduler)),
            zone = { zone },
        )

    private fun file(name: String, mimeType: String?, lastModified: Long = 0, content: ByteArray? = null): SourceFile {
        val uri = "content://t/document/$name"
        content?.let { contents[uri] = it }
        return SourceFile(uri, "sub/$name", content?.size?.toLong() ?: 1, lastModified, mimeType)
    }

    private fun epochMs(iso: String) = Instant.parse(iso).toEpochMilli()

    private fun known(y: Int, m: Int, d: Int, source: DateSource) = FileDate.Known(LocalDate.of(y, m, d), source)

    @Test
    fun usesDateTimeOriginalFirst() = runTest {
        val jpeg = TestJpeg.withExif("2025:03:07 21:30:00", "2025:04:01 08:00:00")

        assertEquals(known(2025, 3, 7, DateSource.EXIF), reader().dateOf(file("a.jpg", "image/jpeg", 1, jpeg)))
    }

    @Test
    fun fallsBackToDateTimeDigitized() = runTest {
        val jpeg = TestJpeg.withExif(dateTimeDigitized = "2025:04:01 08:00:00")

        assertEquals(known(2025, 4, 1, DateSource.EXIF), reader().dateOf(file("a.jpg", "image/jpeg", 1, jpeg)))
    }

    @Test
    fun invalidExifDatesAreRejected() = runTest {
        val zero = TestJpeg.withExif("0000:00:00 00:00:00", "2025:04:01 08:00:00")
        val old = TestJpeg.withExif("1969:12:31 23:59:59")
        val garbage = TestJpeg.withExif("not a date at all!!")
        val modified = epochMs("2024-12-24T10:00:00Z")

        assertEquals(known(2025, 4, 1, DateSource.EXIF), reader().dateOf(file("z.jpg", "image/jpeg", 1, zero)))
        assertEquals(
            known(2024, 12, 24, DateSource.LAST_MODIFIED),
            reader().dateOf(file("o.jpg", "image/jpeg", modified, old)),
        )
        assertEquals(
            known(2024, 12, 24, DateSource.LAST_MODIFIED),
            reader().dateOf(file("g.jpg", "image/jpeg", modified, garbage)),
        )
    }

    @Test
    fun exifIsTakenAsWallClockTime() = runTest {
        val lateEvening = TestJpeg.withExif("2025:03:07 23:30:00")

        val date = reader(zone = ZoneId.of("Pacific/Kiritimati")).dateOf(file("a.jpg", "image/jpeg", 1, lateEvening))

        assertEquals(known(2025, 3, 7, DateSource.EXIF), date)
    }

    @Test
    fun imagesAreRecognizedByExtensionWithoutMimeType() = runTest {
        val jpeg = TestJpeg.withExif("2025:03:07 21:30:00")

        assertEquals(known(2025, 3, 7, DateSource.EXIF), reader().dateOf(file("IMG.JPG", null, 1, jpeg)))
    }

    @Test
    fun videoDateIsConvertedFromUtcToTheDeviceZone() = runTest {
        val video = file("v.mp4", "video/mp4", 1)
        videoDates[video.documentUri] = "20250104T233000.000Z"

        assertEquals(known(2025, 1, 5, DateSource.VIDEO_METADATA), reader().dateOf(video))
        assertEquals(
            known(2025, 1, 4, DateSource.VIDEO_METADATA),
            reader(zone = ZoneId.of("UTC")).dateOf(video),
        )
    }

    @Test
    fun invalidOrMissingVideoDatesFallBackToLastModified() = runTest {
        val modified = epochMs("2024-12-24T23:30:00Z")
        val epoch1904 = file("old.mp4", "video/mp4", modified)
        videoDates[epoch1904.documentUri] = "19040101T000000.000Z"
        val missing = file("none.mp4", "video/mp4", modified)

        // 23:30 UTC is already the 25th in Berlin.
        assertEquals(known(2024, 12, 25, DateSource.LAST_MODIFIED), reader().dateOf(epoch1904))
        assertEquals(known(2024, 12, 25, DateSource.LAST_MODIFIED), reader().dateOf(missing))
    }

    @Test
    fun otherFilesUseLastModifiedWithoutReadingThem() = runTest {
        val pdf = file("scan.pdf", "application/pdf", epochMs("2024-06-01T12:00:00Z"), byteArrayOf(1, 2))

        assertEquals(known(2024, 6, 1, DateSource.LAST_MODIFIED), reader().dateOf(pdf))
        assertTrue(opened.isEmpty())
    }

    @Test
    fun unknownLastModifiedGivesUnknown() = runTest {
        assertEquals(FileDate.Unknown, reader().dateOf(file("scan.pdf", "application/pdf", 0)))
        assertEquals(FileDate.Unknown, reader().dateOf(file("a.jpg", "image/jpeg", 0, byteArrayOf(1))))
    }

    @Test
    fun neverThrows() = runTest {
        val modified = epochMs("2024-06-01T12:00:00Z")
        val unreadable = file("gone.jpg", "image/jpeg", modified)
        val throwing = reader(video = { throw IOException("broken") })

        assertEquals(known(2024, 6, 1, DateSource.LAST_MODIFIED), reader().dateOf(unreadable))
        assertEquals(
            known(2024, 6, 1, DateSource.LAST_MODIFIED),
            throwing.dateOf(file("v.mp4", "video/mp4", modified)),
        )
    }
}
