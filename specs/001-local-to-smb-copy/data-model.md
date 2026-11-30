# Data Model: Local to SMB File Copy (MVP)

**Feature**: 001-local-to-smb-copy | **Date**: 2026-11-29 | **Plan**: [plan.md](plan.md) | **Research**: [research.md](research.md)

All types are Kotlin. Domain types live in `com.modernsmbsync.domain.model` and are plain
`data class`, `enum class` or `sealed interface` with no Android dependencies. Persistence types
(Room entities, DataStore keys) live in `com.modernsmbsync.data` and are mapped to domain types
at the repository boundary.

## Entity Overview

| Entity | Kind | Persistence | Spec refs |
|--------|------|-------------|-----------|
| `LocalFolder` | data class | DataStore (URI + display path); counts computed | FR-001–003, FR-014 |
| `SmbConnection` | data class | DataStore (non-secret fields) | FR-004–006, FR-012 |
| `SmbCredential` | value holder | DataStore, Keystore-encrypted (R2) | FR-007, FR-008, SC-013 |
| `RemoteFolder` | data class | part of `SmbConnection.remotePath` | FR-010–012 |
| `ConnectionTestResult` | sealed interface | not persisted | FR-006, FR-009, SC-003 |
| `SourceFile` | data class | in memory (per operation) | FR-014, FR-016 |
| `TransferPlan` / `PlannedFile` | data class | in memory | FR-025, FR-036 |
| `FileOutcome` | sealed interface | Room via `OperationLogEntry` | FR-020, FR-023, FR-025 |
| `CopyOperation` | data class + Room row | Room `copy_operations` | FR-027, FR-037 |
| `CopyProgress` | data class | `StateFlow` only | FR-015, FR-031, FR-034 |
| `OperationLogEntry` | data class + Room row | Room `operation_logs` | FR-024, FR-028, FR-029 |
| `LogSeverity` | enum | stored as text | FR-024 |

---

## LocalFolder

```kotlin
data class LocalFolder(
    val treeUri: String,        // SAF tree URI with persisted read permission
    val displayPath: String,    // human-readable, e.g. "Internal storage/DCIM"
)

data class LocalFolderStats(
    val fileCount: Int,         // recursive (FR-003 == FR-014)
    val totalSizeBytes: Long,
)
```

**Validation**:
- `treeUri` is non-blank, has the `content://` scheme, and has a persisted permission in
  `ContentResolver.persistedUriPermissions`.
- If the permission is gone (folder deleted or access revoked), the folder is treated as not
  selected (US1 scenario 5).

**Stats**:
- Computed on demand by `LocalFileRepository.countFiles` (recursive). They are not persisted,
  because they go stale.
- Zero files makes pre-copy validation fail with "No files found…" (edge case).

---

## SmbConnection

```kotlin
data class SmbConnection(
    val host: String,           // hostname or IPv4/IPv6 literal
    val share: String,          // share name, no slashes
    val domain: String,         // optional, "" = none
    val username: String,
    val remotePath: String,     // path inside share, "" = share root, '/'-separated
)
```

**Validation** (`SmbConnectionValidator`, pure function returning
`List<SmbValidationError>`):
- **`host`**: non-blank, and a valid hostname (RFC 1123 labels) or IP literal. No `\\` or
  `smb://` prefix: it is stripped with a hint.
- **`share`**: non-blank, and contains none of `\ / : * ? " < > |`.
- **`username`**: non-blank. Guest access is out of scope for the MVP.
- **`remotePath`**: normalized to `a/b/c` (no leading or trailing separators, no `..` segments).
- **Display path** (US2 scenario 2): `\\host\share\remotePath` with backslashes.

**Persistence**: non-secret fields only, stored as individual DataStore Preferences keys. The
password is never stored in this class.

---

## SmbCredential

```kotlin
class SmbCredential(val password: CharArray) {
    override fun toString(): String = "SmbCredential(****)"
}
```

- It is not a `data class`, so a generated `toString` cannot leak the password (FR-008).
- It is encrypted with the Keystore AES-GCM key `smb_credentials_v1` and stored as a base64 blob
  in DataStore key `smb_password_enc` (R2).
- If decryption fails, the saved credential is treated as absent and the user is prompted to
  re-enter it.
- The `CharArray` is zeroed after it is handed to smbj `AuthenticationContext`.

---

## RemoteFolder

```kotlin
data class RemoteFolder(
    val path: String,           // relative to share root
    val name: String,
)
```

This is the browse result row (FR-010/011). The breadcrumb is derived by splitting `path`. Only
directories are listed, excluding `.`, `..` and hidden or system entries.

---

## ConnectionTestResult

```kotlin
sealed interface ConnectionTestResult {
    data class Success(val dialect: String, val signed: Boolean, val encrypted: Boolean) : ConnectionTestResult
    data class Failure(val reason: SmbErrorType, val message: String) : ConnectionTestResult
}

enum class SmbErrorType {
    NETWORK_UNREACHABLE, AUTHENTICATION_FAILED, SHARE_NOT_FOUND, TIMEOUT,
    ACCESS_DENIED, DISK_FULL, PATH_NOT_FOUND, UNKNOWN,
}
```

**Mapping** (`SmbErrorMapper`):
- `UnknownHostException` / `ConnectException` / `NoRouteToHostException` →
  `NETWORK_UNREACHABLE`.
- A dropped connection (`TransportException` / `SocketException`) → `NETWORK_UNREACHABLE`, unless
  a more specific cause is in the chain. Any failure on a share that smbj has already closed
  (the server dropped the session) is also `NETWORK_UNREACHABLE` (`SmbjSession`).
- `STATUS_LOGON_FAILURE` / `STATUS_ACCOUNT_*` / `STATUS_PASSWORD_*` → `AUTHENTICATION_FAILED`.
- `STATUS_BAD_NETWORK_NAME` → `SHARE_NOT_FOUND`.
- `SocketTimeoutException` / `STATUS_IO_TIMEOUT` / coroutine timeout → `TIMEOUT`.
- `STATUS_ACCESS_DENIED` → `ACCESS_DENIED`.
- `STATUS_DISK_FULL` / `STATUS_QUOTA_EXCEEDED` → `DISK_FULL`.
- `STATUS_OBJECT_PATH_NOT_FOUND` / `STATUS_OBJECT_NAME_NOT_FOUND` → `PATH_NOT_FOUND` (message
  "Remote folder not found"; used by the Copy Now pre-flight, FR-022).
- Anything else → `UNKNOWN`.

`message` is user-facing (SC-010), and must not contain the password (tested).

---

## SourceFile, TransferPlan, PlannedFile

```kotlin
data class SourceFile(
    val documentUri: String,     // SAF document URI
    val relativePath: String,    // original, '/'-separated, e.g. "Photos/2024/pic:1.jpg"
    val sizeBytes: Long,
    val lastModifiedMs: Long = 0, // COLUMN_LAST_MODIFIED; 0 = unknown, server time kept (FR-038)
)

data class PlannedFile(
    val source: SourceFile,
    val remoteRelativePath: String, // sanitized + collision-resolved, e.g. "Photos/2024/pic_1.jpg"
    val renamed: Boolean,           // true -> WARNING "original -> final" logged (FR-036)
    val alreadyExists: Boolean,     // true -> SKIPPED (FR-025)
)

data class TransferPlan(
    val files: List<PlannedFile>,   // deterministic order: depth-first, names sorted
    val partFilesRemoved: Int,      // FR-035
)
```

**How the plan is built**:
- `SourceFile` list: `LocalFileRepository.listFilesRecursive`.
- Sanitization and collision resolution: `FileNameSanitizer` + `CollisionResolver`, applied per
  directory level, so directory names are covered too (R9).
- `alreadyExists`: a case-insensitive lookup of `remoteRelativePath` in the `RemoteScanner`
  index (R7).

**Memory**: the plan holds only paths and sizes. 10,000 files is about 2–3 MB, so SC-002 is met.

---

## FileOutcome

```kotlin
sealed interface FileOutcome {
    data object Copied : FileOutcome
    data object SkippedExists : FileOutcome
    data class Failed(val reason: SmbErrorType, val message: String) : FileOutcome
}
```

**Per-file state machine** (inside `CopyEngine`):

```text
PENDING ──(alreadyExists)──────────────────────────────► SKIPPED_EXISTS
PENDING ─► UPLOADING_PART ─► VERIFYING ─► RENAMING ─────► COPIED
                │  ▲             │            └─(final exists)► SKIPPED_EXISTS
                │  └─(transient error, attempts < 5, backoff)─┘
                ├─(network lost) ─► WAITING_FOR_NETWORK ─► UPLOADING_PART
                ├─(permanent error | attempts exhausted | size mismatch ×5) ─► FAILED
                └─(DISK_FULL) ─► FAILED + operation stops (remaining ► FAILED "insufficient space")
```

**Invariants** (Principle I, SC-006):
- A file is `COPIED` only after the remote size equals `sizeBytes` **and** the rename succeeded.
- On any exit from `UPLOADING_PART` other than success, the `.part` is deleted best-effort.
- Every `SourceFile` ends in exactly one terminal outcome, and that outcome has a log entry.

---

## CopyOperation

```kotlin
data class CopyOperation(
    val id: String,                    // UUID
    val startedAtEpochMs: Long,
    val finishedAtEpochMs: Long?,
    val status: OperationStatus,
    val sourceDisplayPath: String,
    val targetDisplayPath: String,     // \\host\share\path (no credentials)
    val totalFiles: Int,
    val totalBytes: Long,
    val copiedFiles: Int,
    val skippedFiles: Int,
    val failedFiles: Int,
    val bytesTransferred: Long,
)

enum class OperationStatus {
    RUNNING,
    COMPLETED,                // all files copied or skipped
    COMPLETED_WITH_ERRORS,    // ≥1 file failed, not disk full
    STOPPED_DISK_FULL,        // FR-023 exception
    INTERRUPTED,              // process death / reboot (FR-037) or Android FGS time limit (R3)
}
```

**Room entity** `CopyOperationEntity` in table `copy_operations`: same columns, `status` stored as
TEXT, primary key `id`.

**Transitions**:

```text
(new) ─► RUNNING ─► COMPLETED | COMPLETED_WITH_ERRORS | STOPPED_DISK_FULL | INTERRUPTED
RUNNING (found at app start) ─► INTERRUPTED   (InterruptedOperationDetector, R10)
```

The counters are written at the end and every 50 files, so an interrupted row still shows
approximate progress.

**Accounting rule** (SC-006): for terminal states other than `INTERRUPTED`,
`copied + skipped + failed == totalFiles`.

---

## CopyProgress (UI / notification state)

```kotlin
data class CopyProgress(
    val operationId: String,
    val phase: CopyPhase,
    val currentFile: String?,     // remote relative path
    val processedFiles: Int,
    val totalFiles: Int,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,     // moving average, Principle IV
    val etaSeconds: Long?,        // Principle IV; null when unknown (see rules below)
    val retryAttempt: Int,        // 0 when not retrying
) {
    val percent: Int get() = if (totalFiles == 0) 100 else processedFiles * 100 / totalFiles
}

enum class CopyPhase { PREPARING, SCANNING_REMOTE, COPYING, WAITING_FOR_NETWORK, FINISHING, DONE }
```

- Exposed via `CopyStateHolder.progress: StateFlow<CopyProgress?>`. It is `null` when idle.
- `etaSeconds` = `(totalBytes - bytesTransferred) / bytesPerSecond`, rounded up. It is `null`
  when `bytesPerSecond == 0`, in phases other than `COPYING`, and during the first 3 s of
  `COPYING` (no stable average yet).
- Notification updates are throttled to one per 500 ms.

---

## OperationLogEntry

```kotlin
data class OperationLogEntry(
    val id: Long,
    val operationId: String,
    val timestampEpochMs: Long,
    val severity: LogSeverity,
    val action: LogAction,
    val filePath: String?,         // remote relative path; null for operation-level entries
    val message: String,           // user-readable reason (SC-010), never contains credentials
)

enum class LogSeverity { INFO, WARNING, ERROR, CRITICAL }

enum class LogAction {
    OPERATION_STARTED, OPERATION_FINISHED, OPERATION_INTERRUPTED,
    CONNECTED,          // dialect / signing / encryption (Principle II)
    CONNECTION_FAILED,  // session or target scan failed before the first file
    SOURCE_UNREADABLE,  // local folder could not be listed
    PART_FILE_REMOVED,  // FR-035
    RENAMED,            // sanitization / collision (FR-036)
    COPIED, SKIPPED, FAILED, RETRYING, WAITING_FOR_NETWORK, NETWORK_RESTORED,
    DISK_FULL,          // operation stopped (R8)
    TIMESTAMP_NOT_SET,  // server rejected the source modified time; file still copied (FR-038)
}
```

**Room entity** `OperationLogEntity` in table `operation_logs`:
- Foreign key `operation_id` → `copy_operations.id`, `ON DELETE CASCADE`.
- Indexes on `(operation_id, severity)` and `timestamp`.

**Severity usage** (FR-024):

| Severity | Actions |
|----------|---------|
| INFO | COPIED, SKIPPED, PART_FILE_REMOVED, CONNECTED, OPERATION_* (normal) |
| WARNING | RENAMED, OPERATION_INTERRUPTED, RETRYING, TIMESTAMP_NOT_SET |
| ERROR | FAILED (per file), WAITING_FOR_NETWORK, RETRYING (size mismatch) |
| CRITICAL | DISK_FULL, OPERATION_INTERRUPTED (FGS time limit), CONNECTION_FAILED, SOURCE_UNREADABLE |

**Writes**: log entries are written in batches of up to 100 or every 1 s, and flushed at the end.
Each write runs in its own coroutine with `NonCancellable` during finalization, so the final
entries survive cancellation.

**Retention**: the last 20 operations are kept. Older ones are deleted, and their log entries
cascade. This is not set by the spec; it's a bounded default to cap database growth.

---

## Persistence Summary

| Store | Keys / tables | Notes |
|-------|---------------|-------|
| DataStore Preferences `settings` | `local_tree_uri`, `local_display_path`, `smb_host`, `smb_share`, `smb_domain`, `smb_username`, `smb_remote_path` | plain |
| DataStore Preferences `credentials` | `smb_password_enc` | Keystore-encrypted; excluded from backup |
| Room `app.db` v1 | `copy_operations`, `operation_logs` | schema exported to `app/schemas/`; future changes require tested migrations |

**Migration from the current app**:
- The existing Room DB (`operation_logs` without `copy_operations`) and the RxJava DataStore use
  the same file names.
- The app was never released, so DB v1 is redefined and `fallbackToDestructiveMigration` is
  **not** used. Debug installs are cleared once during development.
- This is noted in Complexity Tracking in the plan.
