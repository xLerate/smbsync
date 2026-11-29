# Research: Local to SMB File Copy (MVP)

**Feature**: 001-local-to-smb-copy | **Date**: 2026-11-29 | **Plan**: [plan.md](plan.md)

This document resolves every technical unknown for the Kotlin re-plan under constitution v2.0.0.
Each section records **Decision**, **Rationale**, and **Alternatives considered**. Versions were
checked against Maven Central / Google Maven on 2026-11-29.

---

## R1. SMB client library

**Decision**: `com.hierynomus:smbj:0.15.0`. Allowed dialects: SMB 2.0.2, 2.1, 3.0, 3.0.2 and
3.1.1. Encryption is requested whenever the server supports it, and signing is on whenever the
server requires it. The client uses `BCSecurityProvider` (Bouncy Castle lightweight API) and does
not register a JCA provider.

**Rationale**:
- smbj contains no SMB1 code at all, which is the strictest fit for Principle II.
- It supports SMB 3.1.1, including AES-CCM/GCM encryption, pre-auth integrity and signing.
- It is Apache 2.0 licensed, the preferred license in the constitution.
- It is actively developed (last release Aug 2026) and is used by Android file managers.
- It is compiled to Java 8 bytecode (verified: class version 52), so D8 and desugaring handle it
  down to API 24.
- Its runtime dependencies are small: `slf4j-api`, `bcprov-jdk18on`, `mbassador`, `asn-one`.
- The API gives direct access to what the spec needs:
  - `DiskShare.openFile(...)` with explicit create dispositions.
  - `File.rename(newName, replaceIfExists = false)` for the atomic `.part` → final rename.
  - `getFileInformation()` for the size check.
  - `SMBApiException.status` (NTSTATUS), which maps precisely to FR-009 error types and to
    disk-full detection.

**Configuration** (`SmbConfig`):
- **Dialects**: `SMB_3_1_1, SMB_3_0_2, SMB_3_0, SMB_2_1, SMB_2_0_2`.
- **Encryption**: `withEncryptData(true)`, meaning encrypt when the server negotiates
  SMB3 encryption. Behavior against `smb encrypt = off/desired/required` is verified in the
  Samba test matrix (R11).
- **Signing**: `withSigningRequired(false)`. The client still signs when the server requires
  it, and SMB 3.1.1 always uses pre-auth integrity.
- **Timeouts**:
  - Connect: 5 s.
  - Socket read: 15 s.
  - Per-request: 30 s.
  - Test Connection is additionally wrapped in a 10 s coroutine `withTimeout` (SC-003).
- **Buffers**: read/write buffer 1 MiB. The transfer loop streams with a 1 MiB buffer and never
  loads whole files into memory (SC-002).
- **Logging**: after `authenticate` and `connectShare`, the negotiated dialect, signing state and
  encryption state are logged at INFO (Principle II). Credentials are never logged (FR-008).

**Android notes**:
- R8 keep rules are needed for `com.hierynomus.**`, `net.engio.mbassy.**` (reflection-based event
  bus) and the Bouncy Castle classes smbj uses.
- `slf4j-api` without a binding is a no-op, which is acceptable. The app's own Room log is the
  user-facing log.
- Smoke-test the client on an API 24 emulator (instrumented test, R11).

**Alternatives considered**:
- `org.codelibs:jcifs:3.0.4`: active successor of jcifs-ng with full SMB3 support. Rejected:
  - LGPL.
  - Still contains SMB1 code that would have to be configured away.
  - Requires Java 17 APIs.
  - Contains Kerberos/servlet parts that are unusable on Android.
- `eu.agno3.jcifs:jcifs-ng:2.1.10` (current): unmaintained, and SMB3 is experimental. Rejected.
- User decision 2026-11-29: smbj.

**Follow-up**: the constitution Technical Context line "currently jcifs-ng" needs a PATCH update
to "currently smbj".

---

## R2. Credential storage (FR-007, FR-008, SC-013)

**Decision**: Encrypt the password with an Android Keystore AES-256-GCM key (alias
`smb_credentials_v1`, `KeyGenParameterSpec`, no user-authentication requirement). Store
`base64(iv || ciphertext)` in Preferences DataStore. Exclude the DataStore credential file from
cloud backup and device transfer via `dataExtractionRules` (API 31+) and `fullBackupContent`
(API 24–30).

**Rationale**:
- Constitution requirements:
  - Keystore-backed encryption.
  - DataStore rather than SharedPreferences.
  - Minimal third-party dependencies.
- The Keystore AES-GCM APIs exist since API 23, so no library is needed. `KeystoreManager`
  already follows this pattern and gets migrated.
- `androidx.security:security-crypto` (EncryptedSharedPreferences) is deprecated and is backed by
  SharedPreferences.
- Keystore keys are not backed up. A restored ciphertext would therefore be undecryptable, which
  is why the file is excluded from backup.
- If decryption fails (`KeyPermanentlyInvalidatedException`, `AEADBadTagException`, missing key),
  the saved password is treated as absent and the user is asked to re-enter it. Nothing crashes
  and nothing is logged beyond "credential unavailable".

**Alternatives considered**:
- Tink `tink-android:1.24.0` with `AndroidKeysetManager`: rejected because it adds a dependency
  and its keyset is stored in SharedPreferences.
- EncryptedSharedPreferences: deprecated.
- Plain DataStore: violates FR-007.

---

## R3. Background execution model (FR-017–FR-019, FR-021, FR-034, SC-004/005/014)

**Decision**: A user-started foreground service `CopyService` with
`foregroundServiceType="dataSync"`. It is started from the visible UI via
`ContextCompat.startForegroundService` and promotes itself via `ServiceCompat.startForeground(...,
FOREGROUND_SERVICE_TYPE_DATA_SYNC)` within 5 s.

The service:
- Holds a `PARTIAL_WAKE_LOCK` only while the copy engine runs. It is acquired with a safety
  timeout of 6 h and always released in `finally`.
- Implements `onTimeout(startId, fgsType)` (API 35+ data-sync limit of 6 h per 24 h): it cancels
  the engine and finalizes the operation as `INTERRUPTED` with reason "Android time limit
  reached". The CRITICAL log entry says the user can restart, and already copied files will be
  skipped.
- Is never started from the background, so the API 31+ background-start restrictions don't apply.

WorkManager is **not** used for this feature. The copy is user-initiated and immediate, not
deferrable. WorkManager stays reserved for future scheduled sync (spec 004+).

**Rationale**:
- The constitution says long-running transfers use a foreground service with the correct type.
- `dataSync` is the correct type for a network file transfer.
- User-initiated data transfer jobs (API 34+) are unavailable at minSdk 24.

**Permissions** (FR-033):
- Manifest: `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` (currently missing), `POST_NOTIFICATIONS`.
- Runtime request for `POST_NOTIFICATIONS` on API 33+, made in context before the first copy.
- If notifications are denied, the copy still runs. The app shows in-app progress and a one-time
  explanation, and the foreground service still appears in the system Task Manager.

**Alternatives considered**:
- WorkManager `setForeground` long-running worker: adds indirection with no benefit for an
  immediate one-shot job, and is still subject to the same FGS rules.
- JobScheduler UIDT: API 34+ only.
- Battery-optimization exemption: excluded by FR-033.
- Wi-Fi lock: not in MVP. Revisit only if device tests show Wi-Fi dropping under a partial wake
  lock.

---

## R4. Concurrency model

**Decision**: Kotlin coroutines with structured concurrency:
- `CopyService` owns a `CoroutineScope(SupervisorJob() + dispatchers.io)` that is cancelled in
  `onDestroy`.
- Files are transferred **sequentially**, one at a time, over one SMB session.
- Blocking smbj and `ContentResolver` streams run inside `runInterruptible(dispatchers.io)` so
  cancellation interrupts I/O.
- Progress is exposed as `StateFlow<CopyProgress>`. Notification updates are throttled to one per
  500 ms. The UI collects with `collectAsStateWithLifecycle`.
- `AppDispatchers` (main/io/default) is injected everywhere, and tests use
  `StandardTestDispatcher`.

**Rationale**:
- Sequential transfer is the simplest way to get deterministic logs and ordering.
- LAN SMB throughput is bounded by the link, not by parallelism.
- Parallel transfers are a possible future optimization; no speculative features (Principle V).

**Alternatives considered**:
- Parallel file transfers: more complex, harder to make deterministic, little gain on one link.
- RxJava / `CompletableFuture` / executors: forbidden by the constitution.

---

## R5. Retry and network loss (FR-026, FR-031, SC-008)

**Decision**: `RetryPolicy`:
- Exponential backoff 1 s → 2 s → 4 s → 8 s → 16 s → 30 s, **capped at 30 s**, with ±20%
  jitter.
- At most 5 attempts per file for transient errors (timeout, connection reset), after which the
  file is marked FAILED with ERROR severity.

`NetworkMonitor` (a `ConnectivityManager.registerDefaultNetworkCallback` wrapper, as a
`Flow<Boolean>`):
- When the network is lost, the engine enters `WAITING_FOR_NETWORK`.
- In that state it does **not** consume file attempts. The notification shows "Waiting for
  network…".
- It waits on `merge(networkAvailable, backoffTimer)`, whichever comes first, then reconnects the
  SMB session and retries the current file.
- Network waiting is unbounded within the FGS lifetime. The 6 h timeout (R3) is the hard bound.

Error classification:
- Transient: `SocketTimeoutException`, `ConnectException`, `TransportException`, NTSTATUS
  `STATUS_CONNECTION_*` / `STATUS_NETWORK_*`, `STATUS_IO_TIMEOUT`.
- Fatal for the file: access denied, object-name invalid, path not found (`PATH_NOT_FOUND`),
  authentication failure mid-run.
- Fatal for the operation: disk full, see R8.

**Rationale**:
- The cap of 30 s plus the immediate trigger on connectivity callback guarantees resume within
  30 s of restoration (SC-008). The old plan's 60 s cap could not meet SC-008.
- Bounded per-file retries satisfy Principle II.

**Alternatives considered**:
- A fixed polling interval: wastes battery.
- Unbounded per-file retries: can stall forever on a permanent error.

---

## R6. Atomic upload via temporary name (FR-020, FR-035, SC-006, SC-012)

**Decision**: For each file:
1. Open `<finalName>.smbsync.part` with `FILE_OVERWRITE_IF`, so a stale `.part` is replaced.
2. Stream the content.
3. Flush and close.
4. Query `EndOfFile` and compare it with the source size from SAF.
5. If equal, `rename(finalName, replaceIfExists = false)` and mark the file COMPLETED.
6. If the sizes differ, delete the `.part`, log ERROR "size mismatch", and retry per R5.
7. If the rename fails because the final name exists (concurrent writer), delete the `.part` and
   mark the file SKIPPED with INFO "already exists".
8. On cancellation or exception, delete the `.part` best-effort. Anything left behind is handled
   by FR-035.

**FR-035 cleanup**: the pre-copy remote scan (R7) walks the target folder tree once. It deletes
every `*.smbsync.part`, logging INFO per deletion, and builds the existing-file index.

The `.smbsync.part` suffix is reserved: source files that already end in `.smbsync.part` are
logged WARNING and copied with an extra `_` (`x.smbsync.part_`). This keeps cleanup from deleting
user data.

**Rationale**:
- SMB2 rename within the same share is atomic on the server.
- Size equality is the constitution's minimum completeness check (Principle I).

**Alternatives considered**:
- Write in place, then delete on failure: leaves a truncated file under the final name if the
  process is killed. Violates SC-006.
- Checksums: SMB has no server-side hash, and reading the file back doubles the traffic.
  Deferred.

---

## R7. Skip detection and remote index (FR-025, FR-032)

**Decision**: Before transferring, `RemoteScanner` lists the target tree recursively:
- It builds a `Set<String>` of existing relative paths, compared case-insensitively because
  Windows/Samba shares are usually case-insensitive.
- It removes `.part` files during the same walk (R6).
- A source file is SKIPPED (INFO "already exists") if its **final** (sanitized and
  collision-resolved) relative path is in the set.
- Within a run, completed paths are added to the set, which covers FR-032.

Name-only comparison is allowed by constitution v2.0.0. The `.part` mechanism ensures that an
existing final name is never a partial file.

**Alternatives considered**:
- A per-file `exists()` round trip: N extra requests.
- Size/mtime comparison: out of scope; change detection is a future spec.

---

## R8. Disk full (FR-023, SC-007)

**Decision**: NTSTATUS `STATUS_DISK_FULL` (0xC000007F) or `STATUS_QUOTA_EXCEEDED` (0xC0000044) on
create or write is **operation-fatal**:
- Delete the current `.part`.
- Log CRITICAL "Remote share is full".
- Mark the current file and all remaining PENDING files FAILED with reason "insufficient space".
- Finish with status `STOPPED_DISK_FULL`.

The summary shows partial success.

**Rationale**: This is the clarification answer from 2026-11-29. Quota exceeded has the same
user meaning ("no space for you").

---

## R9. Filename sanitization and collisions (FR-036)

**Decision**: `FileNameSanitizer`, a pure Kotlin function:
- Replace `\ / : * ? " < > |` and control characters (0x00–0x1F) with `_`.
- Trim trailing dots and spaces.
- Prefix Windows reserved base names (`CON`, `PRN`, `AUX`, `NUL`, `COM1–9`, `LPT1–9`) with `_`.
- Truncate a component to 255 UTF-16 code units while keeping the extension.

`CollisionResolver`:
- Within each source directory, process entries in **deterministic order** (sorted by original
  name, `String.compareTo`).
- The first claimant keeps the sanitized name. Later ones get `_1`, `_2`, … before the extension,
  skipping any suffix already claimed in that directory (case-insensitive).
- Log WARNING "original → final".
- Applied to directory names too.

**Rationale**:
- The deterministic ordering makes repeated runs map each source file to the same final name.
  That keeps FR-025 skip semantics correct across runs.
- This is the clarification answer.

---

## R10. Interrupted-operation detection (FR-037)

**Decision**:
- Persist one `copy_operations` Room row per operation. It is set to `RUNNING` at start and to a
  terminal status at the end.
- `CopyStateHolder` is an in-process singleton that knows whether an engine is active.
- On `Application.onCreate` → `InterruptedOperationDetector.run()`, any `RUNNING` row is stale,
  because a new process cannot have an active engine.
- Stale rows are updated to `INTERRUPTED` and get a WARNING log entry. The home screen shows
  "Last copy was interrupted" with a link to its log.
- No auto-resume. Auto-resume is a separate future story.

**Alternatives considered**:
- Heartbeat timestamps: unnecessary given the process-lifetime argument.
- WorkManager unique work for recovery: that is auto-resume, which is out of scope.

---

## R11. Test strategy and tooling (Principle VI)

**Decision**:

| Layer | Tooling | Location |
|-------|---------|----------|
| Pure logic: sanitizer, collision resolver, retry policy, error mapper, engine with fakes, ViewModels, repositories with fakes | JUnit 4.13.2, kotlinx-coroutines-test 1.11.0, Turbine 1.2.1, MockK 1.14.12 (only where a fake is impractical) | `app/src/test/kotlin` |
| Android APIs on the JVM: DataStore, Room DAO (in-memory), Keystore crypto wrapper behind an interface | Robolectric 4.18.1 (run at SDK 24 and the highest SDK Robolectric supports) | `app/src/test/kotlin` |
| Compose screens | Compose UI test (`createComposeRule`) under Robolectric for fast runs; the same tests run as instrumented tests in CI | `app/src/test/kotlin` (+ `androidTest` for device) |
| smbj adapter against a real SMB server | JVM tests with Testcontainers 2.0.5 + a Samba image built from `testing/samba/Dockerfile` (Alpine + samba, `server min protocol = SMB2_02`) | `app/src/test/kotlin/.../integration`, `@Category(SambaIntegration)` and its own Gradle task `sambaTest` |
| SAF picker, foreground service, notification, real Keystore, API 24 smbj smoke test | AndroidX Test + UiAutomator on emulators API 24 and API 36 | `app/src/androidTest/kotlin` |

Samba shares used by the integration tests:
- `public`: normal read/write share.
- `encrypted`: `smb encrypt = required`.
- `tiny`: backed by a 1 MiB tmpfs so the disk-full path is exercised.
- `readonly`: exercises access-denied.

Plus one user with a known password and one wrong password.

**Rationale**:
- The constitution testing stack applies.
- JUnit 4 because Robolectric and the Compose test rules are JUnit 4 based. This avoids the
  JUnit 5 Android plugin.
- smbj runs on the JVM, so the real-protocol tests need no emulator.
- Docker 29 is available locally.
- Instrumented tests reach the host Samba via `10.0.2.2` on a non-privileged port. The SMB port is
  injected through `SmbEndpointConfig`, which defaults to 445; there is no UI for it (no spec
  change).
- **Coverage**: Kover. Gate: >80% line coverage on `domain/` and `data/smb/`.
- **Formatting and lint**: Spotless 8.12 + ktlint 1.8 (official style), Android Lint with
  `warningsAsErrors` for new issues (baseline file).
- **Credential redaction (FR-008)**: a dedicated `LogRedactionTest` asserts that no log message,
  exception text, notification text or exported log ever contains the password, using
  canary-password tests across engine and repository paths.

**Alternatives considered**:
- JUnit 5 + Mockito (old plan): does not match the constitution stack.
- An in-process fake SMB server only: kept as `FakeSmbGateway` for unit tests, but the
  constitution asks for real-server integration evidence.

---

## R12. Build toolchain and platform levels

**Decision**:

| Item | Version | Note |
|------|---------|------|
| Gradle | 9.6.0 | required by AGP 9.5 |
| AGP | 9.5.0 | built-in Kotlin support (no `org.jetbrains.kotlin.android` plugin) |
| Kotlin (KGP + Compose compiler plugin) | 2.4.21 | latest stable |
| KSP | 2.3.14 | Room compiler (replaces `annotationProcessor`) |
| JDK / JVM target | 17 | constitution; AGP 9.5 requires JDK 17 |
| compileSdk / targetSdk / minSdk | 37 / 36 / 24 | Play requires targetSdk 36; AndroidX/Compose min is 24 |
| Core library desugaring | `desugar_jdk_libs` 2.x | `java.time` below API 26 |
| Compose BOM | 2026.11.01 | Material 3 1.5 |
| Navigation Compose | 2.10.1 | string routes in one `Routes` object (no serialization plugin) |
| Lifecycle | latest stable matching the BOM | `collectAsStateWithLifecycle` |
| Room | 2.8.5 | KSP, schema export to `app/schemas` for migration tests |
| DataStore Preferences | 1.3.0 | |
| DocumentFile | 1.1.0 | |
| Versions | `gradle/libs.versions.toml` | version catalog; Groovy → Kotlin DSL (`*.gradle.kts`) |

Dependencies removed:
- RxJava3
- `datastore-preferences-rxjava3`
- Gson (DataStore keys are stored individually)
- `security-crypto`
- jcifs-ng
- JUnit 5 / Mockito
- Espresso (Compose UI test replaces it)
- `runtime-livedata`
- `appcompat`: use `ComponentActivity` and a Material 3 theme only; remove it if nothing needs it.

Manual dependency injection: an `AppContainer` created in `ModernSmbSyncApp` passes everything
through constructors. There is no Hilt: fewer dependencies, readable, and enough for about 15
classes.

**Rationale**:
- The constitution requires minSdk = lowest AndroidX supports and targetSdk = the Play
  requirement.
- The Kotlin DSL and version catalog are the current Android defaults.

**Alternatives considered**:
- Staying on AGP 8.2 / Kotlin 1.9: cannot use the current Compose BOM or target 36.
- Hilt: annotation processing, more magic, and against the readability goal at this size.

---

## R13. Java → Kotlin migration approach (Kotlin Migration Gate)

**Decision**: Migrate **before** any new feature task of spec 001 continues. Per Java file group:

1. Write characterization tests in Kotlin against the Java class (they compile against the Java
   API).
2. Convert the class to Kotlin following the readability rules. Replace `CompletableFuture` and
   RxJava with `suspend` and `Flow`, and records with `data class`.
3. Adapt the tests only where the signature changed from async wrappers to `suspend`. Their
   assertions stay unchanged.
4. Delete the Java file.

Order: models → `util` (`RetryPolicy`, `FileUtils`, `NetworkUtils`, `KeystoreManager`) → Room
(entity/DAO/DB, KSP) → DataStore/`PreferencesManager` → repositories → service layer.

The `SmbClient` and jcifs-ng code is **replaced** (smbj adapter per R1), not converted.
Its characterization tests become contract tests for `SmbGateway` against Samba.

The `src/main/java` source directory is removed at the end of the migration.

**Rationale**: Constitution Kotlin Migration Gate and Principle VI.

---

## R14. Log export (FR-029)

**Decision**: `ActivityResultContracts.CreateDocument("text/plain")` (SAF). The user chooses the
destination, and the app writes a plain-text report: one line per entry with an ISO-8601
timestamp, severity, action, path and reason. Passwords cannot appear because log entries never
contain them (FR-008, tested).

**Rationale**: No storage permission is needed, and it uses SAF only.

**Alternatives considered**:
- A share-sheet intent with a `FileProvider`: more manifest surface. It can be added later.
- CSV: plain text is more readable for support. The format is internal.

---

## Open Questions

None. All Technical Context items are resolved.
