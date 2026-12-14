package com.modernsmbsync.domain.pattern

import com.modernsmbsync.data.media.FileDate
import com.modernsmbsync.data.media.MediaDateReader
import com.modernsmbsync.domain.model.SourceFile
import com.modernsmbsync.domain.naming.FileNameSanitizer

/**
 * [folder] is relative to the copy target and already sanitized; [sanitizedSegments] lists each formatted segment
 * the sanitizer changed as (before, after).
 */
data class ResolvedTarget(val folder: String, val date: FileDate, val sanitizedSegments: List<Pair<String, String>>)

/** Resolves the pattern folder for a file from its date (FR-016, FR-020). */
class TargetPathResolver(private val dateReader: MediaDateReader) {
    suspend fun resolve(pattern: PathPattern, file: SourceFile): ResolvedTarget =
        targetFor(pattern, dateReader.dateOf(file))

    suspend fun dateOf(file: SourceFile): FileDate = dateReader.dateOf(file)

    companion object {
        fun targetFor(pattern: PathPattern, date: FileDate): ResolvedTarget {
            val raw = pattern.format((date as? FileDate.Known)?.date)
            val changes = mutableListOf<Pair<String, String>>()
            val segments = raw.map { segment ->
                FileNameSanitizer.sanitize(segment).also { if (it != segment) changes += segment to it }
            }
            return ResolvedTarget(segments.joinToString("/"), date, changes)
        }
    }
}
