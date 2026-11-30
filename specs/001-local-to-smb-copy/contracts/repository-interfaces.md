# Contracts: Repositories and Gateways

**Feature**: 001-local-to-smb-copy | **Date**: 2026-11-29 | **Data model**: [../data-model.md](../data-model.md)

These are internal Kotlin interfaces. Each one has:
- one production implementation in `data/`
- one in-memory **fake** in `app/src/test/kotlin/.../fakes/`, used by unit tests (Principle VI:
  fakes over mocks)

Every production implementation also has a **contract test**: one abstract test class run against
both the fake and the real implementation. The real SMB implementation is tested against Samba,
and the Room/DataStore implementations under Robolectric.

General rules:
- All I/O functions are `suspend` and **main-safe**: they switch to the injected
  `AppDispatchers.io`.
- Expected failures are returned as values (`SmbResult`, sealed results). Only programming errors
  throw. `CancellationException` is always rethrown.
- Streams of changing state are `Flow`. One-shot reads are `suspend`.
- No function takes or returns a password inside a `String`, data class or log message (FR-008).

```kotlin
sealed interface SmbResult<out T> {
    data class Ok<T>(val value: T) : SmbResult<T>
    data class Err(val type: SmbErrorType, val message: String) : SmbResult<Nothing>
}
```

---

## SettingsRepository (DataStore)

```kotlin
interface SettingsRepository {
    val localFolder: Flow<LocalFolder?>
    val smbConnection: Flow<SmbConnection?>
    suspend fun saveLocalFolder(folder: LocalFolder)
    suspend fun saveSmbConnection(connection: SmbConnection)
    suspend fun saveRemotePath(path: String)
}
```

Contract:
- `saveX` followed by collecting `X` emits the saved value.
- Values survive a re-created repository instance.

## CredentialRepository (Keystore + DataStore)

```kotlin
interface CredentialRepository {
    suspend fun savePassword(password: CharArray)
    suspend fun loadPassword(): SmbCredential?   // null if absent or undecryptable (R2)
    suspend fun hasPassword(): Boolean
    suspend fun clear()
}
```

Contract:
- Round-trip: the loaded value equals the saved one.
- The stored bytes do not contain the UTF-8 plaintext.
- A corrupted blob or a missing key makes `loadPassword()` return `null` without throwing.
- `toString()` of every returned object is redacted.

## LocalFileRepository (SAF)

```kotlin
interface LocalFileRepository {
    suspend fun takePersistablePermission(treeUri: String): Boolean
    suspend fun hasPermission(treeUri: String): Boolean
    suspend fun stats(treeUri: String): LocalFolderStats                   // recursive (FR-003/014)
    suspend fun listFilesRecursive(treeUri: String): List<SourceFile>     // deterministic order
    suspend fun openInput(documentUri: String): InputStream               // caller closes via use {}
}
```

Contract:
- Recursion covers nested folders.
- The order is deterministic: depth-first, names sorted.
- Empty folders produce `stats.fileCount == 0`.
- The implementation uses `DocumentsContract` child queries directly instead of
  `DocumentFile.listFiles()`, which is slow for 1000+ files.

## SmbGateway (smbj adapter)

```kotlin
interface SmbGateway {
    suspend fun testConnection(connection: SmbConnection, credential: SmbCredential): ConnectionTestResult
    suspend fun open(connection: SmbConnection, credential: SmbCredential): SmbResult<SmbSession>
}

interface SmbSession : Closeable {
    val dialect: String
    val signed: Boolean
    val encrypted: Boolean
    suspend fun listFolders(path: String): SmbResult<List<RemoteFolder>>
    suspend fun listTree(rootPath: String): SmbResult<List<RemoteEntry>>   // recursive files + dirs
    suspend fun ensureDirectories(path: String): SmbResult<Unit>
    suspend fun upload(input: InputStream, remotePath: String, onBytes: (Long) -> Unit): SmbResult<Long>
    suspend fun size(remotePath: String): SmbResult<Long>
    suspend fun setLastModified(remotePath: String, epochMs: Long): SmbResult<Unit>   // last-write time only (FR-038)
    suspend fun rename(fromPath: String, toPath: String): SmbResult<RenameOutcome>   // never overwrites
    suspend fun delete(remotePath: String): SmbResult<Unit>
}

data class RemoteEntry(val path: String, val isDirectory: Boolean, val sizeBytes: Long)
enum class RenameOutcome { RENAMED, TARGET_EXISTS }
```

Contract (verified against Samba in `sambaTest`):
- Only dialects SMB 2.0.2–3.1.1 are offered (SMB1 is not implemented and therefore not tested).
- `testConnection` returns within **10 s** in every case (SC-003), including a black-holed host.
- The error mapping follows [data-model § ConnectionTestResult](../data-model.md#connectiontestresult)
  for wrong password, a missing share and an unreachable host.
- `upload` creates or overwrites the given path and returns the number of bytes written.
- `rename(..)` returns `TARGET_EXISTS` instead of overwriting.
- A last-write time set with `setLastModified` is kept by `rename` (FR-038).
- Against the `encrypted` share, the session reports `encrypted == true`.
- `upload` is cancellable: cancelling the coroutine stops the write within one buffer.

## OperationRepository (Room)

```kotlin
interface OperationRepository {
    suspend fun start(operation: CopyOperation)
    suspend fun updateCounters(operation: CopyOperation)
    suspend fun finish(operation: CopyOperation)
    suspend fun markRunningAsInterrupted(nowEpochMs: Long): List<CopyOperation>   // FR-037
    fun latest(): Flow<CopyOperation?>
    fun recent(limit: Int): Flow<List<CopyOperation>>
    suspend fun pruneKeepingLatest(count: Int)
}
```

## LogRepository (Room)

```kotlin
interface LogRepository {
    suspend fun append(entries: List<OperationLogEntry>)
    fun entries(operationId: String, severities: Set<LogSeverity>): Flow<List<OperationLogEntry>>  // FR-029 filter
    suspend fun export(operationId: String, output: OutputStream)                                   // R14
}
```

Contract:
- Filtering returns only the requested severities, sorted by timestamp ascending.
- Export writes one line per entry in this format:
  `2026-11-29T10:15:02Z INFO COPIED Photos/a.jpg - Copied (2.1 MB)`.

## NetworkMonitor

```kotlin
interface NetworkMonitor {
    val isOnline: Flow<Boolean>    // distinctUntilChanged, backed by registerDefaultNetworkCallback
}
```

## Clock and dispatchers (test seams)

```kotlin
interface Clock { fun nowEpochMs(): Long }

data class AppDispatchers(val main: CoroutineDispatcher, val io: CoroutineDispatcher, val default: CoroutineDispatcher)
```
