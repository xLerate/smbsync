package com.modernsmbsync.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import com.modernsmbsync.core.AppDispatchers
import com.modernsmbsync.domain.model.MediaKind
import com.modernsmbsync.domain.model.SourceFile
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.coroutines.cancellation.CancellationException

/** The raw recording date of a video, e.g. `20250104T233000.000Z`, or null. */
fun interface VideoDateSource {
    fun dateOf(documentUri: String): String?
}

class RetrieverVideoDateSource(private val context: Context) : VideoDateSource {
    override fun dateOf(documentUri: String): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, documentUri.toUri())
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
        } finally {
            retriever.release()
        }
    }
}

/**
 * EXIF `DateTimeOriginal`/`DateTimeDigitized` for images (wall-clock time), the container date for videos
 * (UTC, converted to [zone]), and otherwise the last-modified time in [zone] (research.md R6, R7).
 */
class AndroidMediaDateReader(
    private val openInput: suspend (String) -> InputStream,
    private val videoDates: VideoDateSource,
    private val dispatchers: AppDispatchers,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : MediaDateReader {
    override suspend fun dateOf(file: SourceFile): FileDate {
        val metadata = when (MediaKind.of(file)) {
            MediaKind.IMAGE -> guarded { exifDate(file) }?.let { FileDate.Known(it, DateSource.EXIF) }
            MediaKind.VIDEO -> guarded { videoDate(file) }?.let { FileDate.Known(it, DateSource.VIDEO_METADATA) }
            MediaKind.OTHER -> null
        }
        return metadata ?: lastModified(file)
    }

    private suspend fun <T> guarded(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun exifDate(file: SourceFile): LocalDate? = withContext(dispatchers.io) {
        openInput(file.documentUri).use { input ->
            val exif = ExifInterface(input)
            sequenceOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED)
                .mapNotNull { exif.getAttribute(it)?.let(::parseExif) }
                .firstOrNull()
        }
    }

    private suspend fun videoDate(file: SourceFile): LocalDate? = withContext(dispatchers.io) {
        val raw = videoDates.dateOf(file.documentUri)?.trim() ?: return@withContext null
        val instant = parseVideo(raw) ?: return@withContext null
        instant.atZone(zone()).toLocalDate().takeIf { it.year >= MIN_YEAR }
    }

    private fun lastModified(file: SourceFile): FileDate {
        if (file.lastModifiedMs <= 0) return FileDate.Unknown
        val date = Instant.ofEpochMilli(file.lastModifiedMs).atZone(zone()).toLocalDate()
        return FileDate.Known(date, DateSource.LAST_MODIFIED)
    }

    companion object {
        private const val MIN_YEAR = 1970
        private val exifFormat = DateTimeFormatter.ofPattern("uuuu:MM:dd")
        private val videoFormat = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss")

        internal fun parseExif(value: String): LocalDate? {
            if (value.length < 10) return null
            return try {
                LocalDate.parse(value.substring(0, 10), exifFormat).takeIf { it.year >= MIN_YEAR }
            } catch (_: DateTimeParseException) {
                null
            }
        }

        /** Accepts `yyyyMMddTHHmmss[.SSS][Z]`; the value is UTC. */
        internal fun parseVideo(value: String): Instant? {
            if (value.length < 15) return null
            return try {
                java.time.LocalDateTime.parse(value.substring(0, 15), videoFormat).toInstant(ZoneOffset.UTC)
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }
}
