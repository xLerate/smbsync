package com.modernsmbsync.data.db

import com.modernsmbsync.data.db.OperationRepositoryContract.Companion.operation
import com.modernsmbsync.domain.model.LogAction
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationLogEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.Instant

/** contracts/repository-interfaces.md › LogRepository; run against Room and the fake. */
abstract class LogRepositoryContract {
    /** Log rows need their operation to exist (Room foreign key). */
    abstract val operations: OperationRepository
    abstract val logs: LogRepository

    private val t0 = Instant.parse("2026-11-29T10:15:02Z").toEpochMilli()

    private fun entry(op: String, at: Long, severity: LogSeverity, action: LogAction, path: String?, message: String) =
        OperationLogEntry(0, op, at, severity, action, path, message)

    @Test
    fun entriesAreFilteredBySeverityAndNewestFirst() = runTest {
        operations.start(operation("op1", startedAt = 1))
        operations.start(operation("op2", startedAt = 2))
        logs.append(
            listOf(
                entry("op1", t0 + 300, LogSeverity.ERROR, LogAction.FAILED, "c", "Access denied"),
                entry("op1", t0 + 100, LogSeverity.INFO, LogAction.COPIED, "a", "Copied"),
                entry(
                    "op1",
                    t0 + 200,
                    LogSeverity.CRITICAL,
                    LogAction.OPERATION_FINISHED,
                    null,
                    "Remote share is full",
                ),
                entry("op2", t0 + 50, LogSeverity.ERROR, LogAction.FAILED, "x", "Access denied"),
            ),
        )
        logs.append(listOf(entry("op1", t0 + 150, LogSeverity.WARNING, LogAction.RENAMED, "b", "b? → b_")))

        val errors = logs.entries("op1", setOf(LogSeverity.ERROR, LogSeverity.CRITICAL)).first()
        assertEquals(listOf(t0 + 300, t0 + 200), errors.map { it.timestampEpochMs })
        assertEquals(listOf(LogAction.FAILED, LogAction.OPERATION_FINISHED), errors.map { it.action })
        assertEquals(
            listOf("c", null, "b", "a"),
            logs.entries("op1", LogSeverity.entries.toSet()).first().map { it.filePath },
        )
        assertEquals(emptyList<OperationLogEntry>(), logs.entries("op1", emptySet()).first())
    }

    @Test
    fun entriesWithTheSameTimestampShowTheLaterOneFirst() = runTest {
        operations.start(operation("op1", startedAt = 1))
        logs.append(
            listOf(
                entry("op1", t0, LogSeverity.INFO, LogAction.COPIED, "first", "Copied"),
                entry("op1", t0, LogSeverity.INFO, LogAction.COPIED, "second", "Copied"),
            ),
        )

        assertEquals(
            listOf("second", "first"),
            logs.entries("op1", setOf(LogSeverity.INFO)).first().map {
                it.filePath
            },
        )
    }

    @Test
    fun exportWritesOneLinePerEntry() = runTest {
        operations.start(operation("op1", startedAt = 1))
        logs.append(
            listOf(
                entry("op1", t0 + 1_000, LogSeverity.WARNING, LogAction.OPERATION_INTERRUPTED, null, "Interrupted"),
                entry("op1", t0 + 456, LogSeverity.INFO, LogAction.COPIED, "Photos/a.jpg", "Copied (2.1 MB)"),
            ),
        )
        val out = ByteArrayOutputStream()

        logs.export("op1", out)

        assertEquals(
            "2026-11-29T10:15:02Z INFO COPIED Photos/a.jpg - Copied (2.1 MB)\n" +
                "2026-11-29T10:15:03Z WARNING OPERATION_INTERRUPTED - - Interrupted\n",
            out.toString(Charsets.UTF_8.name()),
        )
    }
}
