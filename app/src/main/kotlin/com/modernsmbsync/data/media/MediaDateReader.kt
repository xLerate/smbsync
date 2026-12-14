package com.modernsmbsync.data.media

import com.modernsmbsync.domain.model.SourceFile
import java.time.LocalDate

enum class DateSource { EXIF, VIDEO_METADATA, LAST_MODIFIED }

sealed interface FileDate {
    data class Known(val date: LocalDate, val source: DateSource) : FileDate

    data object Unknown : FileDate
}

/** Determines the date that sorts a file into a pattern folder (research.md R6, FR-020, FR-021). */
interface MediaDateReader {
    /** Never throws except for cancellation. */
    suspend fun dateOf(file: SourceFile): FileDate
}
