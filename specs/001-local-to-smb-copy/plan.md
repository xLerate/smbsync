# Implementation Plan: Local to SMB File Copy (MVP)

**Branch**: `001-local-to-smb-copy` | **Date**: 2026-11-29 | **Spec**: [spec.md](spec.md)
**Input**: Feature specification from `/specs/001-local-to-smb-copy/spec.md` (incl. Clarifications 2026-11-29)

**Note**: This plan replaces the 2025 Java-21 plan, which is superseded by constitution v2.0.0.

## Summary

The feature copies all files from a user-selected local folder (SAF, recursive) to a
user-selected folder on an SMB2/SMB3 share. The copy runs fully unattended in a `dataSync`
foreground service, with structured, filterable and exportable logs.

The technical approach:
- Kotlin-only codebase with coroutines/Flow, Compose + Material 3, MVVM + repositories, and
  manual dependency injection.
- **smbj** replaces jcifs-ng as the SMB client: SMB 2.0.2–3.1.1, encryption when available, no
  SMB1 code.
- Each file is uploaded as `<name>.smbsync.part`, its size is verified, and it is renamed
  without overwriting. Files are skipped by final name. Sanitized names are deterministic and
  collisions get suffixes.
- Retry backoff is capped at 30 s, with immediate resume on the connectivity callback.
- Disk full stops the operation. Process death is detected at the next start and the operation
  is marked "interrupted".
- Development is strictly test-first:
  - JVM unit tests with fakes
  - Robolectric for Room, DataStore and Compose
  - Samba-container contract tests for the SMB adapter
  - instrumented tests for SAF and the foreground service

The existing ~2.6k LOC of Java goes through the Kotlin Migration Gate first.

## Technical Context

**Language/Version**: Kotlin 2.4.21 (KGP + Compose compiler plugin), JVM target 17. No Java sources after Phase A.
**Primary Dependencies**:
- AGP 9.5.0 / Gradle 9.6.0 (Kotlin DSL + `libs.versions.toml`)
- Compose BOM 2026.11.01 (Material 3)
- Navigation Compose 2.10.1
- Lifecycle (ViewModel, `collectAsStateWithLifecycle`)
- Room 2.8.5 (KSP 2.3.14)
- DataStore Preferences 1.3.0
- DocumentFile 1.1.0
- kotlinx-coroutines
- `com.hierynomus:smbj:0.15.0` (+ bcprov-jdk18on)
- core library desugaring

See [research.md](research.md) R1, R12.

**Storage**:
- Preferences DataStore for settings (no SharedPreferences).
- The password is encrypted with an Android Keystore AES-256-GCM key and stored in a separate
  DataStore file that is excluded from backup (R2).
- Room for the `copy_operations` and `operation_logs` tables.

**Testing**:
- JUnit 4, kotlinx-coroutines-test, Turbine, MockK (fakes preferred)
- Robolectric 4.18.1
- Compose UI test
- Testcontainers + Samba (`sambaTest`)
- AndroidX Test/UiAutomator (instrumented)
- Kover coverage gate (>80% on `domain/` and `data/smb/`)
- Spotless/ktlint
- Android Lint

See R11.

**Target Platform**: Android with minSdk 24 (the lowest AndroidX/Compose supports), targetSdk 36 (Google Play requirement), compileSdk 37.
**Project Type**: mobile-app (single Gradle module `:app`)
**Performance Goals**:
- Smooth UI (SC-011): lists with 2,000 entries scroll without visible stutter, and no I/O runs on
  the main thread. Debug builds enable StrictMode to detect main-thread disk access; network on
  the main thread is already blocked by the platform. Checked manually in quickstart E16.
- Cold start under 2 s.
- Throughput is bounded by the link: sequential transfer with a 1 MiB buffer.
- Test Connection answers in 10 s or less (SC-003).
- Resume within 30 s of connectivity returning (SC-008).

**Constraints**:
- Unattended operation with no prompts during a copy (SC-004).
- Flat memory for 1000+ files (SC-002).
- Battery drain under 10% per hour while transferring (SC-014).
- Never a partial file under a final name (SC-006).
- No credential in any log, notification or export (FR-008).
- FR-033 permission set only.
- `dataSync` FGS time limit (6 h per 24 h on API 35+).

**Scale/Scope**:
- 7 screens.
- About 15 production classes outside the UI.
- Single user and device.
- Validated with 1,500 files and 2 GB transfers.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-checked after Phase 1 design. Constitution v2.0.0.*

| Principle | Gate | Pre-research | Post-design | Evidence |
|-----------|------|--------------|-------------|----------|
| I. Data Integrity | Size verified before success; no truncated final file; every file logged; tested | PASS | PASS | R6 `.part` + verify + no-overwrite rename; data-model FileOutcome invariants; engine contract items 5, 9–11; E8–E10 |
| II. Protocol Robustness | SMB2/3 only; prefer encryption/signing; bounded retry; explicit timeouts; negotiation logged | PASS (requires library change) | PASS | R1 smbj dialect list SMB 2.0.2–3.1.1 with encrypt-when-available; R5 (5 attempts, 30 s cap); timeouts 5/15/30 s plus 10 s test; `CONNECTED` log entry |
| III. Modern Android | Kotlin-only and readable; coroutines/Flow; Compose M3; DataStore/Room/Nav; SAF; minSdk 24, targetSdk current; correct FGS type; notification permission; Keystore | PASS, conditional on Phase A | PASS | R12 toolchain; R13 migration; R2 (no deprecated security-crypto); R3 `dataSync` + `onTimeout` + POST_NOTIFICATIONS; no GlobalScope, injected `AppDispatchers` |
| IV. Observability | Timestamped severity logs; actionable messages; export; progress; bytes/speed/ETA | PASS | PASS | data-model `OperationLogEntry`/`LogAction`; ui-contracts LogViewer + export (R14); `CopyProgress.bytesPerSecond` |
| V. MVP-First | Scope limited to spec 001; no speculative features; SMBSync2 reference only | PASS | PASS | No auto-resume, scheduling, change detection, parallel transfers or cancel button; WorkManager deferred to scheduled-sync spec |
| VI. Test-First | Tests before code for all layers incl. UI; deterministic unit tests; migration via characterization tests | PASS | PASS | R11 layer table; contracts define fake + real contract tests; Phase A characterization tests; tasks.md will order test tasks before implementation tasks |
| Security standards | Keystore credentials; no plaintext secrets; input validation; permission minimalism; maintained deps | PASS | PASS | R2, `SmbCredential` redacted `toString`, `LogRedactionTest`, `SmbConnectionValidator`, FR-033 manifest, removal of unmaintained jcifs-ng |
| Quality gates | ktlint/Spotless, Lint, tests, docs | PASS | PASS | quickstart commands; README update in DoD |

**Gate result**: PASS. There are no unjustified violations. One temporary state is tracked under
Complexity Tracking: Java sources remain in the repository until Phase A completes.

**Constitution follow-up (PATCH)**: Technical Context names "currently jcifs-ng". It needs a
PATCH amendment to "currently smbj" (decided 2026-11-29). This does not change a principle.

## Implementation Phases (input for /speckit-tasks)

Each phase leaves the app building and its tests green.

- **Phase A – Toolchain & Kotlin Migration Gate** (blocking):
  - Move to the Kotlin DSL and version catalog. Upgrade to AGP 9.5, Gradle 9.6, Kotlin 2.4,
    KSP, Compose BOM 2026.11.01, compileSdk 37, targetSdk 36, minSdk 24, JVM 17, desugaring.
  - Set up the test stack, Spotless, Kover and the Samba test image.
  - Write characterization tests for the Java models, utils, Room, DataStore and repositories.
  - Convert them to Kotlin (`suspend`/`Flow`).
  - Replace `SmbClient`/jcifs-ng with the smbj `SmbGateway`, driven by Samba contract tests.
  - Remove RxJava, Gson, security-crypto, JUnit5 and Mockito.
  - Done when zero `.java` files remain.
- **Phase B – US1–US3 hardening**: bring the existing Kotlin screens up to the UI contracts,
  test-first.
  - SAF permission loss handling.
  - Validation.
  - Typed errors and the 10 s test.
  - Password placeholder.
  - Remote browse errors and retry.
- **Phase C – US4 copy engine**, test-first with fakes:
  - Sanitizer and collision resolver.
  - RetryPolicy.
  - RemoteScanner with `.part` cleanup.
  - CopyEngine behaviors 1–14, including `CopyProgress.etaSeconds` and `PATH_NOT_FOUND` as a permanent per-file error.
  - OperationRepository and InterruptedOperationDetector.
  - Credential redaction tests.
- **Phase D – Foreground service & notifications**:
  - Manifest permissions (add `FOREGROUND_SERVICE_DATA_SYNC`).
  - The POST_NOTIFICATIONS flow.
  - CopyService with wake lock and `onTimeout`.
  - Notifications.
  - Instrumented tests.
- **Phase E – Progress, Summary, Log viewer & export UI**: Compose tests first.
  - Home Copy Now: local checks, then the server pre-flight (open + `listFolders(remotePath)`,
    10 s cap) before the confirmation dialog (FR-022).
  - Progress screen and notification with bytes, speed and ETA.
- **Phase F – Polish & validation**:
  - Accessibility and tablet checks: moved to the backlog (T102) on 2026-11-30.
  - R8 rules for smbj.
  - Quickstart E1–E16 on API 36 and a physical device; API 24 and E15 moved to the backlog (T100) on 2026-11-30.
  - README.
  - OWASP dependency-check (`dependencyCheckAnalyze`, CVSS ≥ 7 fails the build): moved to the backlog (T106) on 2026-11-30.
  - Security review recorded in checklists/security-review.md.
  - Constitution PATCH.

## Project Structure

### Documentation (this feature)

```text
specs/001-local-to-smb-copy/
├── plan.md                         # This file
├── research.md                     # Phase 0: decisions R1–R14
├── data-model.md                   # Phase 1: Kotlin domain + Room/DataStore model
├── quickstart.md                   # Phase 1: build, test, E2E validation guide
├── contracts/
│   ├── repository-interfaces.md    # Settings/Credential/LocalFile/SmbGateway/Operation/Log/Network
│   ├── service-interfaces.md       # CopyEngine, RetryPolicy, CopyService, notifications
│   └── ui-contracts.md             # Screens, states, navigation
├── checklists/requirements.md
└── tasks.md                        # Phase 2 (/speckit-tasks — to be regenerated)
```

### Source Code (repository root)

```text
build.gradle.kts, settings.gradle.kts, gradle/libs.versions.toml
testing/samba/                      # Dockerfile + smb.conf for sambaTest and manual testing
app/
├── build.gradle.kts
├── proguard-rules.pro              # smbj / mbassador / BouncyCastle keep rules
├── schemas/                        # Room exported schemas
└── src/
    ├── main/
    │   ├── AndroidManifest.xml
    │   ├── res/xml/                # data_extraction_rules.xml, backup_rules.xml
    │   └── kotlin/com/modernsmbsync/
    │       ├── ModernSmbSyncApp.kt          # Application; creates AppContainer; runs InterruptedOperationDetector
    │       ├── AppContainer.kt              # manual DI
    │       ├── MainActivity.kt
    │       ├── core/                        # AppDispatchers, Clock
    │       ├── domain/
    │       │   ├── model/                   # data-model.md types
    │       │   ├── naming/                  # FileNameSanitizer, CollisionResolver
    │       │   ├── retry/                   # RetryPolicy
    │       │   └── copy/                    # CopyEngine, RemoteScanner, TransferPlanner, CopyStateHolder,
    │       │                                # OperationLogger, InterruptedOperationDetector
    │       ├── data/
    │       │   ├── settings/                # SettingsRepository (DataStore)
    │       │   ├── credentials/             # CredentialRepository, KeystoreCipher
    │       │   ├── local/                   # LocalFileRepository (SAF/DocumentsContract)
    │       │   ├── smb/                     # SmbGateway, SmbjSession, SmbErrorMapper, SmbEndpointConfig
    │       │   ├── db/                      # AppDatabase, entities, DAOs, OperationRepository, LogRepository
    │       │   └── network/                 # NetworkMonitor
    │       ├── service/                     # CopyService, CopyNotifications, WakeLockHolder
    │       └── ui/
    │           ├── navigation/              # Routes, AppNavHost
    │           ├── theme/
    │           ├── home/  localfolder/  smbconfig/  remotefolder/
    │           └── progress/  summary/  logs/        # each: XScreen.kt, XViewModel.kt, XUiState.kt
    ├── sharedTest/kotlin/com/modernsmbsync/
    │   └── fakes/                           # FakeSmbGateway, FakeLocalFileRepository, FakeClock, … (JVM + device tests)
    ├── test/kotlin/com/modernsmbsync/
    │   ├── domain/ data/ ui/                # unit, Robolectric, Compose tests mirroring main
    │   └── integration/samba/               # sambaTest (Testcontainers)
    └── androidTest/kotlin/com/modernsmbsync/
        ├── saf/  service/  credentials/  core/  smoke/
```

**Structure Decision**:
- Single `:app` module. The packages separate `domain` (pure Kotlin, JVM-tested) from `data`
  (Android and smbj adapters) and `ui` (Compose, one package per screen).
- The `src/main/java` directory and the `java`/`kotlin` srcDirs split are removed after Phase A.
- Multi-module separation is deferred: it is not needed at about 5k LOC (Principle V).

## Complexity Tracking

| Item | Why needed | Simpler alternative rejected because |
|------|------------|--------------------------------------|
| Java sources remain until Phase A ends | Constitution allows finishing spec 001 only in Kotlin; Phase A is scheduled first and blocks all other phases | Rewriting from scratch would discard working, buildable code and the characterization evidence |
| Room DB v1 redefined (new `copy_operations` table, FK on logs) without a migration | App never released; there are no user databases | Writing a v1→v2 migration for unreleased debug data adds code with no user value. From the first release on, the constitution's migration rule applies |
| Additional third-party library smbj (+ Bouncy Castle) | No AndroidX SMB client exists; SMB2/3 + encryption required | jcifs-ng: unmaintained, SMB3 experimental. codelibs/jcifs: LGPL, carries SMB1 code (R1) |
| Debug-only `SMB_TEST_PORT` override | Instrumented tests reach Samba on a non-privileged host port | A user-visible port field would expand the spec scope |
