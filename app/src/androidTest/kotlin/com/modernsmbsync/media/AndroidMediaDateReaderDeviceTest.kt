package com.modernsmbsync.media

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.modernsmbsync.core.defaultAppDispatchers
import com.modernsmbsync.data.media.AndroidMediaDateReader
import com.modernsmbsync.data.media.DateSource
import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.media.RetrieverVideoDateSource
import com.modernsmbsync.domain.model.SourceFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads real metadata with the platform's ExifInterface and MediaMetadataRetriever (quickstart P2–P3).
 * The assets were generated with Pillow (EXIF DateTimeOriginal 2025:03:07 21:30:00) and ffmpeg
 * (`-metadata creation_time=2025-01-04T23:30:00Z`).
 */
@RunWith(AndroidJUnit4::class)
class AndroidMediaDateReaderDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val appContext = instrumentation.targetContext

    /** Copies a test asset to a file the retriever can open by Uri. */
    private fun asset(name: String): File = File(appContext.cacheDir, name).apply {
        instrumentation.context.assets.open(name).use { input -> outputStream().use { input.copyTo(it) } }
    }

    private fun reader(zone: String) = AndroidMediaDateReader(
        openInput = { uri -> File(Uri.parse(uri).path!!).inputStream() },
        videoDates = RetrieverVideoDateSource(appContext),
        dispatchers = defaultAppDispatchers(),
        zone = { ZoneId.of(zone) },
    )

    private fun source(file: File, mimeType: String) =
        SourceFile(Uri.fromFile(file).toString(), "DCIM/${file.name}", file.length(), file.lastModified(), mimeType)

    @Test
    fun readsTheExifDateTimeOriginalOfAJpeg() = runBlocking {
        val jpeg = source(asset("exif_2025_03_07.jpg"), "image/jpeg")

        assertEquals(
            FileDate.Known(LocalDate.of(2025, 3, 7), DateSource.EXIF),
            reader("Pacific/Kiritimati").dateOf(jpeg),
        )
    }

    @Test
    fun readsTheRecordingDateOfAnMp4InTheDeviceZone() = runBlocking {
        val video = source(asset("video_2025_01_04T2330Z.mp4"), "video/mp4")

        assertEquals(FileDate.Known(LocalDate.of(2025, 1, 4), DateSource.VIDEO_METADATA), reader("UTC").dateOf(video))
        assertEquals(
            FileDate.Known(LocalDate.of(2025, 1, 5), DateSource.VIDEO_METADATA),
            reader("Europe/Berlin").dateOf(video),
        )
    }
}
