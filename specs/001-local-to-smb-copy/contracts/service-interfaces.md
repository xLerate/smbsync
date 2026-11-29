# Contracts: Copy Engine and Foreground Service

**Feature**: 001-local-to-smb-copy | **Date**: 2026-11-29 | **Research**: [../research.md](../research.md) R3–R10

## CopyEngine (pure domain logic, JVM-testable)

```kotlin
class CopyEngine(
    private val localFiles: LocalFileRepository,
    private val smb: SmbGateway,
    private val operations: OperationRepository,
    private val logger: OperationLogger,          // batches into LogRepository
    private val network: NetworkMonitor,
    private val retryPolicy: RetryPolicy,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
) {
    suspend fun run(request: CopyRequest, onProgress: (CopyProgress) -> Unit): CopyOperation
}

data class CopyRequest(
    val operationId: String,
    val localFolder: LocalFolder,
    val connection: SmbConnection,
    val credential: SmbCredential,
)
```

**Behavior contract** (each bullet has at least one unit test against fakes; the IDs in brackets
are the spec references):

1. **Start**: creates the `copy_operations` row with `RUNNING` and logs `OPERATION_STARTED`.
2. **Connect**: opens the session and logs `CONNECTED` with the dialect, signing and encryption
   state. If authentication or the share fails here, the operation fails fast as a whole with
   CRITICAL and `COMPLETED_WITH_ERRORS`, and every file is failed with the reason without being
   attempted. The Home pre-flight (ui-contracts) makes this rare: it happens only if the server
   changes between pre-flight and start. [FR-022, FR-023, edge case "credentials expire"]
3. **Scan**: `listTree(target)` deletes every `*.smbsync.part` (one INFO each) and builds a
   case-insensitive existing-path index. [FR-035, R7]
4. **Plan**: sanitizes names and resolves collisions per directory, logging WARNING `RENAMED`
   for each changed name. Planned files that already exist are marked for skipping.
   [FR-036, FR-025]
5. **Transfer**: processes the files sequentially. For each file:
   - `ensureDirectories`
   - `upload(... .smbsync.part)`
   - `size` == source size
   - `rename`
   - then logs `COPIED` (INFO)

   The size check happens before the file is marked complete. [FR-016, FR-020, SC-012]
6. **Transient errors**: retried per `RetryPolicy`, at most 5 attempts per file, backoff capped at
   30 s. Each retry is logged WARNING `RETRYING`. When attempts are exhausted the file becomes
   `FAILED` (ERROR) and the engine continues. [FR-026, SC-007]
7. **Network loss**: phase `WAITING_FOR_NETWORK`, logged ERROR once per outage. The engine waits
   for `isOnline == true` or the next backoff tick, then reconnects and resumes the same file.
   Waiting does not consume file attempts. [FR-031, SC-008]
8. **Permanent per-file errors** (access denied, invalid name, auth expiry mid-run, remote path
   not found, e.g. the target folder was deleted mid-run → `PATH_NOT_FOUND`, not transient): `FAILED`
   (ERROR), and the engine continues. [FR-023, edge case "credentials expire"]
9. **Disk full**: deletes the current `.part`, logs CRITICAL, marks the current and all remaining
   files `FAILED` "insufficient space", and ends with `STOPPED_DISK_FULL`. [FR-023, R8]
10. **Cancellation** (service `onTimeout` or `onDestroy`):
    - deletes the current `.part` best-effort
    - logs CRITICAL "Android time limit reached" or WARNING "interrupted"
    - ends with `INTERRUPTED`

    Finalization runs in `withContext(NonCancellable)`.
11. **Finish**: the counters satisfy `copied + skipped + failed == total`. Status is `COMPLETED`
    or `COMPLETED_WITH_ERRORS`, and `OPERATION_FINISHED` is logged. [FR-027, SC-006]
12. **Progress**: `onProgress` is called at most every 250 ms, plus at every phase change and at
    the end. [FR-015]
13. **Redaction**: no log message, progress value or exception message produced by the engine
    contains the password. A canary test covers this. [FR-008]
14. **Memory**: the engine keeps only the plan (paths and sizes) and one 1 MiB buffer. A
    1000-file and a 10,000-file fake run complete without growth beyond the plan. [SC-002]

## RetryPolicy

```kotlin
class RetryPolicy(
    val maxAttemptsPerFile: Int = 5,
    val initialDelayMs: Long = 1_000,
    val maxDelayMs: Long = 30_000,
    val jitterRatio: Double = 0.2,
    private val random: Random,
) {
    fun delayForAttempt(attempt: Int): Long   // attempt 1-based; result ≤ maxDelayMs
    fun isTransient(type: SmbErrorType, cause: Throwable?): Boolean
}
```

## CopyStateHolder (process singleton)

```kotlin
class CopyStateHolder {
    val progress: StateFlow<CopyProgress?>
    val isRunning: StateFlow<Boolean>
    val lastResult: StateFlow<CopyOperation?>
}
```

It is the only bridge between `CopyService` and the UI. There is no service binding.

## InterruptedOperationDetector

```kotlin
class InterruptedOperationDetector(private val operations: OperationRepository, private val logger: OperationLogger, private val clock: Clock) {
    suspend fun run(): List<CopyOperation>   // called from Application.onCreate on an app-scoped coroutine
}
```

It marks every `RUNNING` row `INTERRUPTED` and logs WARNING `OPERATION_INTERRUPTED`. It does not
start any copy. [FR-037]

## CopyService (Android foreground service)

| Aspect | Contract |
|--------|----------|
| Start | `CopyService.start(context, operationId)`, called only from the UI after confirmation (FR-014a) |
| Manifest | `android:foregroundServiceType="dataSync"`, `exported="false"`; permissions per FR-033 |
| Promotion | `ServiceCompat.startForeground(this, id, notification, FOREGROUND_SERVICE_TYPE_DATA_SYNC)` inside `onStartCommand` |
| Return | `START_NOT_STICKY`; no auto-restart, because auto-resume is out of scope |
| Wake lock | `PARTIAL_WAKE_LOCK` tag `ModernSmbSync:copy`, held only while `CopyEngine.run` is active and released in `finally` (FR-019) |
| Timeout | `onTimeout(startId, fgsType)` cancels the engine, which finalizes as `INTERRUPTED`, then `stopSelf` (API 35+) |
| Single run | A second start while running is ignored. The UI disables "Copy Now" while `isRunning` |
| Stop | Calls `stopForeground(STOP_FOREGROUND_DETACH)` and posts the completion notification with the summary |

## CopyNotifications

| Notification | Content | Channel |
|--------------|---------|---------|
| Progress (ongoing) | "Copying 37/120 · Photos/2024/a.jpg · 42%", determinate bar; "Waiting for network…" while waiting; "Retrying (2/5)…" | `copy_progress` (LOW importance, no sound) |
| Completion: success (`COMPLETED`) | "Copy complete: copied 118, skipped 2 · 1.2 GB · 4 min", tap opens the summary | `copy_result` (DEFAULT) |
| Completion: partial (`COMPLETED_WITH_ERRORS`, `copied > 0`) | "Copied 110, skipped 8, failed 2 · 1.2 GB · 4 min", warning icon, tap opens the summary | `copy_result` |
| Completion: failure (`STOPPED_DISK_FULL`, or `COMPLETED_WITH_ERRORS` with `copied == 0`) | "Copy failed: server disk full" / "Copy failed: 120 files failed", error icon, tap opens the summary | `copy_result` |
| Interrupted | "Copy was interrupted. Tap to review." | `copy_result` |

Notifications are built with `NotificationCompat`, and channels are created on API 26+. If
`POST_NOTIFICATIONS` is denied (API 33+), notifications are skipped silently, but the FGS still
runs. Notification text never includes credentials.
Tapping a notification opens `MainActivity` with the route (`summary/{operationId}` or
`copy_progress`) in the extra `CopyNotifications.EXTRA_ROUTE`. Progress updates are throttled to one
per 500 ms; the newest skipped update is posted when the window ends.
