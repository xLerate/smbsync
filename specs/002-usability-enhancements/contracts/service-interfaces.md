# Contracts: Services and Repositories

**Feature**: 002-usability-enhancements | **Date**: 2026-12-14

Signatures are normative; names of private helpers are not. All suspend functions run their I/O
on the injected `AppDispatchers.io`. Types are defined in [data-model.md](../data-model.md).

## ServerDiscovery (new, `data/discovery`)

```kotlin
interface ServerDiscovery {
    /** Emits the growing, de-duplicated list; completes after [timeoutMs] or on cancellation. */
    fun discover(timeoutMs: Long = 10_000): Flow<DiscoveryUpdate>
}

sealed interface DiscoveryUpdate {
    data class Servers(val servers: List<DiscoveredServer>) : DiscoveryUpdate
    data class Unavailable(val reason: DiscoveryUnavailableReason) : DiscoveryUpdate
}
```

- Emits `Unavailable(NO_LOCAL_NETWORK)` and completes when the active network has neither Wi-Fi
  nor Ethernet transport.
- Never sends credentials; never opens a TCP connection (FR-006).
- Cancelling the collector stops `NsdManager` discovery, closes sockets and releases the
  multicast lock (structured concurrency, `awaitClose`).
- `CompositeServerDiscovery(sources: List<DiscoverySource>)` merges by `address`; each source is a
  `Flow<DiscoveredServer>`; a failing source is ignored if another one works, otherwise
  `Unavailable(FAILED)`.
- `WsDiscoveryProbe` sends one SOAP `Probe` (random `MessageID`, type `wsdp:Device`) twice, 1 s
  apart; replies > 64 KB or without a valid IPv4 in `XAddrs` are dropped. XML is parsed with
  external entities disabled.

## SmbGateway (changed)

```kotlin
suspend fun listShares(
    host: String,
    domain: String,
    username: String,
    credential: SmbCredential,
): SmbResult<List<ShareInfo>>
```

- Opens an SMB2/3 session (same port override, timeouts and dialect rules as `testConnection`),
  connects `IPC$`, calls `SrvsvcClient.netShareEnum()`, closes everything with `use {}`.
- Filters: disk shares only, no `$` suffix; sorted case-insensitively.
- Errors: existing `SmbErrorType` mapping; `ACCESS_DENIED` on `IPC$`/`srvsvc` → `ACCESS_DENIED`
  (UI shows the listing-specific message, research R4). Overall cap 10 s → `TIMEOUT`.

### SrvsvcClient (new, internal)

```kotlin
internal class SrvsvcClient(private val pipe: NamedPipeTransport) {
    fun netShareEnum(serverName: String): List<RawShare>  // level 1
}
internal interface NamedPipeTransport { fun transact(request: ByteArray): ByteArray }
```

- Encoding/decoding is pure Kotlin and tested with byte fixtures (bind, bind_ack, bind_nak,
  request, response, fault, fragmented response).
- Rejects malformed responses (bad lengths, counts > 10,000, strings > 256 chars) with
  `SmbErrorType.UNKNOWN`, never crashes.

## MediaDateReader (new, `data/media`)

```kotlin
interface MediaDateReader {
    /** Never throws; unreadable metadata → falls back per research R6. */
    suspend fun dateOf(file: SourceFile): FileDate
}
```

`SourceFile` gains `mimeType: String?` (from `DocumentsContract.Document.COLUMN_MIME_TYPE`,
already queried by `SafLocalFileRepository`).

## TargetPathResolver (new, `domain/pattern`)

```kotlin
class TargetPathResolver(private val dateReader: MediaDateReader) {
    suspend fun resolve(pattern: PathPattern, file: SourceFile): ResolvedTarget
}
```

Pure apart from `dateReader`; formatting and sanitizing per data-model.md.

## TransferPlanner (changed)

```kotlin
fun plan(operationId: String, files: List<SourceFile>, index: RemoteIndex): TransferPlan          // unchanged (mirror)
fun planWithPattern(operationId: String, files: List<Pair<SourceFile, ResolvedTarget>>, index: RemoteIndex): TransferPlan
```

`planWithPattern` implements research R9 (flatten; name + size skip; `_N` rename; logs
`RENAMED`/`DATE_FALLBACK`). Deterministic: files are processed in sorted original-path order.

## CopyEngine (changed)

- Reads `pathPattern` from settings at start. If `hasVariables`, resolves targets (preparing
  phase, progress text "Reading photo dates…"), then calls `planWithPattern`; otherwise the
  001 path. A pattern without variables prefixes the mirrored paths.
- Before the first upload into a resolved folder: `ensureDirectories(folder)`; logs
  `FOLDER_CREATED` when the folder was not in the index.
- All other behavior (part files, retries, size check, timestamps, network wait) unchanged
  (FR-023).

## SettingsRepository (changed)

```kotlin
val pathPattern: Flow<String>
suspend fun savePathPattern(pattern: String)            // caller validates
suspend fun saveSmbConnection(connection: SmbConnection) // persists remoteFolderSelected
suspend fun saveRemotePath(path: String)                 // also sets remoteFolderSelected = true
```
