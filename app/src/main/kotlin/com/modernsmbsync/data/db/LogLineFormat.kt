package com.modernsmbsync.data.db

import com.modernsmbsync.domain.model.OperationLogEntry
import java.time.Instant
import java.time.temporal.ChronoUnit

/** `2026-11-29T10:15:02Z INFO COPIED Photos/a.jpg - Copied (2.1 MB)` (research.md R14). */
fun OperationLogEntry.toExportLine(): String {
    val time = Instant.ofEpochMilli(timestampEpochMs).truncatedTo(ChronoUnit.SECONDS)
    return "$time ${severity.name} ${action.name} ${filePath ?: "-"} - $message"
}
