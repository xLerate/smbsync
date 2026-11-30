---
description: "Task list for 001-local-to-smb-copy (Kotlin re-plan, constitution v2.0.0)"
---

# Tasks: Local to SMB File Copy (MVP)

**Input**: Design documents from `/specs/001-local-to-smb-copy/`:
- [plan.md](plan.md)
- [spec.md](spec.md)
- [research.md](research.md)
- [data-model.md](data-model.md)
- [contracts/](contracts/)
- [quickstart.md](quickstart.md)

**Prerequisites**: plan.md, spec.md (both present)

**Tests**: REQUIRED. Constitution Principle VI (Test-First, NON-NEGOTIABLE) applies:
- Every test task comes **before** its implementation task.
- A new test MUST be run and observed to **fail** before the implementation task starts.
- *Characterization* tests (Phase 2) are the exception. They document existing Java behavior and
  MUST pass against the Java code before the conversion.

**Organization**: Tasks are grouped by user story. All four stories are P1, and together they
form the MVP (spec.md).

**Supersedes**: the 2025 Java task list (149 tasks). A backup is in the session folder; T001–T103
of that list produced the current Java/Kotlin code, which Phase 2 migrates.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: User story label (US1–US4); used only in user-story phases

## Path Conventions (single Android module `:app`, see plan.md › Project Structure)

| Short form used in prose | Full path |
|---|---|
| main sources | `app/src/main/kotlin/com/modernsmbsync/` |
| JVM tests (unit, Robolectric, Compose-on-JVM, Samba) | `app/src/test/kotlin/com/modernsmbsync/` |
| device tests | `app/src/androidTest/kotlin/com/modernsmbsync/` |
| shared fakes (used by JVM and device tests) | `app/src/sharedTest/kotlin/com/modernsmbsync/fakes/` |

Task descriptions always use full paths.

**Standard commands** (from [quickstart.md](quickstart.md)):

| Command | Runs |
|---|---|
| `./gradlew testDebugUnitTest` | JVM unit, Robolectric and Compose tests |
| `./gradlew sambaTest` | SMB contract tests against the Samba container |
| `./gradlew connectedDebugAndroidTest` | device tests |
| `./gradlew spotlessCheck lintDebug` | formatting and Android Lint |
| `./gradlew koverVerify` | coverage gate |

**Kotlin rules for every task** (constitution Principle III):
- Explicit types and visibility on public and internal declarations.
- No nested scope functions.
- No `!!`.
- No custom operators, infix functions or DSLs.
- No `GlobalScope`; inject `AppDispatchers`.
- No RxJava, `CompletableFuture`, `Thread` or `Handler`.
- Use `use {}` for every `Closeable`.

---

## Phase 1: Setup (Toolchain & Test Infrastructure)

**Purpose**: Move the build to the toolchain in research.md R12 and install the test stack from
R11. The existing Java code must still compile at the end of this phase.

- [X] T001 Upgrade the Gradle wrapper to 9.6.0 by running `./gradlew wrapper --gradle-version 9.6.0`, which updates gradle/wrapper/gradle-wrapper.properties and gradle/wrapper/gradle-wrapper.jar
- [X] T002 Create gradle/libs.versions.toml (version catalog). Entries:
  - **Build**: AGP 9.5.0, Kotlin 2.4.21 (kotlin-compose plugin), KSP 2.3.14.
  - **AndroidX**: Compose BOM 2026.11.01 (material3, ui, ui-tooling, ui-test-junit4, ui-test-manifest, material-icons-extended), Navigation Compose 2.10.1, Lifecycle 2.11.1 (viewmodel-compose, runtime-compose), activity-compose 1.13.0, core-ktx 1.19.1, Room 2.8.5 (runtime, ktx, compiler, testing), DataStore Preferences 1.3.0, DocumentFile 1.1.0.
  - **Libraries**: kotlinx-coroutines-android and -test 1.11.0, `com.hierynomus:smbj:0.15.0`, `org.bouncycastle:bcprov-jdk18on` (version required by smbj 0.15.0, i.e. 1.85.2), `com.android.tools:desugar_jdk_libs` 2.1.5.
  - **Test**: JUnit 4.13.2, Turbine 1.2.1, MockK 1.14.12, Robolectric 4.18.1, Testcontainers 2.0.5, AndroidX Test (core-ktx, runner, rules, ext-junit-ktx), UiAutomator.
  - **Plugins**: Spotless 8.12.0, ktlint 1.8.0, Kover 0.9.11.
  - **Legacy** (removed in Phase 2): jcifs-ng 2.1.10, rxjava 3.1.8, datastore-preferences-rxjava3 1.0.0, gson 2.10.1, security-crypto 1.1.0-alpha06. Mark each with `# legacy: removed in Phase 2`.
- [X] T003 Replace settings.gradle and build.gradle with settings.gradle.kts and build.gradle.kts (Kotlin DSL):
  - Declare plugins from the catalog with `apply false`.
  - Keep the `google()`/`mavenCentral()` repositories and `RepositoriesMode.FAIL_ON_PROJECT_REPOS`.
  - Delete the Groovy files.
  - Depends on T001, T002.
- [X] T004 Replace app/build.gradle with app/build.gradle.kts:
  - **Plugins**: AGP 9.5 built-in Kotlin, without the `org.jetbrains.kotlin.android` plugin.
  - **Shared test sources**: add `src/sharedTest/kotlin` to both the `test` and `androidTest` source sets, so the fakes are usable by JVM and device tests. Fakes there may use only Kotlin, coroutines and AndroidX APIs (no Robolectric, JUnit rules or Testcontainers).
  - **SDK and JVM**: namespace `com.modernsmbsync`, compileSdk 37 (minor API level 2; Compose BOM 2026.11.01 requires 37.1+), minSdk 24, targetSdk 36, versionName "1.0.0-mvp", JVM toolchain 17.
  - **Compose and Room**: Compose compiler plugin and `buildFeatures.compose = true`; KSP plugin; Room Gradle config `schemaDirectory("$projectDir/schemas")`.
  - **Build features**: `isCoreLibraryDesugaringEnabled = true`; `testOptions.unitTests.isIncludeAndroidResources = true`; `buildFeatures.buildConfig = true` with debug-only `buildConfigField("int", "SMB_TEST_PORT", "445")` (the release variant has the same field fixed at 445).
  - **Release**: minify enabled with app/proguard-rules.pro.
  - **Dependencies**:
    - Keep the legacy dependencies and the Room `annotationProcessor` (Java Room sources) until Phase 2 removes them.
    - Drop JUnit 5, Mockito, Espresso and AppCompat (no tests or usages exist). Keep `runtime-livedata` as legacy (legacy screens use `observeAsState`) until Phase 2.
    - Add every test dependency from T002.
  - Keep `srcDirs("src/main/java", "src/main/kotlin")` until T038.
  - Depends on T003.
- [X] T005 Edit gradle.properties: remove `android.enableJetifier=true`; set `org.gradle.jvmargs=-Xmx4g -Dfile.encoding=UTF-8`; keep the parallel and configuration-cache settings.
- [X] T006 [P] Add .editorconfig and Spotless:
  - .editorconfig at the repo root: `ktlint_code_style = intellij_idea` (Kotlin official conventions), `max_line_length = 120`, `ktlint_function_naming_ignore_when_annotated_with = Composable`.
  - Spotless in build.gradle.kts: ktlint 1.8.0 for `**/*.kt` and `**/*.gradle.kts`, excluding `**/build/**`.
  - Run `./gradlew spotlessApply` once on the existing Kotlin and commit the result separately.
  - Depends on T004.
- [X] T007 [P] Configure Kover in app/build.gradle.kts:
  - Coverage from `testDebugUnitTest` (T010 adds `sambaTest` once it exists).
  - A verify rule requiring minimum 80% line coverage for classes in `com.modernsmbsync.domain.*` and `com.modernsmbsync.data.smb.*`.
  - Depends on T004.
- [X] T008 [P] Configure Android Lint in app/build.gradle.kts (`lint { warningsAsErrors = true; abortOnError = true; baseline = file("lint-baseline.xml") }`) and generate app/lint-baseline.xml with `./gradlew updateLintBaseline`. Depends on T004.
- [X] T009 [P] Create the Samba test image (research.md R11):
  - Files: testing/samba/Dockerfile, testing/samba/smb.conf.
  - Image: Alpine + samba; user `smbtest` / password `smbtest-pass` (test-only).
  - smb.conf: `server min protocol = SMB2_02`.
  - Shares:
    - `public`: read/write, at /shares/public.
    - `encrypted`: `smb encrypt = required`, at /shares/encrypted.
    - `readonly`: `read only = yes`, at /shares/readonly.
  - Add testing/samba/README.md with the manual `docker build`/`docker run -p 1445:445` commands from quickstart.md.
- [X] T010 Register the Gradle `Test` task `sambaTest` in app/build.gradle.kts:
  - It uses the debug unit-test classes and classpath and includes only `com/modernsmbsync/integration/samba/**`.
  - Exclude the same pattern from `testDebugUnitTest`.
  - Pass system property `samba.dockerfile.dir=${rootDir}/testing/samba`.
  - Add `sambaTest` as a Kover coverage source next to `testDebugUnitTest` (T007).
  - Depends on T004, T007, T009.
- [X] T011 Checkpoint: `./gradlew assembleDebug spotlessCheck lintDebug testDebugUnitTest` succeeds with the legacy Java still present. Fix only build-configuration issues here.

**Checkpoint**: Modern toolchain builds the existing app; test stack is available.

---

## Phase 2: Foundational — Kotlin Migration Gate & Shared Building Blocks

**Purpose**: Satisfy the constitution's Kotlin Migration Gate (zero `.java` files) and build the
shared seams every story needs: dispatchers, clock, settings, credentials, SMB gateway, network
monitor, Room and DI.

**⚠️ CRITICAL**: No user-story phase starts before this phase is complete.

**Migration rules** (research.md R13):
- *Converted* code: write characterization tests against the Java class (they MUST pass), convert
  it to Kotlin, and keep the assertions unchanged. Change an assertion only where data-model.md
  intentionally changes behavior, and record each such change in the task's commit message.
- *Replaced* code gets new contract tests instead, because data-model.md/contracts redefine it:
  - `SmbClient`, `SmbRepository*`
  - `KeystoreManager`
  - `LocalFileRepository*`, `LogRepository*`
  - `RetryPolicy`
  - the whole `service/` package
  - `CopyOperation`, `FileItem`, `OperationSummary`

### Core seams and test utilities

- [X] T012 [P] Write app/src/test/kotlin/com/modernsmbsync/core/SystemClockTest.kt (asserts `SystemClock.nowEpochMs()` lies between two `System.currentTimeMillis()` reads), observe it fail, then create:
  - app/src/main/kotlin/com/modernsmbsync/core/Clock.kt: `interface Clock { fun nowEpochMs(): Long }` and `object SystemClock : Clock`.
  - app/src/main/kotlin/com/modernsmbsync/core/AppDispatchers.kt: `data class AppDispatchers(val main: CoroutineDispatcher, val io: CoroutineDispatcher, val default: CoroutineDispatcher)` and `fun defaultAppDispatchers(): AppDispatchers`.
- [X] T013 [P] Create the test utilities:
  - app/src/test/kotlin/com/modernsmbsync/testutil/MainDispatcherRule.kt: a JUnit4 `TestWatcher` that calls `Dispatchers.setMain(StandardTestDispatcher())` and `resetMain()`.
  - app/src/test/kotlin/com/modernsmbsync/testutil/TestAppDispatchers.kt: `fun testAppDispatchers(dispatcher: TestDispatcher): AppDispatchers`.
  - app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeClock.kt: settable `nowEpochMs` and `advanceBy(ms: Long)`.
  - Depends on T012.

### Characterization tests (MUST pass against the existing Java)

- [X] T014 [P] Write app/src/test/kotlin/com/modernsmbsync/util/FileUtilsCharacterizationTest.kt covering `FileUtils.sanitizeFilename`, `FileUtils.formatFileSize` and `FileUtils.getRelativePath`, with inputs including `a:b.txt`, `a?b.txt`, Unicode names, 0 B / 1023 B / 1 KiB / 1.5 GiB and nested paths. Run it green against app/src/main/java/com/modernsmbsync/util/FileUtils.java.
- [X] T015 [P] Write app/src/test/kotlin/com/modernsmbsync/data/model/ModelsCharacterizationTest.kt against the Java records:
  - `LocalFolder` rejects a blank uri and negative counts.
  - `SmbConnection` rejects blank server address, share and username, and `getFullSmbPath()` has the current format.
  - `LogSeverity` has the values `INFO`, `WARNING`, `ERROR`, `CRITICAL` with their display names.
  - Run it green.
- [X] T016 [P] Write the Robolectric test app/src/test/kotlin/com/modernsmbsync/data/db/OperationLogDaoCharacterizationTest.kt using an in-memory `AppDatabase` (Java):
  - `insert`, then `getLogsForOperation` ordering, `getLogsBySeverity`, `getLogCount` and `deleteOldLogs(cutoff)`.
  - Run it green.
- [X] T017 [P] Write the Robolectric test app/src/test/kotlin/com/modernsmbsync/data/local/datastore/PreferencesManagerCharacterizationTest.kt against `PreferencesManager` directly, NOT `ConfigRepositoryImpl`:
  - Why: the `ConfigRepositoryImpl` constructor always creates `KeystoreManager`, which builds a `MasterKey` and EncryptedSharedPreferences. Robolectric has no AndroidKeyStore provider, so construction throws `RuntimeException("Failed to initialize KeystoreManager")`.
  - Cover `putString`/`getString` round-trips for the keys `ConfigRepositoryImpl` uses for the local folder, SMB connection JSON and remote folder path; `getString` of a missing key; `remove`; and `clear`. Block on the returned `CompletableFuture`s in the test only.
  - Separately, record the key names and the JSON shape `ConfigRepositoryImpl` writes for `SmbConnection` (read from the Java source) as constants in the test, so T024 can confirm it uses the same field set.
  - Run it green.
  - Password methods are excluded; the password storage is replaced by T025.

### Remove replaced legacy code

- [X] T018 Delete the legacy service layer:
  - Files in app/src/main/java/com/modernsmbsync/service/: CopyService.java, CopyServiceInterface.java, CopyWorkerImpl.java, CopyWorkerInterface.java, WakeLockManagerImpl.java, WakeLockManagerInterface.java, NotificationManagerImpl.java, NotificationManagerInterface.java.
  - Also app/src/main/java/com/modernsmbsync/util/RetryPolicy.java, and app/src/main/java/com/modernsmbsync/repository/LogRepository.java plus LogRepositoryImpl.java (none has Kotlin callers; all are rebuilt test-first in US4).
  - Remove the `<service android:name=".service.CopyService">` element from app/src/main/AndroidManifest.xml; T089 re-adds it.
  - Build stays green.
- [X] T019 Delete app/src/main/java/com/modernsmbsync/repository/LocalFileRepository.java and LocalFileRepositoryImpl.java (no Kotlin callers; rebuilt per contracts in US1).

### Domain model (target shape from data-model.md)

- [X] T020 Write app/src/test/kotlin/com/modernsmbsync/domain/model/SmbConnectionValidatorTest.kt (the `LocalFolder`/`SmbConnection` assertions from T015 plus the rules below), observe it fail, then create the domain models in app/src/main/kotlin/com/modernsmbsync/domain/model/ exactly as in data-model.md:
  - **Files and types**:
    - LocalFolder.kt: `LocalFolder(treeUri, displayPath)` and `LocalFolderStats(fileCount: Int, totalSizeBytes: Long)`.
    - SmbConnection.kt: `host`, `share`, `domain`, `username`, `remotePath` and a `displayPath(): String` returning `\\host\share\remotePath`.
    - SmbCredential.kt: a plain class (NOT a data class) holding `password: CharArray`, with `toString()` returning `"SmbCredential(****)"` and a `wipe()` that zero-fills the array.
    - RemoteFolder.kt.
    - ConnectionTestResult.kt with `SmbErrorType` (NETWORK_UNREACHABLE, AUTHENTICATION_FAILED, SHARE_NOT_FOUND, TIMEOUT, ACCESS_DENIED, DISK_FULL, PATH_NOT_FOUND, UNKNOWN).
    - SmbResult.kt.
    - LogSeverity.kt, LogAction.kt, OperationLogEntry.kt.
    - CopyOperation.kt with `OperationStatus` (RUNNING, COMPLETED, COMPLETED_WITH_ERRORS, STOPPED_DISK_FULL, INTERRUPTED).
    - CopyProgress.kt with `CopyPhase`, `etaSeconds: Long?` and `percent`: "if (totalFiles == 0) 100 else processedFiles * 100 / totalFiles".
    - TransferPlan.kt with `SourceFile`, `PlannedFile` and `TransferPlan`.
    - FileOutcome.kt.
    - SmbConnectionValidator.kt: a pure function returning `List<SmbValidationError>`.
  - **Validator rules** (data-model.md, verbatim):
    - host: "non-blank, valid hostname (RFC 1123 labels) or IP literal; no `\\` or `smb://` prefix (stripped with hint)".
    - share: "non-blank, none of `\ / : * ? " < > |`".
    - username: "non-blank (guest access out of scope for MVP)".
    - remotePath: "normalized to `a/b/c` (no leading/trailing separators, no `..` segments)".
  - Depends on T015.
- [X] T021 Switch the Kotlin UI (app/src/main/kotlin/com/modernsmbsync/viewmodel/*.kt, app/src/main/kotlin/com/modernsmbsync/ui/screens/*.kt) from `com.modernsmbsync.data.model.*` to `com.modernsmbsync.domain.model.*`, keeping the screens' current behavior. Delete app/src/main/java/com/modernsmbsync/data/model/*.java (LocalFolder, SmbConnection, FileItem, CopyOperation, LogSeverity, OperationLog, OperationSummary). Repoint T015 to the Kotlin types and keep it green. *(Done as: T015 deleted, because its assertions already live in SmbConnectionValidatorTest from T020; the UI-only `ConnectionState` moved into `SmbConfigViewModel`.)* Depends on T020, T018.

### Utilities, Room and Settings conversion

- [X] T022 [P] Convert app/src/main/java/com/modernsmbsync/util/FileUtils.java to app/src/main/kotlin/com/modernsmbsync/util/FileUtils.kt as `object FileUtils`, keeping only `formatFileSize` and `getRelativePath`. `sanitizeFilename` moves to `FileNameSanitizer` in US4; keep its characterization cases in T014 annotated `@Ignore("moved to FileNameSanitizerTest")` until T062 copies them. *(Done as: the cases are kept as the data constant `FileUtilsCharacterizationTest.LEGACY_SANITIZE_CASES`, because ignored tests calling the deleted method would not compile.)* Delete the Java file; T014 stays green. Depends on T014.
- [X] T023 Convert Room to Kotlin:
  - Files: app/src/main/kotlin/com/modernsmbsync/data/db/AppDatabase.kt, data/db/OperationLogEntity.kt, data/db/OperationLogDao.kt, with `suspend` DAO functions and `Flow` queries where they are observed.
  - Switch the Room compiler from `annotationProcessor` to `ksp` in app/build.gradle.kts.
  - Delete app/src/main/java/com/modernsmbsync/data/local/database/**.
  - Adapt T016 to `runTest` with unchanged assertions.
  - The schema is still the legacy one; US4 T080 redefines v1.
  - Depends on T016.
- [X] T024 Write app/src/test/kotlin/com/modernsmbsync/data/settings/SettingsRepositoryTest.kt (Robolectric, DataStore in a temp dir), observe it fail, then implement:
  - **Test**: reuse T017's key names and SmbConnection JSON field set (constants from PreferencesManagerCharacterizationTest) and assert round-trips through the `Flow`s; assert values survive a re-created repository instance. *(Done as: a plain JVM test with an injected DataStore in a TemporaryFolder, no Robolectric needed; T017's legacy JSON constants are not reused, because the new store uses individual keys and T026 deletes T017.)*
  - **Interface** app/src/main/kotlin/com/modernsmbsync/data/settings/SettingsRepository.kt: `localFolder: Flow<LocalFolder?>`, `smbConnection: Flow<SmbConnection?>`, `suspend saveLocalFolder`, `saveSmbConnection`, `saveRemotePath`.
  - **Implementation** DataStoreSettingsRepository.kt: Preferences DataStore file `settings` with keys `local_tree_uri`, `local_display_path`, `smb_host`, `smb_share`, `smb_domain`, `smb_username`, `smb_remote_path`.
  - **Fake** app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeSettingsRepository.kt, which passes the same test via an abstract contract class SettingsRepositoryContract.kt.
  - Depends on T020.
- [X] T025 Write the device contract test app/src/androidTest/kotlin/com/modernsmbsync/credentials/KeystoreCredentialRepositoryTest.kt and the JVM contract app/src/test/kotlin/com/modernsmbsync/data/credentials/CredentialRepositoryContract.kt run by FakeCredentialRepositoryTest.kt, observe them fail, then implement:
  - **Contract** (contracts/repository-interfaces.md › CredentialRepository):
    - Round-trip.
    - Stored bytes in the DataStore file do not contain the UTF-8 plaintext.
    - A corrupted blob or a deleted key makes `loadPassword()` return `null` without throwing.
    - `toString()` is redacted.
    - `clear()` removes the password.
  - **Implementation**:
    - app/src/main/kotlin/com/modernsmbsync/data/credentials/KeystoreCipher.kt: AndroidKeyStore AES-256-GCM key alias `smb_credentials_v1`, no user-auth requirement, `base64(iv || ciphertext)`.
    - CredentialRepository.kt (interface).
    - KeystoreCredentialRepository.kt: separate Preferences DataStore file `credentials`, key `smb_password_enc`.
    - app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeCredentialRepository.kt.
  - *(Done as: the contract lives in app/src/sharedTest so the device test extends it too. KeystoreCredentialRepositoryJvmTest also runs it against the real repository and cipher with a software AES key, which adds the no-plaintext, corrupted-blob and lost-key cases. The device test passed on API 36; API 24 is pending a system image.)*
  - **Backup exclusion**: add app/src/main/res/xml/data_extraction_rules.xml and app/src/main/res/xml/backup_rules.xml excluding `datastore/credentials.preferences_pb`, and reference them from AndroidManifest.xml (`android:dataExtractionRules`, `android:fullBackupContent`).
  - Depends on T020.
- [X] T026 Delete the replaced config and keystore code:
  - Delete app/src/main/java/com/modernsmbsync/repository/ConfigRepository.java, ConfigRepositoryImpl.java, app/src/main/java/com/modernsmbsync/data/local/datastore/PreferencesManager.java and app/src/main/java/com/modernsmbsync/util/KeystoreManager.java.
  - Change HomeViewModel, LocalFolderViewModel and SmbConfigViewModel in app/src/main/kotlin/com/modernsmbsync/viewmodel/ to use `SettingsRepository` and `CredentialRepository` with `viewModelScope` coroutines, keeping their current behavior.
  - Delete T017 (superseded by T024).
  - Depends on T024, T025, T021.
- [X] T027 [P] Write app/src/test/kotlin/com/modernsmbsync/data/network/ConnectivityNetworkMonitorTest.kt (Robolectric `ShadowConnectivityManager`): emits `true`/`false` on default-network callbacks, `distinctUntilChanged`, and unregisters the callback when collection stops. Observe it fail, then implement:
  - app/src/main/kotlin/com/modernsmbsync/data/network/NetworkMonitor.kt (`val isOnline: Flow<Boolean>`).
  - ConnectivityNetworkMonitor.kt (`registerDefaultNetworkCallback` inside `callbackFlow`).
  - app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeNetworkMonitor.kt (`MutableStateFlow`).
  - Delete app/src/main/java/com/modernsmbsync/util/NetworkUtils.java.

### SMB gateway (smbj replaces jcifs-ng, research.md R1)

- [X] T028 [P] Write app/src/test/kotlin/com/modernsmbsync/data/smb/SmbErrorMapperTest.kt covering the data-model.md mapping verbatim, observe it fail, then implement app/src/main/kotlin/com/modernsmbsync/data/smb/SmbErrorMapper.kt. Mapping:

  | Source | `SmbErrorType` |
  |---|---|
  | `UnknownHostException`/`ConnectException`/`NoRouteToHostException` | NETWORK_UNREACHABLE |
  | `STATUS_LOGON_FAILURE`/`STATUS_ACCOUNT_*`/`STATUS_PASSWORD_*` | AUTHENTICATION_FAILED |
  | `STATUS_BAD_NETWORK_NAME` | SHARE_NOT_FOUND |
  | `SocketTimeoutException`/`STATUS_IO_TIMEOUT`/`TimeoutCancellationException` | TIMEOUT |
  | `STATUS_ACCESS_DENIED` | ACCESS_DENIED |
  | `STATUS_DISK_FULL` (0xC000007F)/`STATUS_QUOTA_EXCEEDED` (0xC0000044) | DISK_FULL |
  | `STATUS_OBJECT_PATH_NOT_FOUND`/`STATUS_OBJECT_NAME_NOT_FOUND` | PATH_NOT_FOUND ("Remote folder not found") |
  | anything else | UNKNOWN |

  Assert the user-facing messages (SC-010 wording, string resources in app/src/main/res/values/strings.xml).
- [X] T029 Write the abstract contract app/src/test/kotlin/com/modernsmbsync/data/smb/SmbGatewayContract.kt for the behavior shared by fake and real (contracts/repository-interfaces.md › SmbGateway):
  - `listFolders` returns directories only, excluding `.`/`..`/hidden/system.
  - `listTree` is recursive.
  - `ensureDirectories` creates nested paths idempotently.
  - `upload` creates/overwrites and returns the bytes written.
  - `size`.
  - `rename` returns `TARGET_EXISTS` instead of overwriting.
  - `delete`.
  - Cancelling `upload` stops it within one buffer.
- [X] T030 [P] Create app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeSmbGateway.kt (in-memory tree, case-insensitive lookups, injectable failures per path and per call: `failNext(path, SmbErrorType)`, `goOffline()`, `diskFullAfterBytes(n)`) and app/src/test/kotlin/com/modernsmbsync/data/smb/FakeSmbGatewayTest.kt extending T029. Green. *(Done as: SmbGateway.kt (T033 file) created here so the contract compiles; fake adds `goOnline()`.)*
- [X] T031 Create the Testcontainers helper app/src/test/kotlin/com/modernsmbsync/integration/samba/SambaContainer.kt: `ImageFromDockerfile` from the `samba.dockerfile.dir` property, exposes 445. Depends on T009, T010.
- [X] T032 Write app/src/test/kotlin/com/modernsmbsync/integration/samba/SmbjGatewaySambaTest.kt extending T029 with the Samba-only cases, then observe them fail:
  - `testConnection` returns within 10 s for a wrong password (AUTHENTICATION_FAILED), share `nope` (SHARE_NOT_FOUND), host `10.255.255.1` (NETWORK_UNREACHABLE or TIMEOUT) and a stopped container.
  - On the `encrypted` share the session reports `encrypted == true` and dialect `SMB_3_1_1`.
  - Writes to `readonly` return `Err(ACCESS_DENIED, …)`.
  - `listFolders("does/not/exist")` on `public` returns `Err(PATH_NOT_FOUND, …)`.
  - Depends on T029, T031.
- [X] T033 Implement the gateway in app/src/main/kotlin/com/modernsmbsync/data/smb/:
  - **Files**:
    - SmbGateway.kt (the `SmbGateway`/`SmbSession` interfaces, `RemoteEntry`, `RenameOutcome` from the contract).
    - SmbEndpointConfig.kt (port; default 445, debug from `BuildConfig.SMB_TEST_PORT`, tests set it directly).
    - SmbjGateway.kt and SmbjSession.kt.
  - **`SmbConfig`**:
    - Dialects `SMB_3_1_1, SMB_3_0_2, SMB_3_0, SMB_2_1, SMB_2_0_2`.
    - `withEncryptData(true)`, `withSigningRequired(false)`.
    - Timeouts: connect 5 s, socket read 15 s, request 30 s.
    - Read/write buffer 1 MiB.
    - `BCSecurityProvider`.
  - **Behavior**:
    - `testConnection` is wrapped in `withTimeout(10_000)`.
    - Blocking calls run in `runInterruptible(dispatchers.io)`.
    - `rename` uses `replaceIfExists = false`.
    - `CharArray` passwords are wiped after `AuthenticationContext` creation.
    - Never put the password into exception messages.
  - Make T032 green.
  - Depends on T028, T032.
  - *(Done as: connect timeout via a custom `SocketFactory`, since smbj's `createSocket(host, port)` has none; `encrypted` = `Session.shouldEncryptData()`, because Samba enforces per-share encryption that `SessionContext.isEncryptData` doesn't reflect; `open`/`testConnection` consume (wipe) the credential; the "stopped container" case uses a closed local port.)*
- [X] T034 Write the device smoke test app/src/androidTest/kotlin/com/modernsmbsync/smoke/SmbjSmokeTest.kt: connect, list, upload and rename against the host Samba at `10.0.2.2:${BuildConfig.SMB_TEST_PORT}`, skipped via `assumeTrue` when unreachable. Run it on the API 24 and API 36 emulators with the container from testing/samba/README.md. Depends on T033. *(Done as: debug `SMB_TEST_PORT` comes from `-PsmbTestPort` (default 445); passed on API 36 with `-PsmbTestPort=1445`. API 24 run pending — no API 24 system image installed.)*
- [X] T035 Delete the replaced SMB code: *(Done as: RemoteFolderViewModel was a stub returning no folders; it now lists via `open(...).listFolders` using the saved connection/password. smbj/mbassador/Bouncy Castle R8 rules added; release R8 build verified.)*
  - Delete app/src/main/java/com/modernsmbsync/data/remote/SmbClient.java, app/src/main/java/com/modernsmbsync/repository/SmbRepository.java and SmbRepositoryImpl.java.
  - Change SmbConfigViewModel and RemoteFolderViewModel in app/src/main/kotlin/com/modernsmbsync/viewmodel/ to use `SmbGateway` (`testConnection`, `open(...).listFolders`), keeping their current behavior.
  - Remove the jcifs-ng rules from app/proguard-rules.pro.
  - Depends on T033, T026.

### DI, navigation shell and gate closure

- [X] T036 Create the app shell: *(Done as: `appcompat` was already gone; `MainActivity.container` exposes the container it uses for the override test; the StrictMode test awaits delivery because main-thread violations are reported after the looper message. `SmbjGateway` builds `SmbConfig` lazily, because `SmbConfig.builder()` triggers an slf4j classpath scan (disk reads) that StrictMode flagged at startup; startup now logs 0 violations.)*
  - app/src/main/kotlin/com/modernsmbsync/AppContainer.kt: manual DI holding `AppDispatchers`, `Clock`, `SettingsRepository`, `CredentialRepository`, `SmbGateway`, `NetworkMonitor`, `AppDatabase`; plain constructor injection, no Hilt.
  - app/src/main/kotlin/com/modernsmbsync/ModernSmbSyncApp.kt: an `Application` creating `AppContainer`, registered via `android:name=".ModernSmbSyncApp"` in AndroidManifest.xml.
  - **Test override** (used by T088 and other device tests): `ModernSmbSyncApp.container` is a `lateinit var` with a `@VisibleForTesting` setter. `AppContainer` takes its dependencies as constructor parameters with real defaults, plus a `copyEngineFactory: (AppContainer) -> CopyEngine` added in US4 (T090). A device test builds `AppContainer(context, smbGateway = FakeSmbGateway(), …)` using the shared fakes in app/src/sharedTest/kotlin/com/modernsmbsync/fakes/ and assigns it to the app via `ApplicationProvider.getApplicationContext<ModernSmbSyncApp>()` before launching the activity or service. Write app/src/androidTest/kotlin/com/modernsmbsync/AppContainerOverrideTest.kt first: an assigned container is the one `MainActivity` uses.
  - Change MainActivity.kt to obtain dependencies from the container instead of constructing repositories. Use `ComponentActivity` and remove the `appcompat` dependency if nothing else uses it.
  - **StrictMode in debug builds** (SC-011), test-first:
    - First write the device test app/src/androidTest/kotlin/com/modernsmbsync/core/StrictModeConfigTest.kt (`@SdkSuppress(minSdkVersion = 28)`). Install the policy with a test listener, write a file on the main thread, and assert that the listener receives a `DiskWriteViolation`. Observe it fail.
    - Then create app/src/main/kotlin/com/modernsmbsync/core/StrictModeConfig.kt with `fun install(listener: ((Violation) -> Unit)? = null)`:
      - Thread policy: `detectDiskReads()`, `detectDiskWrites()`, `detectNetwork()` and `penaltyLog()`. On API 28+, also `penaltyListener` when a listener is passed.
      - VM policy: `detectLeakedClosableObjects()` and `penaltyLog()`.
    - `ModernSmbSyncApp.onCreate` calls `StrictModeConfig.install()` only when `BuildConfig.DEBUG`; release builds never install it.
  - Depends on T026, T035, T027, T023.
- [X] T037 Write app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt first (Compose + Robolectric, `TestNavHostController`, screens backed by fakes) for the existing routes: start destination is `home`, and each existing Home entry point navigates to its screen and back (constitution VI: navigation is test-first). Observe it fail against the missing `Routes`, then rename app/src/main/kotlin/com/modernsmbsync/ui/navigation/AppNavigation.kt to AppNavHost.kt and add app/src/main/kotlin/com/modernsmbsync/ui/navigation/Routes.kt:
  - Routes holds string constants for `home`, `local_folder`, `smb_config`, `remote_folder`, `copy_progress`, `summary/{operationId}` and `logs/{operationId}`, plus builder functions.
  - Only the existing screens are wired here; stories add theirs.
  - Depends on T036.
  - *(Done as: ViewModels are created via `viewModel { }` factories from container repositories (lint ViewModelConstructorInComposable); the dead Home "View Operation Logs" button was removed because its unregistered `log_viewer` route crashed and logs now need an operationId (T099 rewires logs).)*
- [X] T038 Close the Kotlin Migration Gate:
  - Assert `find app/src -name '*.java' | wc -l` prints `0`.
  - Remove `src/main/java` from the source sets in app/build.gradle.kts.
  - Remove the legacy dependencies (jcifs-ng, rxjava, datastore-preferences-rxjava3, gson, security-crypto) from app/build.gradle.kts and gradle/libs.versions.toml.
  - Run `./gradlew spotlessCheck lintDebug testDebugUnitTest sambaTest assembleDebug`: all green.
  - Depends on all previous Phase 2 tasks.
  - *(Done as: also migrated the 4 ViewModels from LiveData to StateFlow (`collectAsStateWithLifecycle`) so `compose-runtime-livedata` could be removed; dropped stale ProGuard rules for the deleted Java models and CompletableFuture; assembleRelease (R8) green too.)*

**Checkpoint**: Zero Java and Kotlin Migration Gate passed. The app runs with the existing
screens on Kotlin, coroutines and smbj. User stories can start.

---

## Phase 3: User Story 1 — Select Local Folder (Priority: P1) 🎯 MVP part 1

**Goal**: The user selects a local folder through SAF. The selection persists, and the home
screen shows its path and recursive file count (FR-001–003, FR-013 local part, FR-014).

**Independent Test**:
1. Fresh install → "Select local folder" → pick a folder with nested files → the home screen
   shows the path and the correct recursive count.
2. Kill and relaunch → still selected.
3. Revoke access → the app shows "not selected" with an explanation.
4. Cancel the picker → message plus Retry (US1 scenarios 1–5).

### Tests for User Story 1 (write first, observe FAIL) ⚠️

- [X] T039 [P] [US1] Write the abstract contract app/src/test/kotlin/com/modernsmbsync/data/local/LocalFileRepositoryContract.kt and run it via FakeLocalFileRepositoryTest.kt, using app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeLocalFileRepository.kt (in-memory tree): *(Done as: contract in app/src/sharedTest/kotlin/com/modernsmbsync/data/local/LocalFileRepositoryContract.kt so the device test T040 reuses the same cases)*
  - Recursion covers nested folders.
  - `stats.fileCount` equals `listFilesRecursive(..).size` (FR-003 == FR-014) and `totalSizeBytes` is the sum.
  - Order is depth-first with names sorted by `String.compareTo`.
  - An empty tree gives `fileCount == 0`.
  - `hasPermission` is false for an unknown URI.
- [X] T040 [P] [US1] Write the device test app/src/androidTest/kotlin/com/modernsmbsync/saf/SafLocalFileRepositoryTest.kt running T039's cases against `SafLocalFileRepository`: *(Done as: the DocumentsProvider fixture lives in the new `:testdocprovider` APK, installed via androidTestUtil, with an unprotected control provider that creates trees and grants them; the androidTest APK cannot host it because it has no Kotlin stdlib in its own process)*
  - It uses a test `DocumentsProvider` app/src/androidTest/kotlin/com/modernsmbsync/saf/TempDirDocumentsProvider.kt (declared in app/src/androidTest/AndroidManifest.xml) backed by a temp directory with 3 levels and 1,500 small files.
  - Assert that `listFilesRecursive` over 1,500 files finishes under 5 s on the emulator.
- [X] T041 [P] [US1] Write app/src/test/kotlin/com/modernsmbsync/ui/localfolder/LocalFolderViewModelTest.kt (Turbine, FakeSettingsRepository, FakeLocalFileRepository, MainDispatcherRule):
  - Restores the persisted folder on start (FR-002).
  - Selecting a URI takes the persistable permission, saves it, then emits `Loading` → `Selected(displayPath, fileCount, totalSizeBytes)`.
  - A cancelled picker or denied permission emits `PermissionNeeded`; the retry event emits `LaunchPicker` (US1 scenario 5).
  - A persisted folder whose permission is gone emits `NotSelected` with the reason "Folder access was removed" (data-model LocalFolder validation).
- [X] T042 [P] [US1] Write the Compose test (Robolectric) app/src/test/kotlin/com/modernsmbsync/ui/localfolder/LocalFolderScreenTest.kt against the stateless `LocalFolderScreen(state, onEvent)`:
  - Renders the path and "N files" (testTags `local_path`, `local_count`).
  - Shows a progress indicator while loading.
  - The permission-needed state shows the explanation text and a "Retry" button that emits `Retry`.
  - The "Select folder" button emits `PickFolder`.
- [X] T043 [P] [US1] Write app/src/test/kotlin/com/modernsmbsync/ui/home/HomeViewModelLocalFolderTest.kt and the local-folder card cases in app/src/test/kotlin/com/modernsmbsync/ui/home/HomeScreenTest.kt: the home state exposes the local display path and recursive count, and shows "No local folder selected" when none is set (US1 scenario 3, FR-013).
- [X] T044 [US1] Write the UiAutomator flow test app/src/androidTest/kotlin/com/modernsmbsync/saf/FolderPickerFlowTest.kt: open the `OpenDocumentTree` picker from the app, choose a folder, assert the home screen shows its path, relaunch the activity and assert it persists. Runs on API 24 and API 36. *(Done as: picks from the `:testdocprovider` root; clicks retry on StaleObjectException while the DocumentsUI drawer animates)*

### Implementation for User Story 1

- [X] T045 [US1] Implement the local file repository in app/src/main/kotlin/com/modernsmbsync/data/local/:
  - LocalFileRepository.kt: the interface from contracts/repository-interfaces.md.
  - SafLocalFileRepository.kt:
    - Uses `DocumentsContract.buildChildDocumentsUriUsingTree` queries with projection `_ID`, `DISPLAY_NAME`, `MIME_TYPE`, `SIZE`, and NOT `DocumentFile.listFiles()`.
    - Iterates with an explicit stack and sorts each directory's children.
    - `takePersistablePermission` uses `FLAG_GRANT_READ_URI_PERMISSION`.
    - `hasPermission` checks `persistedUriPermissions`.
    - `openInput` uses `ContentResolver.openInputStream`; the caller closes it via `use {}`.
  - Make T039 and T040 green.
- [X] T046 [US1] Implement the local-folder screen in app/src/main/kotlin/com/modernsmbsync/ui/localfolder/: *(Done as: `NotSelectedReason` enum (NONE/ACCESS_REMOVED/READ_FAILED) on the NotSelected state)*
  - LocalFolderUiState.kt (sealed: `NotSelected`, `Loading`, `Selected`, `PermissionNeeded`).
  - LocalFolderViewModel.kt.
  - LocalFolderScreen.kt: the stateless `LocalFolderScreen` plus `LocalFolderRoute` with a `rememberLauncherForActivityResult(OpenDocumentTree())`.
  - Delete app/src/main/kotlin/com/modernsmbsync/viewmodel/LocalFolderViewModel.kt and app/src/main/kotlin/com/modernsmbsync/ui/screens/LocalFolderScreen.kt.
  - Make T041 and T042 green.
- [X] T047 [US1] Create app/src/main/kotlin/com/modernsmbsync/ui/home/HomeUiState.kt, HomeViewModel.kt and HomeScreen.kt containing the local-folder card. Move the content of the existing app/src/main/kotlin/com/modernsmbsync/viewmodel/HomeViewModel.kt and app/src/main/kotlin/com/modernsmbsync/ui/screens/HomeScreen.kt here, then delete the old files. Make T043 green. *(Done as: the home card is titled "Local folder" and shows "Select local folder" while nothing is selected)*
- [X] T048 [US1] First add failing cases to app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt: Home → "Select local folder" opens `local_folder`; after a selection, back returns to `home`. Then wire `LocalFileRepository` into app/src/main/kotlin/com/modernsmbsync/AppContainer.kt and the `home` and `local_folder` routes into app/src/main/kotlin/com/modernsmbsync/ui/navigation/AppNavHost.kt. Make these cases and T044 green (T044 on API 24 and API 36).

**Checkpoint**: US1 is independently functional. Run `./gradlew testDebugUnitTest
connectedDebugAndroidTest`.

---

## Phase 4: User Story 2 — Configure SMB Server Connection (Priority: P1) 🎯 MVP part 2

**Goal**: The user enters the server, share, optional domain, username and password; validates
them; tests the connection (result in 10 s or less with typed errors); and saves the
configuration, with the password Keystore-encrypted (FR-004–009, SC-003, SC-013).

**Independent Test**: Against the Samba container (quickstart E2, E3):
1. Invalid host → inline error.
2. Path preview `\\host\share`.
3. Test with the correct credentials → success, dialect shown, "Encrypted" badge on the
   `encrypted` share.
4. Wrong password, missing share or unreachable host → specific message within 10 s.
5. Save → reopen → password masked, other fields shown.

### Tests for User Story 2 (write first, observe FAIL) ⚠️

- [X] T049 [P] [US2] Write app/src/test/kotlin/com/modernsmbsync/ui/smbconfig/SmbConfigViewModelTest.kt (Turbine, FakeSmbGateway, FakeSettingsRepository, FakeCredentialRepository, MainDispatcherRule): *(Done as: the test state is `Failed(type)` only; the screen resolves the message through `SmbErrorType.messageRes()`. FakeSmbGateway gained `password` and `unresponsive`.)*
  - Field edits produce the inline `SmbValidationError`s from `SmbConnectionValidator` (FR-005).
  - Preview equals `\\host\share` (US2 scenario 2).
  - Test Connection emits `Testing` then `Success(dialect, signed, encrypted)` or `Failure(type, message)` for each `SmbErrorType` (FR-009).
  - A gateway that never answers yields `Failure(TIMEOUT)` at exactly 10 s of virtual time (SC-003).
  - Save is enabled when fields are valid. Saving untested shows the warning "Connection was not tested", and saving persists the connection plus the password via `CredentialRepository.savePassword` (US2 scenario 4).
  - Reopening with a stored password shows the `••••••` placeholder, `passwordEdited == false`, and saving keeps the stored password (US2 scenario 6).
- [X] T050 [P] [US2] Write the Compose test app/src/test/kotlin/com/modernsmbsync/ui/smbconfig/SmbConfigScreenTest.kt against the stateless `SmbConfigScreen`: *(Done as: the password field is `OutlinedSecureTextField`; masking is asserted on the rendered text layout.)*
  - Fields host, share, domain (optional), username and password are present.
  - The password is masked by default and the show/hide toggle has a content description.
  - Inline error texts are shown.
  - The live preview text is shown.
  - The Test button shows an indeterminate indicator while testing.
  - The success state shows the dialect and the "Encrypted"/"Signed" badges.
  - The failure state shows the typed message.
  - Save emits `Save`.
- [X] T051 [P] [US2] Write app/src/test/kotlin/com/modernsmbsync/security/ConfigRedactionTest.kt using the canary password `CANARY-pw-7f3a` (FR-008, SC-013): no `SmbConfigUiState.toString()`, no `ConnectionTestResult` message, and no string emitted by `SmbConfigViewModel` or `SmbjGateway` errors (wrong password against FakeSmbGateway) contains the canary.
- [X] T052 [P] [US2] Write app/src/test/kotlin/com/modernsmbsync/ui/home/HomeViewModelServerTest.kt and add cases to HomeScreenTest.kt: the home screen shows `\\host\share` or "Server not configured" (FR-013).

### Implementation for User Story 2

- [X] T053 [US2] Implement the configuration screen in app/src/main/kotlin/com/modernsmbsync/ui/smbconfig/: *(Done as: saving an untested configuration shows a confirm dialog "Connection was not tested" with Save anyway / Cancel; the dialect is shown as `SMB 3.1.1`.)*
  - SmbConfigUiState.kt, SmbConfigViewModel.kt, SmbConfigScreen.kt (stateless screen plus `SmbConfigRoute`).
  - User-facing error and status strings go in app/src/main/res/values/strings.xml.
  - Delete app/src/main/kotlin/com/modernsmbsync/viewmodel/SmbConfigViewModel.kt and app/src/main/kotlin/com/modernsmbsync/ui/screens/SmbConfigScreen.kt.
  - Make T049, T050 and T051 green.
- [X] T054 [US2] First add failing cases to app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt: Home server row → `smb_config`; back returns to `home`. Then add the server row to app/src/main/kotlin/com/modernsmbsync/ui/home/HomeViewModel.kt and HomeScreen.kt, and wire the `smb_config` route in app/src/main/kotlin/com/modernsmbsync/ui/navigation/AppNavHost.kt. Make these cases and T052 green. *(Done as: the home card is titled "Server" and shows `\\host\share` or "Server not configured".)*
- [X] T055 [US2] Manually validate quickstart.md E2 and E3 on the emulator against the Samba container. Record the results in specs/001-local-to-smb-copy/checklists/validation.md (create it with one row per E-scenario: date, API level, result). *(Done as: E2a–d and E3 passed on API 36 using a uiautomator script; the E3 `CONNECTED` log check waits for T070; API 24 is pending because no image is available.)*

**Checkpoint**: US1 and US2 work independently.

---

## Phase 5: User Story 3 — Select Remote SMB Folder (Priority: P1) 🎯 MVP part 3

**Goal**: The user browses the share's folders with a breadcrumb and an Up button, selects a
destination, and the selection persists (FR-010–012, FR-013 remote part).

**Independent Test**: With a saved US2 configuration against Samba `public` containing `a/b/c`:
1. Open → root shows `a`.
2. Navigate to `a/b` → breadcrumb `share › a › b`.
3. Up → `a`.
4. Select `a/b` → the home screen shows `\\host\public\a\b`.
5. Relaunch → it persists.
6. Stop the container while browsing → error plus Retry (US3 scenarios 1–5).

### Tests for User Story 3 (write first, observe FAIL) ⚠️

- [X] T056 [P] [US3] Write app/src/test/kotlin/com/modernsmbsync/ui/remotefolder/RemoteFolderViewModelTest.kt (Turbine, FakeSmbGateway, FakeSettingsRepository, FakeCredentialRepository):
  - With no saved configuration or password, it emits `NotConfigured`.
  - It opens one session and lists the root.
  - `Open(folder)` lists children and the breadcrumb is derived from splitting `path`.
  - `Up` at the root is disabled.
  - An empty folder emits the `Empty` state.
  - `TIMEOUT` or `NETWORK_UNREACHABLE` emit `Error(message)` with retry, which relists the same path (US3 scenario 5).
  - `Select` calls `SettingsRepository.saveRemotePath(path)` with the normalized path (FR-012).
  - The session is closed in `onCleared`.
- [X] T057 [P] [US3] Write the Compose test app/src/test/kotlin/com/modernsmbsync/ui/remotefolder/RemoteFolderScreenTest.kt:
  - Folder list items are clickable.
  - The breadcrumb segments are shown.
  - The Up button has a content description.
  - "Select this folder" emits `Select`.
  - The loading, empty and error-with-Retry states render.
- [X] T058 [P] [US3] Write the Samba-backed browse test app/src/test/kotlin/com/modernsmbsync/integration/samba/RemoteBrowseSambaTest.kt: `RemoteFolderViewModel` with the real `SmbjGateway` lists `a`, `a/b` and `a/b/c` created in the `public` share.
- [X] T059 [P] [US3] Add cases to app/src/test/kotlin/com/modernsmbsync/ui/home/HomeScreenTest.kt and a test in HomeViewModelServerTest.kt: the remote path is shown as `\\host\share\a\b`, and "Remote folder: share root" when `remotePath` is empty.

### Implementation for User Story 3

- [X] T060 [US3] *(Done as: error state is `Listing.Error(type)` resolved via `messageRes()`; extra `NavigateTo` event for breadcrumb taps; browsing starts at the share root; 10 s list timeout in the VM; dropped sessions map to `NETWORK_UNREACHABLE` in `SmbErrorMapper`/`SmbjSession`.)* Implement the remote-folder screen in app/src/main/kotlin/com/modernsmbsync/ui/remotefolder/:
  - RemoteFolderUiState.kt, RemoteFolderViewModel.kt, RemoteFolderScreen.kt.
  - The folder list is a `LazyColumn` with `key = { it.path }` (SC-011; must scroll 2,000 entries smoothly, quickstart E16).
  - Delete app/src/main/kotlin/com/modernsmbsync/viewmodel/RemoteFolderViewModel.kt and app/src/main/kotlin/com/modernsmbsync/ui/screens/RemoteFolderScreen.kt.
  - Make T056, T057 and T058 green.
- [X] T061 [US3] *(Done as: Home remote card shows the full path or "Share root"; the server card omits `remotePath`; SmbConfig Save always opens `remote_folder` with `popUpTo(home)`.)* First add failing cases to app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt: Home → `remote_folder`; SmbConfig Save → `remote_folder`; "Select this folder" pops back to `home`; `remote_folder` is not reachable without a saved config. Then wire the `remote_folder` route (from Home and from SmbConfig after Save) in app/src/main/kotlin/com/modernsmbsync/ui/navigation/AppNavHost.kt, and show the remote path in app/src/main/kotlin/com/modernsmbsync/ui/home/HomeScreen.kt. Make T059 green. Delete the now-empty app/src/main/kotlin/com/modernsmbsync/viewmodel/ and app/src/main/kotlin/com/modernsmbsync/ui/screens/ directories.

**Checkpoint**: US1–US3 are complete. Configuration flows work end to end without copying.

---

## Phase 6: User Story 4 — Initiate File Copy Operation (Priority: P1) 🎯 MVP completion

**Goal**: "Copy Now" validates, confirms (count and size), and copies all files recursively in an
unattended `dataSync` foreground service. It uses `.part` upload, size verification and a rename
without overwrite; it skips existing files, sanitizes names and resolves collisions, retries with
a 30 s cap, stops on disk full, and detects interrupted runs. Progress, summary and filterable,
exportable logs are shown (FR-014a–FR-037, SC-002, SC-004–SC-010, SC-012, SC-014).

**Independent Test**: quickstart.md E1, E2b, E4–E14 and E16 on API 24 and API 36; E15 on one physical
device.

### Tests for the domain building blocks (write first, observe FAIL) ⚠️

- [X] T062 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/naming/FileNameSanitizerTest.kt (copy the `sanitizeFilename` cases from T014 and delete them there). Cases (research.md R9 verbatim):
  - "replace `\ / : * ? " < > |` and control chars (0x00–0x1F) with `_`".
  - "trim trailing dots and spaces".
  - "prefix Windows reserved base names (`CON`, `PRN`, `AUX`, `NUL`, `COM1–9`, `LPT1–9`) with `_`".
  - "truncate a component to 255 UTF-16 code units keeping the extension".
  - Unicode names stay unchanged.
- [X] T063 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/naming/CollisionResolverTest.kt: *(Done as: names that need no change are claimed first, so a clean name is never renamed for a sanitized one; the rest follow in sorted order.)*
  - Entries are processed in sorted original-name order.
  - The first claimant keeps the sanitized name; later ones get `_1`, `_2` before the extension.
  - A suffix already claimed in the directory is skipped, compared case-insensitively.
  - Directory names are handled the same way.
  - A source name ending in `.smbsync.part` gets an appended `_` (`x.smbsync.part_`).
  - Two runs over the same input give the identical mapping (FR-036).
- [X] T064 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/retry/RetryPolicyTest.kt (seeded `Random`): *(Done as: `UNKNOWN` also counts as transient, bounded by the 5-attempt limit.)*
  - Base delays 1 s, 2 s, 4 s, 8 s, 16 s, then 30 s capped.
  - Jitter stays within ±20% and the result never exceeds `maxDelayMs = 30_000`.
  - `maxAttemptsPerFile == 5`.
  - `isTransient` is true for TIMEOUT, NETWORK_UNREACHABLE, `SocketTimeoutException`, `ConnectException` and `TransportException`, and false for ACCESS_DENIED, AUTHENTICATION_FAILED, PATH_NOT_FOUND and DISK_FULL (research.md R5).
- [X] T065 [P] [US4] Write the Robolectric test app/src/test/kotlin/com/modernsmbsync/data/db/OperationRepositoryContract.kt plus RoomOperationRepositoryTest.kt and FakeOperationRepositoryTest.kt: *(Done as: Room and fake subclasses live in RoomRepositoriesTest.kt and FakeRepositoriesTest.kt.)*
  - `start` → `latest()` emits RUNNING.
  - `updateCounters` and `finish` persist the counters and status.
  - `markRunningAsInterrupted(now)` turns every RUNNING row into INTERRUPTED with `finishedAtEpochMs = now` and returns those rows.
  - `recent(limit)` is ordered newest first.
  - `pruneKeepingLatest(20)` deletes older operations, and their log rows cascade.
- [X] T066 [P] [US4] Write the Robolectric test app/src/test/kotlin/com/modernsmbsync/data/db/LogRepositoryContract.kt plus RoomLogRepositoryTest.kt and FakeLogRepositoryTest.kt: *(Done as: export line `<time> <SEVERITY> <ACTION> <path or -> - <message>`.)*
  - `entries(opId, severities)` returns only the requested severities, ascending by timestamp.
  - `export` writes exactly one line per entry in the format `2026-11-29T10:15:02Z INFO COPIED Photos/a.jpg - Copied (2.1 MB)` (ISO-8601 UTC, severity, action, path or `-`, message).
- [X] T067 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/OperationLoggerTest.kt (FakeLogRepository, test dispatcher, FakeClock):
  - Batches up to 100 entries or 1 s of virtual time.
  - `flush()` writes the remainder.
  - Entries logged during cancellation are still written (`NonCancellable` finalization).
- [X] T068 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/RemoteScannerTest.kt (FakeSmbGateway):
  - Every `*.smbsync.part` in the target tree is deleted, with one INFO `PART_FILE_REMOVED` each (FR-035).
  - The returned index contains every other file path and is case-insensitive.
  - A missing target folder gives an empty index.
- [X] T069 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/TransferPlannerTest.kt:
  - Sanitizer and resolver are applied per directory level.
  - `remoteRelativePath` is correct for nested folders (FR-016).
  - Every changed name sets `renamed = true` and logs a WARNING `RENAMED` "original → final".
  - `alreadyExists` is true when the index contains the final path.
  - The order is deterministic depth-first.
  - 10,000 planned files stay under 5 MB retained size, measured via `Runtime` before/after with GC (SC-002 guard).

### Tests for the copy engine (write first, observe FAIL) ⚠️

Each test maps to a numbered behavior in contracts/service-interfaces.md › CopyEngine. All use the
fakes, `StandardTestDispatcher` and `FakeClock`.

- [X] T070 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEngineHappyPathTest.kt for behaviors 1, 2, 3, 4, 5, 11 and 12: *(Done as: progress `totalBytes` counts only the files to upload, so skipped files do not distort the ETA.)*
  - A RUNNING row is created.
  - `CONNECTED` is logged with the dialect, signing and encryption state.
  - `.part` files are cleaned.
  - Every file goes `.smbsync.part` → size check → rename, then COPIED INFO, in that call order, asserted on the FakeSmbGateway call log.
  - Nested paths are mirrored.
  - Existing files are SKIPPED INFO "already exists".
  - The final status is COMPLETED and `copied + skipped + failed == total`.
  - `onProgress` is called at most every 250 ms plus at each phase change.
  - `etaSeconds` follows data-model.md › CopyProgress: "`(totalBytes - bytesTransferred) / bytesPerSecond`, rounded up", `null` when `bytesPerSecond == 0`, outside `COPYING`, and during the first 3 s of `COPYING` (constitution IV).
- [X] T071 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEngineRetryTest.kt for behaviors 6 and 7:
  - A transient failure succeeds on attempt 3, with WARNING `RETRYING` logged twice.
  - After 5 attempts the file is FAILED ERROR and the engine continues.
  - `FakeNetworkMonitor` going offline mid-file puts the phase into WAITING_FOR_NETWORK, logs ERROR once and consumes no attempts.
  - Going online resumes within 30 s of virtual time, even when the next backoff tick is later (SC-008).
  - No duplicate uploads of completed files (FR-032).
- [X] T072 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEngineFailureTest.kt for behaviors 2 (failure), 5 (verification), 8 and 9:
  - **Session failure**: authentication failure at session open fails fast: CRITICAL, every file FAILED with the reason without any upload attempt, and status COMPLETED_WITH_ERRORS.
  - **Auth expiry mid-run** (spec edge case "credentials expire", contract behavior 8): AUTHENTICATION_FAILED on file 2 of 4 gives FAILED ERROR "authentication error" for that file; files 3 and 4 are still attempted.
  - **Size mismatch**: the `.part` is deleted, ERROR is logged, the file is retried, and after 5 mismatches it is FAILED.
  - **Rename target exists**: the `.part` is deleted and the file is SKIPPED INFO.
  - **Per-file errors**: ACCESS_DENIED on one file gives FAILED ERROR while the others are COPIED (SC-007).
  - **Disk full**:
    - DISK_FULL on file 2 of 5 deletes its `.part` and logs CRITICAL "Remote share is full".
    - Files 2–5 are FAILED "insufficient space".
    - The status is STOPPED_DISK_FULL and no further uploads are attempted.
  - **SC-006**: zero `.part` files and no final-named partial file remain in FakeSmbGateway after every scenario.
- [X] T073 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEngineCancellationTest.kt for behavior 10: *(Done as: also covers the time-limit cause `CopyTimeLimitException` → CRITICAL.)*
  - Cancelling the job mid-upload deletes the current `.part` and gives status INTERRUPTED.
  - The final log entries and the `finish()` call happen despite cancellation.
  - `CopyRequest.credential` is wiped afterwards.
- [X] T074 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEngineScaleTest.kt for behavior 14 / SC-002: 1,000 and 10,000 small files through the fakes complete, and the retained heap after GC grows by less than 10 MB between the 1,000- and 10,000-file runs. *(Done as: retained heap measured after each run with fresh fakes; the plan-size bound is in TransferPlannerTest.)*
- [X] T075 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/security/LogRedactionTest.kt for behavior 13 / FR-008 with the canary password `CANARY-pw-7f3a`. Run happy, retry, failure, disk-full and cancellation scenarios, then assert the canary appears in none of: *(Done in batches B and C; now a Robolectric test so the `CopyNotifications` progress and completion texts are checked too.)*
  - any `OperationLogEntry.message`
  - any `CopyProgress` field
  - any exception message surfaced by the engine
  - the `LogRepository.export` output
  - the `CopyNotifications` texts (from T086)
- [X] T076 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyStateHolderTest.kt and InterruptedOperationDetectorTest.kt:
  - The holder exposes `progress`, `isRunning` and `lastResult` as `StateFlow`s.
  - The detector marks RUNNING rows INTERRUPTED, logs WARNING `OPERATION_INTERRUPTED` per row and starts no copy (FR-037).
- [X] T077 [P] [US4] Write the copy-flow Samba integration test app/src/test/kotlin/com/modernsmbsync/integration/samba/CopyEngineSambaTest.kt (real `SmbjGateway`, FakeLocalFileRepository backed by temp files): *(Done as: in-memory FakeLocalFileRepository instead of temp files.)*
  - 50 nested files copied to `public`.
  - A second run skips all 50.
  - A leftover `.part` placed beforehand is removed.
  - A size-verified copy to `encrypted` works.

### Implementation of the domain and data layers

- [X] T078 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/naming/FileNameSanitizer.kt and CollisionResolver.kt as pure Kotlin. Make T062 and T063 green.
- [X] T079 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/retry/RetryPolicy.kt with the signature from contracts/service-interfaces.md (`maxAttemptsPerFile = 5`, `initialDelayMs = 1_000`, `maxDelayMs = 30_000`, `jitterRatio = 0.2`, injected `Random`). Make T064 green.
- [X] T080 [US4] Redefine Room schema v1 per data-model.md: *(Done as: log column `reason` renamed to `message`; the characterization test became OperationLogDaoTest.kt with a cascade case.)*
  - Add app/src/main/kotlin/com/modernsmbsync/data/db/CopyOperationEntity.kt (table `copy_operations`, PK `id`, `status` TEXT) and CopyOperationDao.kt.
  - Update OperationLogEntity.kt: table `operation_logs`, column `action`, a FK `operation_id` → `copy_operations.id` with `ON DELETE CASCADE`, and indexes `(operation_id, severity)` and `timestamp`.
  - Set `AppDatabase` version 1 with `exportSchema = true`, committing app/schemas/com.modernsmbsync.data.db.AppDatabase/1.json.
  - Do NOT use `fallbackToDestructiveMigration`.
  - Update T016 to the new columns, so it becomes OperationLogDaoTest.kt.
  - Debug installs must be cleared once (plan Complexity Tracking).
- [X] T081 [US4] Implement the operation and log repositories: *(Done as: shared `toExportLine()` in data/db/LogLineFormat.kt.)*
  - app/src/main/kotlin/com/modernsmbsync/data/db/OperationRepository.kt, RoomOperationRepository.kt, LogRepository.kt and RoomLogRepository.kt.
  - Fakes app/src/sharedTest/kotlin/com/modernsmbsync/fakes/FakeOperationRepository.kt and FakeLogRepository.kt.
  - Make T065 and T066 green.
  - Depends on T080.
- [X] T082 [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/copy/OperationLogger.kt (batching 100 entries / 1 s, `flush()` inside `withContext(NonCancellable)`). Make T067 green. *(Done as: `log()` is non-suspending so it works in cancelled coroutines; the 1 s timer runs on an injected scope.)*
- [X] T083 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/copy/RemoteScanner.kt and TransferPlanner.kt. Make T068 and T069 green. Depends on T078, T082. *(Done as: `RemoteIndex` lives in RemoteScanner.kt and indexes files only.)*
- [X] T084 [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/copy/CopyEngine.kt and CopyRequest.kt per contracts/service-interfaces.md behaviors 1–14: *(Done as: new LogActions CONNECTION_FAILED, SOURCE_UNREADABLE and DISK_FULL for operation-level CRITICAL entries; connect and target-scan failures at start fail fast without retries; a transiently failed upload keeps its `.part` because the retry overwrites it; the network wait is `withTimeoutOrNull(backoff) { isOnline.first { it } }`; `displayDialect` moved to domain/model.)*
  - Transfer files sequentially, streaming through a single 1 MiB buffer.
  - Wait with `merge(network.isOnline.filter { it }, backoffTimer)`.
  - Write counters every 50 files.
  - Run finalization in `withContext(NonCancellable)`.
  - Make T070, T071, T072, T073, T074, T075 (engine parts) and T077 green.
  - Depends on T079, T081, T083.
- [X] T085 [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/copy/CopyStateHolder.kt and InterruptedOperationDetector.kt, and run the detector from `ModernSmbSyncApp.onCreate` on an application-scoped `CoroutineScope(SupervisorJob() + dispatchers.io)` owned by `AppContainer`. Register all new US4 dependencies in app/src/main/kotlin/com/modernsmbsync/AppContainer.kt. Make T076 green. *(Done as: `CopyStateHolder` adds `tryStart()`, `update()` and `finish()`.)*

### Foreground service & notifications (research.md R3)

- [X] T086 [P] [US4] Write the Robolectric test app/src/test/kotlin/com/modernsmbsync/service/CopyNotificationsTest.kt: *(Done as specified; the throttle posts the newest skipped update when the 500 ms window ends.)*
  - Channels `copy_progress` (LOW, no sound) and `copy_result` (DEFAULT) exist on API 26+.
  - The progress text has the exact format "Copying 37/120 · Photos/2024/a.jpg · 42%" with a determinate bar.
  - The waiting state reads "Waiting for network…" and retrying reads "Retrying (2/5)…".
  - Completion has three variants, each tapping open `summary/{operationId}`:
    - Success (`COMPLETED`): "Copy complete: copied 118, skipped 2 · 1.2 GB · 4 min".
    - Partial success (`COMPLETED_WITH_ERRORS`): "Copied 110, skipped 8, failed 2 · 1.2 GB · 4 min" with the warning icon.
    - Failure (`STOPPED_DISK_FULL`, or `COMPLETED_WITH_ERRORS` with `copied == 0 && failed > 0`): "Copy failed: server disk full" / "Copy failed: 120 files failed" with the error icon.
  - The interrupted text reads "Copy was interrupted. Tap to review."
  - When `POST_NOTIFICATIONS` is denied on API 33+, posting is skipped without an exception.
  - Updates are throttled to at most one per 500 ms.
- [X] T087 [P] [US4] Write the Robolectric test app/src/test/kotlin/com/modernsmbsync/service/WakeLockHolderTest.kt (`ShadowPowerManager`): a `PARTIAL_WAKE_LOCK` with tag `ModernSmbSync:copy` is held only inside `withWakeLock { }`, is released after a normal return and after an exception, and uses a 6 h safety timeout. *(Done; the 6 h timeout is checked by advancing the main looper clock, the level via `mFlags`.)*
- [X] T088 [US4] Write the device test app/src/androidTest/kotlin/com/modernsmbsync/service/CopyServiceTest.kt (engine replaced via an `AppContainer` test override with a controllable fake): *(Done as: the real `CopyEngine` over the shared fakes, with uploads gated by a latch in `FakeSmbGateway.beforeUpload` instead of a replaced engine. `CopyService.current` exposes the running instance. Green on API 36; the API 24 run is pending (no image).)*
  - The service runs in the foreground with type `dataSync`.
  - `onStartCommand` returns `START_NOT_STICKY`.
  - A second start while running is ignored.
  - The wake lock is released after completion.
  - On API 35+, a direct `onTimeout(startId, FOREGROUND_SERVICE_TYPE_DATA_SYNC)` call gives status INTERRUPTED with CRITICAL "Android time limit reached", then the service stops.
  - The completion notification is posted.
  - Runs on API 24 and API 36.
- [X] T089 [US4] Update the manifest permissions and service in app/src/main/AndroidManifest.xml: *(Done; lint reports no FGS permission issue and the baseline entry `ForegroundServicePermission` is gone.)*
  - Ensure exactly these permissions (FR-033): `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` (new), `POST_NOTIFICATIONS`.
  - Re-add `<service android:name=".service.CopyService" android:exported="false" android:foregroundServiceType="dataSync" />`.
  - Add a lint check run `./gradlew lintDebug` confirming no missing-FGS-permission errors.
- [X] T090 [US4] Implement the service layer: *(Done; notifications open MainActivity with the extra `CopyNotifications.EXTRA_ROUTE` (handled in T099). A missing password is sent as an empty credential.)*
  - app/src/main/kotlin/com/modernsmbsync/service/CopyNotifications.kt and WakeLockHolder.kt.
  - CopyService.kt:
    - `CopyService.start(context, operationId)` via `ContextCompat.startForegroundService`.
    - `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_DATA_SYNC)` inside `onStartCommand`.
    - A scope with `SupervisorJob() + dispatchers.io`, cancelled in `onDestroy`.
    - `onTimeout` cancels the engine.
    - `stopForeground(STOP_FOREGROUND_DETACH)` and the completion notification at the end.
  - Make T086, T087 and T088 green, plus the notification part of T075 (no canary in any `CopyNotifications` text).
  - Depends on T084, T085, T089.

### UI: Home Copy Now, Progress, Summary, Logs (contracts/ui-contracts.md)

- [X] T091 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/ui/home/HomeViewModelCopyTest.kt (FakeNetworkMonitor, fakes) and add Copy Now cases to HomeScreenTest.kt:
  - **Validation before copy** (FR-022): `canCopy` is false with the listed reasons when the folder permission is missing, the configuration is missing, no password is stored, or the device is offline.
  - **Server pre-flight** (FR-022, ui-contracts › HomeScreen): when the local checks pass, Copy Now first shows a progress indicator, calls `SmbGateway.open(...)` and `listFolders(remotePath)` on FakeSmbGateway, then closes the session.
    - AUTHENTICATION_FAILED, SHARE_NOT_FOUND, NETWORK_UNREACHABLE and TIMEOUT each show their typed message, and no copy starts.
    - A missing remote folder (`PATH_NOT_FOUND`) shows "Remote folder not found" and no copy starts.
    - A gateway that never answers gives TIMEOUT at exactly 10 s of virtual time.
    - Success proceeds to the confirmation dialog, and the session is closed in every case.
  - **Empty folder**: an empty local folder shows exactly "No files found in selected folder or subfolders. Please select a different folder or add files." and does not start.
  - **Confirmation**: a valid state shows a dialog with the recursive file count and total size (FR-014a), and Confirm emits `StartCopy(operationId)`.
  - **Notification permission** (API 33+): when `POST_NOTIFICATIONS` is undecided, the in-app rationale appears first, then the system request. On denial the copy still starts and an inline note is shown (quickstart E13).
  - **Running**: while `isRunning`, the button reads "Copy in progress" and navigates to `copy_progress`.
  - **Interrupted**: a latest operation with status INTERRUPTED shows the banner "Last copy was interrupted" with a link to its log (FR-037).
- [X] T092 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/ui/progress/CopyProgressViewModelTest.kt and CopyProgressScreenTest.kt:
  - Shows the phase label, current file, `processed/total`, percent, bytes, speed (`bytesPerSecond`), ETA ("about 4 min left", or "Calculating…" while `etaSeconds == null`) and the "Waiting for network…" state.
  - There is no cancel button.
  - When `lastResult` is set, it navigates to `summary/{operationId}` (FR-015, FR-031).
- [X] T093 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/ui/summary/SummaryViewModelTest.kt and SummaryScreenTest.kt:
  - Shows copied, skipped and failed counts, bytes and duration (FR-027).
  - Status texts are specific for COMPLETED, COMPLETED_WITH_ERRORS, STOPPED_DISK_FULL ("Stopped: remote share is full") and INTERRUPTED.
  - "View logs" navigates to `logs/{operationId}`.
- [X] T094 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/ui/logs/LogViewerViewModelTest.kt and LogViewerScreenTest.kt: *(Done; the row-label check uses the `log_severity_<id>` tag because the filter chip shows the same text.)*
  - All four severities are selected by default; toggling chips filters the list (FR-029, SC-009).
  - Each row shows a severity chip with a text label (not color-only), the time, path and message.
  - Export emits `CreateDocument` with the default name `smbsync-log-<yyyyMMdd-HHmm>.txt` from FakeClock, writes via `LogRepository.export` and shows a success or failure snackbar.
- [X] T095 [US4] Implement the Copy Now flow in app/src/main/kotlin/com/modernsmbsync/ui/home/HomeViewModel.kt and HomeScreen.kt: validation, server pre-flight (wrapped in `withTimeout(10_000)`; the session is closed via `use {}`/`finally`), confirmation dialog, notification-permission flow via `rememberLauncherForActivityResult(RequestPermission())`, `CopyService.start`, and the interrupted banner. Make T091 green. *(Done as: Home asks `CopyStateHolder.request(id)` before `CopyService.start`, so the progress screen never jumps to an older summary. An empty folder fails before contacting the server. The Copy Now section sits in a fixed bottom bar; the last-copy/interrupted card sits at the top. The rationale dialog is shown once per screen session while POST_NOTIFICATIONS is missing (API 33+); a denial still starts the copy. `FakeSmbGateway.openSessions` proves the pre-flight closes its session. Home and nav Compose tests run at `w411dp-h891dp`.)*
- [X] T096 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/ui/progress/CopyProgressUiState.kt, CopyProgressViewModel.kt and CopyProgressScreen.kt. Make T092 green. *(Done; percent is byte-based like the notification. The view navigates once `lastResult.id == requestedId` and the run has stopped.)*
- [X] T097 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/ui/summary/SummaryUiState.kt, SummaryViewModel.kt and SummaryScreen.kt. Make T093 green. *(Done; backed by the new `OperationRepository.observe(id)`.)*
- [X] T098 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/ui/logs/LogViewerUiState.kt, LogViewerViewModel.kt and LogViewerScreen.kt (export via `rememberLauncherForActivityResult(CreateDocument("text/plain"))`; the entry list is a `LazyColumn` with `key = { it.id }`, and timestamps are formatted in the ViewModel, not during composition, per SC-011 and quickstart E16). Make T094 and the export parts of T075 green.
- [X] T099 [US4] Wire the routes `copy_progress`, `summary/{operationId}` and `logs/{operationId}` in app/src/main/kotlin/com/modernsmbsync/ui/navigation/AppNavHost.kt, and route the completion and interrupted notification `PendingIntent`s through MainActivity.kt to `summary/{operationId}`. First add failing cases to app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt (created in T037): Copy Now → confirm → progress → summary → logs; a notification intent opens `summary/{operationId}`; the back stack is correct. *(Done; MainActivity passes `EXTRA_ROUTE` from onCreate/onNewIntent to `AppNavHost(externalRoute)`, which only accepts `copy_progress`, `summary/…` and `logs/…` and navigates with `popUpTo(home)`.)*

**Checkpoint**: The full MVP (US1–US4) works end to end and unattended.

---

## Phase 7: Polish & Cross-Cutting Concerns

- [X] T101 [P] Add R8 keep rules to app/proguard-rules.pro for `com.hierynomus.**`, `net.engio.mbassy.**` (reflection-based event bus) and the Bouncy Castle classes smbj uses, plus `-dontwarn` for the optional `org.slf4j.impl.**`. Verify with `./gradlew assembleRelease` and by running app/src/androidTest/kotlin/com/modernsmbsync/smoke/SmbjSmokeTest.kt against a minified build: add a `minifiedDebug` build type (`initWith(debug)`, `isMinifyEnabled = true`, same proguard files as release, debug signing), set `testBuildType = "minifiedDebug"` only via the Gradle property `-PtestMinified`, and run `./gradlew connectedMinifiedDebugAndroidTest -PtestMinified -Pandroid.testInstrumentationRunnerArguments.class=com.modernsmbsync.smoke.SmbjSmokeTest`. *(Done as: the blanket Bouncy Castle `-keep` was dropped, because smbj calls the lightweight crypto API directly and R8 traces it; release APK 11.0 → 8.8 MB. The minifiedDebug build needs two extra rule files: app/proguard-test-rules.pro (`-dontwarn` for MockK/ByteBuddy JVM-only classes in the test APK) and app/proguard-minified-debug-rules.pro (keeps kotlin/kotlinx.coroutines, which the test APK shares with the app; never used in release). Smoke test passed on API 36 with `-PsmbTestPort=1445`.)*
- [X] T109 [US4] Preserve the source last-modified time on copied files (FR-038, found in device testing 2026-11-29). Test first: a Samba test in SmbjGatewaySambaTest (uploaded file's LastWriteTime equals the given time) and a CopyEngine unit test with FakeSmbGateway (the source file's lastModified is passed to the gateway; 0/unknown leaves the server time). Then: read `DocumentsContract.Document.COLUMN_LAST_MODIFIED` in the local scan, carry it on the source entry, and set `FileBasicInformation.LastWriteTime` on the `.part` before closing it (before the final rename) in SmbjSession; a failure to set the time is logged as WARNING, not a failed file. Recheck E1 on the phone (`ls -l --time-style=full-iso` on the server). *(Done as: a separate `SmbSession.setLastModified` on the `.part` after the write handle is closed and the size is checked, before the rename, because a server may bump the time when the write handle closes; contract test covers fake + Samba; WARNING action `TIMESTAMP_NOT_SET`; SAF scan test on API 36. Phone recheck of E1 pending.)*
- [X] T103 Run `./gradlew koverVerify`. If `domain/` or `data/smb/` is under 80% line coverage, add the missing tests (test-first for any behavior found untested). *(Done: `koverVerify` and `koverVerifyCritical` pass; `koverLogCritical` reports 95.5% line coverage for domain/ + data/smb/ with unit and Samba tests, so no tests were added.)*
- [X] T104 [P] Update README.md: requirements (JDK 17, SDK 37), build and test commands (the quickstart.md commands), the Samba test setup (testing/samba/README.md), a permissions explanation (FR-033: why each is needed, notification denial behavior), and the known limits (no auto-resume, Android 15+ 6 h data-sync limit). *(Done as: full rewrite; the old README described the abandoned Java/jcifs-ng plan.)*
- [x] T105 [P] (Done early, before implementation, to resolve analyze finding C3; constitution is now v2.0.1.) Amend .specify/memory/constitution.md as a PATCH (2.0.0 → 2.0.1): change Technical Context "currently jcifs-ng" to "currently smbj (Apache 2.0, SMB 2.0.2–3.1.1)", replace the Performance Benchmarks item "UI responsiveness: 60fps during browsing and copy operations" with the testable wording of spec SC-011 (lists of 2,000 entries scroll without visible stutter; no disk or network access on the main thread, enforced by StrictMode in debug builds), set Last Amended to the change date, and remove the Sync Impact Report HTML comment after recording the change in the commit message.
- [X] T107 Perform the security review of the critical paths (constitution Review Requirements › critical path code; Security Standards; OWASP Mobile Top 10). Record each check with pass/fail and evidence (file:line or test name) in specs/001-local-to-smb-copy/checklists/security-review.md:
  - **Credential storage** (FR-007, SC-013): the password exists only as Keystore AES-256-GCM ciphertext in DataStore; there is no plaintext copy in SharedPreferences, Room, `SavedStateHandle`, Intent extras or `toString()`; the legacy EncryptedSharedPreferences entries are deleted after migration.
  - **Backup exclusion**: on an API 31+ emulator and an API 24–30 emulator, `adb shell bmgr backupnow com.modernsmbsync` followed by inspection of the backup set shows that the credential file is absent.
  - **No leakage** (FR-008): grep the app logcat, the Room log table, exported log files and crash/ANR output after quickstart E1–E16 for the canary password from T051/T075; zero hits. Confirm that smbj/slf4j logging cannot emit the password.
  - **Input validation**: hostname, share name, remote path and local file names reject or sanitize `..`, absolute paths, control characters and reserved SMB characters (cross-check T014, T062 and the US2 form validation); a hostile server folder name such as `../x` cannot escape the selected remote folder.
  - **Network** (constitution Principle II): the smbj config offers only SMB2/3 dialects (no SMB1 is implemented, so there is no SMB1 test); encryption is requested; the `CONNECTED` log shows the dialect, signing and encryption against the Samba container; there is no cleartext HTTP (`usesCleartextTraffic` absent or false).
  - **Android surface**: the merged manifest (`app/build/intermediates/merged_manifests`) has only the FR-033 permissions; every component except the launcher activity is `exported="false"`; no `PendingIntent` is mutable without need; release builds have `debuggable=false` and R8 enabled.
  - For every finding, first write a failing test, then fix it. Any unfixed finding blocks T108 unless the user accepts it explicitly in security-review.md.
  *(Done: F1, F3, F6 fixed test-first (b4cef48, fb97bf6); F2 (Compose password text visible to accessibility services) and F5 (no dependency scan, T106) accepted by the user; API 24–30 backup check deferred with T100.)*
- [X] T108 Run the final gate: `./gradlew spotlessCheck lintDebug testDebugUnitTest sambaTest koverVerify assembleDebug assembleRelease connectedDebugAndroidTest` (API 36). Confirm specs/001-local-to-smb-copy/checklists/validation.md lists the API 36 and physical-device scenarios as passed (API 24 and E15 are in the backlog with T100), then tick the Definition of Done in quickstart.md. *(Done 2026-11-30: full gate green on API 36 (20/20 device tests, sambaTest green); validation.md complete for API 36 and the phone; API 24 and E15 remain in backlog T100.)*

---

## Backlog (deferred)

Tasks moved out of this feature. They are not required for T108.

- [ ] T100 [US4] Run quickstart.md E1, E2b, E4–E14 and E16 on the API 24 and API 36 emulators against the Samba container, and E15 on one physical device. Record the results in specs/001-local-to-smb-copy/checklists/validation.md, fixing failures via new failing tests first. *(Partly done: all API 36 scenarios pass (E5 as a reserved-name variant, E6 scaled to 390 MB, E16 for reference only on a software-rendering emulator). E7 found a stale-handle bug, fixed in e79a068. Physical device (Samsung, API 37): E1, E4, E7 (Wi-Fi off and airplane mode), E9 and E16 pass; found and fixed an idle browser-session drop and a main-thread session close (599c1b7). Pending: API 24 (no emulator image) and E15.)* *(Moved to the backlog on 2026-11-30 at the user's request; not part of this feature's final gate.)*
- [ ] T102 Write app/src/test/kotlin/com/modernsmbsync/ui/AccessibilityTest.kt (Compose, Robolectric) for every screen: every icon-only button has a `contentDescription`, touch targets are at least 48 dp, there is no clipped text at font scale 2.0, light and dark themes render, and one tablet-size (`@Config(qualifiers = "w840dp-h1280dp")`) render per screen. Fix any findings in the screen files. *(Moved to the backlog on 2026-11-30 at the user's request; not part of this feature's final gate.)*
- [ ] T106 Add a known-vulnerability check for dependencies (constitution Security Standards › Dependencies; Review Requirements › third-party libraries):
  - Add the Gradle plugin `org.owasp.dependencycheck` 13.0.0 to gradle/libs.versions.toml and apply it in build.gradle.kts.
  - Configure it to scan `debugRuntimeClasspath` and `releaseRuntimeClasspath` only (not test or tooling configurations), with `failBuildOnCVSS = 7.0f`.
  - Read the NVD API key from the environment variable `NVD_API_KEY`; never commit it. The key is optional.
  - Run the check in GitHub Actions on a schedule (`.github/workflows/dependency-check.yml`, `on: schedule` daily or weekly, plus `workflow_dispatch`), not on every build. A scheduled run is not affected by the NVD rate limit, so no API key is required. If the repository secret `NVD_API_KEY` is set, pass it as an environment variable.
  - Record suppressions only in config/dependency-check-suppressions.xml, each with a justification comment and an expiry date.
  - Run `./gradlew dependencyCheckAnalyze`. Resolve every finding with CVSS ≥ 7 by upgrading the dependency, or suppress it with a justification. Pay particular attention to smbj, bcprov-jdk18on, mbassador and asn-one.
  - Document the command, the scheduled CI workflow and the optional `NVD_API_KEY` in README.md (T104).
  *(Moved to the backlog on 2026-11-30 at the user's request; not part of this feature's final gate.)*

---

## Dependencies & Execution Order

### Phase dependencies

```text
Phase 1 Setup ──► Phase 2 Foundational (Kotlin Migration Gate) ──► US1 ──► US2 ──► US3 ──► US4 ──► Phase 7 Polish
                                                                    └─ US1, US2, US3 can also run in parallel after Phase 2
```

- **Setup (Phase 1)**: no prerequisites.
- **Foundational (Phase 2)**: depends on Setup and **blocks all stories**. It ends with T038,
  which requires zero `.java` files.
- **US1, US2, US3**: each depends only on Phase 2. All three touch `ui/home/HomeScreen.kt`, so if
  they run in parallel, merge the home-card tasks (T047, T054, T061) sequentially.
- **US3**: functionally uses a saved US2 configuration in its manual test. Its automated tests use
  fakes and are independent.
- **US4**: depends on Phase 2. Its Home Copy Now task (T095) needs the home screen from US1–US3.
  The domain, data and service tasks of US4 can start right after Phase 2.
- **Polish**: after US4.

### Within each story

Tests come first and must be observed to fail. Then models/repositories → ViewModels → screens →
wiring → validation.

Tasks that combine a test and its implementation ("Write … observe it fail, then …", e.g. T012,
T020, T024, T025, T027, T028) MUST land as two commits: first the failing test (red evidence,
message prefix `test(red):`), then the implementation that makes it green. This keeps the
constitution's "test tasks precede implementation" rule reviewable without splitting the task.

### Key task-level dependencies

| Task | Depends on |
|---|---|
| T021 | T020, T018 |
| T026 | T024, T025, T021 |
| T035 | T033, T026 |
| T038 | all Phase 2 tasks |
| T081 | T080 |
| T084 | T079, T081, T083 |
| T090 | T084, T085, T089 |
| T095 | T047, T054, T061, T090 |

---

## Parallel Execution Examples

**Phase 1** (after T004): T006, T007, T008 and T009 together.

**Phase 2**:
- Characterization: T014, T015, T016 and T017 together.
- Then T024, T025, T027, T028 and T030 together.

**US1**: write T039, T040, T041, T042 and T043 together,
then implement T045, then T046 and T047.

**US2**: T049, T050, T051 and T052 together.

**US3**: T056, T057, T058 and T059 together.

**US4**:
- All domain tests together (T062, T063, T064, T065, T066,
  T067, T068, T069).
- Then the engine tests together (T070, T071, T072, T073,
  T074, T075, T076).
- T086 and T087 together.
- UI tests together (T091, T092, T093, T094).
- UI implementations T096, T097 and T098 together.

---

## Implementation Strategy

### MVP scope

All four user stories are P1, and the MVP (constitution Principle V: "a single local→SMB copy with
folder selection and credentials") requires **US1–US4**. Each story still ends in a working app
build that can be demonstrated:
1. **Phase 1 + 2** → the same app on the modern toolchain, all Kotlin, smbj.
2. **+ US1** → local folder selection.
3. **+ US2** → server configuration with a real connection test.
4. **+ US3** → remote folder browse → configuration complete.
5. **+ US4** → copying, which completes the MVP (validate with quickstart.md E1–E16).
6. **Polish** → release-ready.

### Rules while implementing

- Red → Green → Refactor for every task pair. Commit after each green task.
- Never weaken a test to make it pass. A spec change goes through `/speckit-clarify` or
  `/speckit-specify` first.
- Keep the app building after every task (`./gradlew assembleDebug testDebugUnitTest`).
- Out of scope: automatic resume (separate story), SMBSync2 config import (separate story),
  change detection, parallel transfers, a cancel button and scheduling.
