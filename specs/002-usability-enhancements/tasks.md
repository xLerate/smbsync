---

description: "Task list for 002 usability enhancements"
---

# Tasks: Usability Enhancements (Discovery, Clearer Setup, Dynamic Folders)

**Input**: Design documents from `specs/002-usability-enhancements/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: Required. Constitution Principle VI (Test-First) — every test task MUST be written
and fail before its implementation task.

**UX gate**: Constitution workflow step 4 / FR-015a — no task marked **(UI)** may start before
T012 (prototype approval) is done. Non-UI tasks of all stories may start after Phase 1.

**Organization**: Tasks are grouped by user story; each story is independently testable.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies on incomplete tasks)
- **[Story]**: US1, US2, US3 (spec.md)
- Paths: `app/src/main/kotlin/com/modernsmbsync/…` is abbreviated `main/…`,
  `app/src/test/kotlin/com/modernsmbsync/…` → `test/…`,
  `app/src/androidTest/kotlin/com/modernsmbsync/…` → `androidTest/…`,
  `app/src/sharedTest/kotlin/com/modernsmbsync/…` → `sharedTest/…`

---

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Dependencies, permissions and test infrastructure

- [X] T001 Add `androidx.exifinterface:exifinterface:1.4.2` to `gradle/libs.versions.toml` and `app/build.gradle.kts` (research R8; record the review in the dependency notes if 001 keeps one)
- [X] T002 [P] Declare normal permission `android.permission.CHANGE_WIFI_MULTICAST_STATE` in `app/src/main/AndroidManifest.xml` (research R2; no dangerous permission)
- [X] T003 [P] Extend `testing/samba/Dockerfile` with `avahi-daemon` (advertising `_smb._tcp`) and `wsdd` so a physical device on the same LAN can discover the test server (quickstart D1–D2)
- [X] T004 [P] Decide the prototype form: text wireframes of every screen state in `contracts/ui-contracts.md` (spec clarification 2026-12-14, FR-015a); research R11 stays open for later features

---

## Phase 2: UX Prototype Gate (Blocking for all UI tasks)

**Purpose**: Show and approve the full UX flow of US1–US3 before UI implementation (FR-015a,
constitution workflow step 4). Rough look is fine; flow and states must be complete.

- [X] T005 Describe the Destination flow (tap Destination → server setup and/or folder picker, Change, reset, Back) as a flow diagram in `contracts/ui-contracts.md` § Navigation changes (FR-012, FR-012a)
- [X] T006 [P] Wireframe home step list states in `contracts/ui-contracts.md` § HomeScreen: nothing set up, ready with pattern line, folder reset ("Select a folder on \\\\host\\share"), offline (Copy blocked)
- [X] T007 [P] Wireframe server screens in `contracts/ui-contracts.md` § SmbConfigScreen: form with "Find servers" and "Choose"; discovery sheet Scanning, Finished with "Current" chip, Empty / no network; share picker Loading / Loaded / Empty / Failed ACCESS_DENIED
- [X] T008 [P] Wireframe remote folder screen in `contracts/ui-contracts.md` § RemoteFolderScreen: header "Folders on \\\\host\\share" with Change, pattern section collapsed/expanded, chips, preview, invalid pattern error, flatten note
- [X] T009 [P] Wireframe copy progress "Reading photo dates… (n / total)" and the summary with `FOLDER_CREATED`, `DATE_FALLBACK`, `RENAMED` entries in `contracts/ui-contracts.md` § CopyProgressScreen
- [X] T010 Describe the three end-to-end flows in `checklists/ui-prototype-review.md`: (a) first setup: Destination → server setup with discovery + share list → folder picker → copy; (b) Destination → Change → new share → folder picker → Back → home shows "Select a folder"; (c) set pattern `Photos/{year}/{month}` → preview → copy with date reading
- [X] T011 Create `specs/002-usability-enhancements/checklists/ui-prototype-review.md` listing every wireframed state from T006–T009 and flows (a)–(c) as checkboxes, plus sections "Findings" and "Spec changes"
- [X] T012 Review session with the maintainer: walk flows (a)–(c) on the wireframes, record findings and approval (name, date) in `checklists/ui-prototype-review.md`; apply agreed changes to `spec.md` / `contracts/ui-contracts.md` before any (UI) task starts

**Checkpoint**: Prototype approved — UI tasks may begin.

---

## Phase 3: User Story 1 — Find servers on the local network (P1) 🎯 MVP

**Goal**: "Find servers" lists SMB servers on the LAN within 10 s; picking one fills the host;
after entering credentials, the user can pick a share from a list.

**Independent Test**: quickstart D1–D4 and S1–S2 — on a physical device in the Samba/NAS LAN,
tap Find servers, pick the server, tap Choose, pick `public`, test and save.

### Tests for User Story 1 (write first, must fail)

- [X] T013 [P] [US1] Unit tests for WS-Discovery probe building and reply parsing in `test/data/discovery/WsDiscoveryProbeTest.kt`: valid ProbeMatch → IPv4 from `XAddrs`; replies > 64 KB dropped; no valid IPv4 dropped; DOCTYPE/external entity rejected; random `MessageID` per probe
- [X] T014 [P] [US1] Unit tests for merging in `test/data/discovery/CompositeServerDiscoveryTest.kt` (fake sources): de-duplicate by `address`, DNS_SD name wins, `displayName` trimmed/control chars removed/"max 63 chars", one failing source ignored, all failing → `Unavailable(FAILED)`, no Wi-Fi/Ethernet → `Unavailable(NO_LOCAL_NETWORK)`, completes after `timeoutMs` (virtual time), cancellation releases resources
- [X] T015 [P] [US1] Byte-fixture tests for DCE/RPC in `test/data/smb/SrvsvcClientTest.kt`: bind, bind_ack, bind_nak, NetrShareEnum level 1 request/response, fault, fragmented response; malformed input (bad lengths, "counts > 10,000", "strings > 256 chars") → `SmbErrorType.UNKNOWN`, never throws
- [X] T016 [P] [US1] Extend `test/data/smb/SmbGatewayContract.kt` and `sharedTest/fakes/FakeSmbGateway.kt` with `listShares`: disk shares only, no `$` suffix, sorted case-insensitively, `remark` "max 120 chars", access denied → `ACCESS_DENIED`, 10 s cap → `TIMEOUT`
- [X] T017 [P] [US1] Samba integration test `test/integration/samba/ShareListSambaTest.kt`: `listShares` with `smbtest` returns `encrypted`, `public`, `readonly` (no `IPC$`); wrong password → auth error
- [X] T018 [P] [US1] ViewModel tests in `test/ui/smbconfig/SmbConfigViewModelDiscoveryTest.kt`: `FindServers` → Scanning/Finished states, `isCurrent` for saved host, `ServerPicked` fills host and keeps share; `ChooseShare` enabled only with host+user+password, Loading/Loaded/Empty/Failed, `SharePicked` fills share; no credentials passed to discovery
- [X] T019 [P] [US1] (UI) Compose tests in `test/ui/smbconfig/SmbConfigScreenDiscoveryTest.kt` using tags `discovery_sheet`, `discovery_item_<address>`, `discovery_stop`, `discovery_rescan`, `share_picker`, `share_item_<name>`: empty-result text, no-network text, ACCESS_DENIED text "This server does not allow listing shares – enter the share name."

### Implementation for User Story 1

- [X] T020 [P] [US1] Create `main/data/discovery/ServerDiscovery.kt`: `ServerDiscovery`, `DiscoveryUpdate`, `DiscoveryUnavailableReason`, `DiscoveredServer(address, displayName, source: DNS_SD|WS_DISCOVERY, isCurrent)`, `DiscoverySource` (contracts/service-interfaces.md)
- [X] T021 [P] [US1] Implement `main/data/discovery/NsdServerDiscovery.kt`: `callbackFlow` over `NsdManager.discoverServices("_smb._tcp")` + resolve, IPv4 only, stop in `awaitClose`
- [X] T022 [P] [US1] Implement `main/data/discovery/WsDiscoveryProbe.kt`: acquire `MulticastLock`, send Probe twice 1 s apart to `239.255.255.250:3702`, parse replies (XXE disabled, 64 KB limit), reverse-DNS name with fallback to address, release lock/close socket on cancel (makes T013 pass)
- [X] T023 [US1] Implement `main/data/discovery/CompositeServerDiscovery.kt`: network-type check via `ConnectivityManager`, merge/de-dupe, 10 s cap (makes T014 pass)
- [X] T024 [P] [US1] Create `main/domain/model/ShareInfo.kt` (`name`, `remark`) and add `listShares(...)` to `main/data/smb/SmbGateway.kt`
- [X] T025 [US1] Implement `main/data/smb/SrvsvcClient.kt` with `NamedPipeTransport` (pure Kotlin NDR encode/decode, makes T015 pass)
- [X] T026 [US1] Implement `listShares` in `main/data/smb/SmbjGateway.kt`: SMB2/3 session, `IPC$` pipe `srvsvc` via smbj `PipeShare`, filters/sort, error mapping via `SmbErrorMapper`, `use {}` cleanup, 10 s cap (makes T016–T017 pass)
- [X] T027 [US1] Register `CompositeServerDiscovery` (NSD + WS sources) in `main/AppContainer.kt`
- [X] T028 [US1] Extend `main/ui/smbconfig/SmbConfigUiState.kt` and `SmbConfigViewModel.kt` with `DiscoveryState`, `ShareListState` and events `FindServers`, `ServerPicked`, `ChooseShare`, `SharePicked` (makes T018 pass)
- [X] T029 [US1] (UI) Create `main/ui/discovery/DiscoverySheet.kt` (ModalBottomSheet: progress, live list, "Current" chip, Stop/Scan again/Enter manually) and `main/ui/smbconfig/SharePickerDialog.kt`; add "Find servers" and "Choose" buttons in `main/ui/smbconfig/SmbConfigScreen.kt`; strings in `app/src/main/res/values/strings.xml` (makes T019 pass)
- [X] T030 [US1] Device test `androidTest/discovery/ServerDiscoverySmokeTest.kt` (skipped on emulator via `assumeTrue`): Samba container host found within 10 s (SC-002)

**Checkpoint**: US1 works on a physical device; manual entry still works unchanged.

---

## Phase 4: User Story 2 — Understand how server and folder belong together (P1)

**Goal**: Home merges server, share and remote folder into one Destination step (local folder →
destination → copy) with states; tapping it leads through server setup and folder picker;
changing server/share resets the folder (no dialog), opens the folder picker and blocks Copy
until a folder is selected.

**Independent Test**: quickstart U1–U3 — Destination → Change → new share → Save, folder picker
opens; Back → "Select a folder on \\\\host\\share" and Copy Now disabled; select a folder and copy.

### Tests for User Story 2 (write first, must fail)

- [X] T031 [P] [US2] Unit tests for `SmbConnection.withServer` in `test/domain/model/SmbConnectionTest.kt`: host or share changed (case-insensitive) → `remotePath = ""`, `remoteFolderSelected = false`; domain/user/password change keeps both (FR-012, FR-014)
- [X] T032 [P] [US2] Extend `test/data/settings/SettingsRepositoryContract.kt` / `SettingsRepositoryTest.kt`: key `smb_remote_selected` defaults to `true` when `smb_host` is set, else `false`; `saveRemotePath` sets it `true`; `saveSmbConnection` persists it (research R5 migration)
- [X] T033 [P] [US2] Unit tests for `SetupSteps` in `test/domain/setup/SetupStepsTest.kt` covering the full READY / NEEDS_ATTENTION / NOT_SET / BLOCKED table in data-model.md and the new `CopyBlocker.REMOTE_FOLDER`
- [X] T034 [P] [US2] ViewModel tests in `test/ui/smbconfig/SmbConfigViewModelTest.kt`: Save with changed host/share and selected folder → saved with folder reset, no confirmation dialog; credentials-only change keeps the folder; after every successful Save → navigate to `remote_folder` (untested-connection warning from 001 still shown first). Remove the silent `remotePathFor` fallback expectation
- [X] T035 [P] [US2] ViewModel tests in `test/ui/home/HomeViewModelServerTest.kt`: steps list derived from settings; Copy disabled with reason "Select a remote folder first" when `remoteFolderSelected = false`
- [X] T036 [P] [US2] (UI) Compose tests in `test/ui/home/HomeScreenTest.kt` with tags `step_local`, `step_destination`, `step_copy`, `step_state_<step>`: order 1–3, destination detail `\\host\share\path`, state icon content descriptions, BLOCKED disabled with reason, tap targets navigate (`local_folder`; Destination → `smb_config` without server, else `remote_folder`)
- [X] T037 [P] [US2] (UI) Compose tests in `test/ui/remotefolder/RemoteFolderScreenTest.kt` for header "Folders on \\\\host\\share" and the Change action (tag `remote_change_server`) (FR-015)

### Implementation for User Story 2

- [X] T038 [US2] Add `remoteFolderSelected: Boolean` and `withServer(...)` to `main/domain/model/SmbConnection.kt` (makes T031 pass)
- [X] T039 [US2] Persist `smb_remote_selected` in `main/data/settings/SettingsRepository.kt`, `DataStoreSettingsRepository.kt` and `sharedTest/fakes/FakeSettingsRepository.kt` (makes T032 pass)
- [X] T040 [P] [US2] Create `main/domain/setup/SetupSteps.kt` (`SetupStep`, `StepState`, reason string resource ids) and add `REMOTE_FOLDER` to `CopyBlocker` in `main/ui/home/HomeUiState.kt` (makes T033 pass)
- [X] T041 [US2] Replace `remotePathFor` in `main/ui/smbconfig/SmbConfigViewModel.kt` with `SmbConnection.withServer`, post-save navigation to `remote_folder` (makes T034 pass)
- [X] T042 [US2] Derive `steps: List<SetupStepUi>` in `main/ui/home/HomeViewModel.kt` / `HomeUiState.kt` (makes T035 pass)
- [X] T043 [US2] (UI) Merge the server and remote folder entries of `main/ui/home/HomeScreen.kt` into one Destination step (numbered 1–3, state icons, detail line, reasons); no further rework; strings in `strings.xml` (makes T036 pass)
- [X] T044 [US2] (UI) Add header "Folders on \\\\host\\share" with Change action to `main/ui/remotefolder/RemoteFolderScreen.kt`; implement the Destination flow (FR-012a, ui-contracts § Navigation changes) in `main/ui/navigation/AppNavHost.kt` (makes T037 pass)

**Checkpoint**: US2 works on the emulator with the Samba container; existing installs keep
their target (no reset on upgrade).

---

## Phase 5: User Story 3 — Create target folders from variables (P2)

**Goal**: Optional pattern like `Photos/{year}/{month}` sorts files into date folders from
EXIF / video date / last-modified, flattening local subfolders, with safe rename/skip.

**Independent Test**: quickstart P1–P7 and R1 — set `Photos/{year}/{month}`, copy the test
photos, check folders, `DATE_FALLBACK` entries, rename `_1` for clashes and a stable rerun.

### Tests for User Story 3 (write first, must fail)

- [X] T045 [P] [US3] Unit tests for `PathPattern` in `test/domain/pattern/PathPatternTest.kt`: valid segments/variables, errors `UNKNOWN_VARIABLE(name)`, `UNBALANCED_BRACE`, `EMPTY_SEGMENT`, `DOT_SEGMENT`, `BACKSLASH`, `TOO_LONG` ("> 200 chars") with position; empty text valid; formatting `YEAR` 4 digits, `MONTH` 2 digits (01–12), `DAY` 2 digits (01–31); `Unknown` collapses variable segments into one `Unknown date` segment
- [X] T046 [P] [US3] Unit tests for `TargetPathResolver` in `test/domain/pattern/TargetPathResolverTest.kt` (fake `MediaDateReader`): resolved folder, sanitized segments via `FileNameSanitizer` with original → sanitized pairs (FR-021)
- [X] T047 [P] [US3] Robolectric/unit tests for `AndroidMediaDateReader` in `test/data/media/AndroidMediaDateReaderTest.kt`: `DateTimeOriginal` → `DateTimeDigitized` → last-modified; invalid `0000:00:00` and year < 1970 rejected; EXIF taken as wall clock; video date UTC → device zone; last-modified 0 → `Unknown`; never throws (research R6)
- [X] T048 [P] [US3] Extend `test/domain/copy/RemoteScannerTest.kt`: `RemoteIndex` stores `lowercase(path) → sizeBytes`, `sizeOf`, `add`; `contains` unchanged
- [X] T049 [P] [US3] Planner tests in `test/domain/copy/TransferPlannerPatternTest.kt`: flatten; same name + same size → skip; same name + different size → `_1` with `RENAMED`; claimed-in-run names; sorted original-path order; rerun stable (SC-006); `createsFolder` set; `DATE_FALLBACK` for fallback/Unknown on images/videos; empty pattern → `plan` unchanged (SC-008); pattern without variables prefixes mirrored paths
- [X] T050 [P] [US3] CopyEngine tests in `test/domain/copy/CopyEnginePatternTest.kt` (harness `CopyEngineHarness.kt`): dates resolved only when `hasVariables`; progress text phase; `ensureDirectories` once per folder; `FOLDER_CREATED` only for new folders; 001 behavior unchanged otherwise (FR-023)
- [X] T051 [P] [US3] Settings tests for `path_pattern` (default `""`) in `test/data/settings/SettingsRepositoryContract.kt`
- [X] T052 [P] [US3] ViewModel tests in `test/ui/remotefolder/RemoteFolderViewModelTest.kt`: pattern editing, validation error message, Select disabled while invalid, chip insert at cursor, async preview from newest local file (or today), "files are not moved" dialog when pattern changed and earlier copies exist (FR-024), pattern kept on server change
- [X] T053 [P] [US3] (UI) Compose tests in `test/ui/remotefolder/RemoteFolderScreenTest.kt` with tags `pattern_field`, `pattern_preview`, `pattern_error`, `pattern_chip_<var>`, flatten note; and in `test/ui/progress/CopyProgressScreenTest.kt` for "Reading photo dates… (n / total)"
- [X] T054 [P] [US3] Samba integration test `test/integration/samba/PatternCopySambaTest.kt`: copy with `Photos/{year}/{month}` creates folders, clash renamed `_1`, rerun skips everything

### Implementation for User Story 3

- [X] T055 [P] [US3] Add `FOLDER_CREATED` (INFO) and `DATE_FALLBACK` (WARNING) to `main/domain/model/LogAction.kt`, with display strings
- [X] T056 [P] [US3] Add `mimeType: String?` to `SourceFile` in `main/domain/model/TransferPlan.kt` and fill it in `main/data/local/SafLocalFileRepository.kt`
- [X] T057 [P] [US3] Implement `main/domain/pattern/PathPattern.kt` (makes T045 pass)
- [X] T058 [P] [US3] Create `main/data/media/MediaDateReader.kt` (`FileDate = Known(localDate, source: EXIF|VIDEO_METADATA|LAST_MODIFIED) | Unknown`) and implement `main/data/media/AndroidMediaDateReader.kt` with `ExifInterface(InputStream)` and `MediaMetadataRetriever` on `AppDispatchers.io` (makes T047 pass)
- [X] T059 [US3] Implement `main/domain/pattern/TargetPathResolver.kt` and `ResolvedTarget` (makes T046 pass)
- [X] T060 [US3] Change `RemoteIndex` in `main/domain/copy/RemoteScanner.kt` to keep sizes (makes T048 pass)
- [X] T061 [US3] Add `planWithPattern` and `PlannedFile.createsFolder` in `main/domain/copy/TransferPlanner.kt` per research R9 (makes T049 pass)
- [X] T062 [US3] Persist `path_pattern` in `SettingsRepository.kt`, `DataStoreSettingsRepository.kt`, `FakeSettingsRepository.kt` (makes T051 pass)
- [X] T063 [US3] Integrate pattern mode in `main/domain/copy/CopyEngine.kt` (resolve phase, `ensureDirectories`, `FOLDER_CREATED`) and the phase text in `main/ui/progress/CopyProgressUiState.kt` / `CopyProgressViewModel.kt`; register reader/resolver in `main/AppContainer.kt` (makes T050, T054 pass)
- [X] T064 [US3] Extend `main/ui/remotefolder/RemoteFolderUiState.kt` and `RemoteFolderViewModel.kt` with pattern state, validation, preview and FR-024 dialog (makes T052 pass)
- [X] T065 [US3] (UI) Add the collapsible "Folder pattern" section to `main/ui/remotefolder/RemoteFolderScreen.kt`, phase text to `main/ui/progress/CopyProgressScreen.kt`, and pattern line on the home remote-folder step in `main/ui/home/HomeScreen.kt`; strings in `strings.xml` (makes T053 pass)
- [X] T066 [US3] Device test `androidTest/media/AndroidMediaDateReaderDeviceTest.kt` with a JPEG with EXIF and an MP4 with recording date in `app/src/androidTest/assets/` (quickstart P2–P3)

**Checkpoint**: All three stories work independently; empty pattern = 001 behavior.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T067 [P] Update `README.md`: server discovery (and its limits), share list, step list, folder pattern with examples and fallback rules
- [X] T068 [P] Accessibility pass for new UI (content descriptions, touch targets ≥ 48 dp, TalkBack order of steps) in the Compose tests of T019, T036, T053
- [X] T069 Performance check: 1,500 files with pattern adds ≤ 30 s to preparing and keeps memory flat (extend `test/domain/copy/CopyEngineScaleTest.kt`)
- [X] T070 Security review: discovery sends no credentials, untrusted replies are length-limited, no credentials in logs (extend `test/security/`)
- [X] T071 Run `./gradlew spotlessCheck lint testDebugUnitTest sambaTest` and `connectedDebugAndroidTest -PsmbTestPort=1445` on the emulator; fix findings
- [X] T072 Validate quickstart.md scenarios D1–D4, S1–S2, U1–U3, P1–P7, R1 (discovery on a physical device) and confirm the UI matches the approved prototype (constitution Review Requirements) — S/U/P1–P6/R1 covered by passing unit, Samba and device tests; **D1–D4 and P7 still need a manual run on a physical device**

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: no dependencies
- **UX Prototype Gate (Phase 2)**: depends on T004; **T012 blocks every (UI) task** (T019, T029, T036, T037, T043, T044, T053, T065)
- **US1, US2, US3 (Phases 3–5)**: non-UI tasks may start after Phase 1; UI tasks after T012
- **Polish (Phase 6)**: after the desired stories are done

### User Story Dependencies

- **US1 (P1)**: independent
- **US2 (P1)**: independent; shares `SmbConfigViewModel.kt` / `SmbConfigScreen.kt` with US1 → do T028/T029 and T041/T044 sequentially, not in parallel
- **US3 (P2)**: independent; shares `RemoteFolderScreen.kt` (T044 before T065) and `HomeScreen.kt` (T043 before T065), and `SettingsRepository` (T039 before T062)

### Within Each Story

- Tests first, must fail → models → data/services → view models → (UI) screens → device tests

### Parallel Opportunities

- Phase 1: T002, T003, T004 in parallel
- Phase 2: T006–T009 in parallel
- US1 tests T013–T018 in parallel; then T020–T022, T024 in parallel
- US2 tests T031–T035 in parallel
- US3 tests T045–T052, T054 in parallel; then T055–T058 in parallel
- While the prototype is under review, the non-UI tasks of US1–US3 can proceed

---

## Parallel Example: User Story 1

```text
Task: "Unit tests for WS-Discovery probe in test/data/discovery/WsDiscoveryProbeTest.kt"
Task: "Unit tests for merging in test/data/discovery/CompositeServerDiscoveryTest.kt"
Task: "Byte-fixture tests for DCE/RPC in test/data/smb/SrvsvcClientTest.kt"
Task: "Samba integration test test/integration/samba/ShareListSambaTest.kt"
```

## Parallel Example: User Story 3

```text
Task: "Implement main/domain/pattern/PathPattern.kt"
Task: "Implement main/data/media/AndroidMediaDateReader.kt"
Task: "Add FOLDER_CREATED and DATE_FALLBACK to main/domain/model/LogAction.kt"
Task: "Add mimeType to SourceFile in main/domain/model/TransferPlan.kt"
```

---

## Implementation Strategy

### MVP First

1. Phase 1 Setup → Phase 2 prototype built and **approved** (T012)
2. US1 (discovery + share list) → validate on a physical device → demo
3. US2 (step list + reset) → validate on emulator → demo — together with US1 this is the P1 MVP

### Incremental Delivery

1. Setup + prototype approval
2. US1 → test → commit
3. US2 → test → commit
4. US3 → test → commit
5. Polish, quickstart validation, merge

---

## Notes

- (UI) = blocked by prototype approval (T012)
- [P] tasks = different files, no dependencies
- Verify each test fails before implementing; commit after each task or logical group
- The prototype is throwaway: no app code, theme or strings are generated from it


---

# Amendment 2026-12-14 — User Stories 4–7

**Input**: spec.md (US4–US7, FR-028–FR-043), plan.md § Amendment, research.md R12–R17,
data-model.md / contracts § Amendment 2026-12-14. Wireframes approved 2026-12-14
(checklists/ui-prototype-review.md), so UI tasks are not blocked.
Tests come first (constitution II): write each test task, see it fail, then implement.

## Phase 7: Foundational (amendment) — blocks US4 and US5

- [X] T073 Add `CopyPhase.PAUSED` in app/src/main/kotlin/com/modernsmbsync/domain/model/CopyProgress.kt, `OperationStatus.STOPPED_BY_USER` and field `filteredFiles: Int = 0` in app/src/main/kotlin/com/modernsmbsync/domain/model/CopyOperation.kt, and `LogAction.FILTERED`, `PAUSED`, `RESUMED`, `STOPPED` in app/src/main/kotlin/com/modernsmbsync/domain/model/LogAction.kt (stored as text, no DB change for enums); fix every exhaustive `when` (summary/progress/log text) with placeholder strings in app/src/main/res/values/strings.xml
- [X] T074 [P] Write migration test (instrumented: Room schemas are only packaged for androidTest) app/src/androidTest/kotlin/com/modernsmbsync/data/db/AppDatabaseMigrationTest.kt using `MigrationTestHelper`: create v1 from app/schemas/com.modernsmbsync.data.db.AppDatabase/1.json with one operation row, run `MIGRATION_1_2`, assert `filtered_files` = 0 and other columns unchanged
- [X] T075 Room v2: add column `filtered_files INTEGER NOT NULL DEFAULT 0` to app/src/main/kotlin/com/modernsmbsync/data/db/CopyOperationEntity.kt, `version = 2` + `MIGRATION_1_2` (`ALTER TABLE copy_operations ADD COLUMN filtered_files INTEGER NOT NULL DEFAULT 0`) in app/src/main/kotlin/com/modernsmbsync/data/db/AppDatabase.kt, register it where the DB is built (app/src/main/kotlin/com/modernsmbsync/AppContainer.kt), map field in app/src/main/kotlin/com/modernsmbsync/data/db/RoomOperationRepository.kt; export app/schemas/.../AppDatabase/2.json; extend app/src/test/kotlin/com/modernsmbsync/data/db/RoomRepositoriesTest.kt round-trip with `filteredFiles`

**Checkpoint**: build green, all existing tests pass, migration test passes on emulator.

## Phase 8: User Story 4 — Destination screen with sections and filter (P1) 🎯

**Goal**: one Destination screen with Share · Root folder (overlay) · Folder pattern · Filter; filter applied by the copy.
**Independent test**: quickstart F1–F6, S1.

### Tests (write first)

- [X] T076 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/filter/FileFilterTest.kt: validation (`Selected` needs ≥1 kind or extension → NoType; extension after normalization must match `[a-z0-9]{1,10}`, else InvalidExtension(e); Custom `from ≤ to` else RangeOrder); normalization (`" .PDF, mp3,pdf "` → `pdf, mp3`); `bounds(today)` (Last 7 days = [today−6, today], Last 30 days = [today−29, today], This year = [1 Jan, 31 Dec], Custom inclusive, All = null); `matchesType` via `MediaKind` + extension (case-insensitive); `matchesDate` (`FileDate.Unknown` only for All); `summary()` (null when All types + All time; e.g. `Images, Videos · Last 30 days`, `Images, pdf · 2025-01-01 – 2025-03-31`, `All file types · This year`)
- [X] T077 [P] [US4] Extend app/src/test/kotlin/com/modernsmbsync/data/settings/SettingsRepositoryContract.kt and app/src/test/kotlin/com/modernsmbsync/data/settings/SettingsRepositoryTest.kt: `fileFilter` round-trip for all `TimeRange`s; keys `filter_types` (`ALL` or `IMAGE,VIDEO`), `filter_extensions`, `filter_range` (`ALL|LAST_7_DAYS|LAST_30_DAYS|THIS_YEAR|CUSTOM`), `filter_from`/`filter_to` (ISO); migration default: empty store → Images+Videos, store with `local_tree_uri` or `smb_host` → All file types; migration runs once (user change survives restart)
- [X] T078 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEngineFilterTest.kt with CopyEngineHarness: type filter excludes txt and counts `filteredFiles`; extension `pdf` included; Last 7 days excludes old file and runs `READING_DATES` without pattern; Unknown date excluded when range ≠ All; all filtered → 0 copied, WARNING `FILTERED` "No files match the filter"; otherwise one INFO `FILTERED` entry with count; `totalFiles` counts matching files only; filter never deletes anything remote
- [X] T079 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/ui/destination/DestinationViewModelTest.kt: sections disabled without share; folder "not selected" state; `FolderSelected` saves remote path and closes chooser; `openFolderChooser` flag opens chooser once; pattern saved on commit only if valid & changed, FR-024 notice when earlier copies exist, invalid pattern keeps last saved; filter events save immediately, invalid filter shows error and keeps last valid; "All file types" disables kinds/extensions
- [X] T080 [P] [US4] Write app/src/test/kotlin/com/modernsmbsync/ui/destination/DestinationScreenTest.kt (Robolectric Compose) against tags in contracts/ui-contracts.md § DestinationScreen: `dest_share`, `dest_folder`, `dest_pattern`, `dest_filter`, `dest_section_disabled_<name>`, `filter_*`, `folder_chooser`; texts "Choose a share first", "Select a folder", error messages exactly as wireframed

### Implementation

- [X] T081 [P] [US4] Implement app/src/main/kotlin/com/modernsmbsync/domain/filter/FileFilter.kt (`FileFilter`, `TypeSelection`, `TimeRange`, `FilterError`, validate/normalize/bounds/matchesType/matchesDate/summary) per data-model.md § FileFilter
- [X] T082 [US4] Add `fileFilter: Flow<FileFilter>` / `saveFileFilter` to app/src/main/kotlin/com/modernsmbsync/data/settings/SettingsRepository.kt and app/src/main/kotlin/com/modernsmbsync/data/settings/DataStoreSettingsRepository.kt with the keys above and a DataStore `DataMigration` (research R13); update the fake used in tests
- [X] T083 [US4] Apply the filter in app/src/main/kotlin/com/modernsmbsync/domain/copy/CopyEngine.kt: list → type filter → read dates if range ≠ All or pattern has variables → range filter → connect/scan/plan; persist `filteredFiles`; log FILTERED (INFO, or WARNING when nothing left) (research R14)
- [X] T084 [US4] Extract the folder list/navigation/new-folder UI from app/src/main/kotlin/com/modernsmbsync/ui/remotefolder/RemoteFolderScreen.kt into app/src/main/kotlin/com/modernsmbsync/ui/remotefolder/FolderBrowser.kt; remove pattern section and Change action from the RemoteFolder flow; `RemoteFolderViewModel` gets a `onSelected` callback instead of navigating; update app/src/test/kotlin/com/modernsmbsync/ui/remotefolder/* tests
- [X] T085 [US4] Implement app/src/main/kotlin/com/modernsmbsync/ui/destination/DestinationViewModel.kt and DestinationUiState.kt (state/events per contracts/ui-contracts.md § DestinationScreen), reusing pattern logic from PatternSection
- [X] T086 [US4] Implement app/src/main/kotlin/com/modernsmbsync/ui/destination/DestinationScreen.kt and FilterSection.kt: four section cards, `PatternSection` moved in, Material date pickers for Custom, folder chooser as full-height `ModalBottomSheet` hosting `FolderBrowser`; strings in app/src/main/res/values/strings.xml
- [X] T087 [US4] Navigation: add `Routes.DESTINATION`, remove `REMOTE_FOLDER` in app/src/main/kotlin/com/modernsmbsync/ui/navigation/Routes.kt; in app/src/main/kotlin/com/modernsmbsync/ui/navigation/AppNavHost.kt Home Destination → `destination`, `smb_config` Save/Back → `destination` with one-shot `openFolderChooser=true` via `SavedStateHandle` when host/share changed; update app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt
- [X] T088 [US4] Summary "Filtered out N" row (only N > 0) in app/src/main/kotlin/com/modernsmbsync/ui/summary/SummaryUiState.kt/SummaryScreen.kt/SummaryViewModel.kt with tests in app/src/test/kotlin/com/modernsmbsync/ui/summary/

**Checkpoint**: US4 tests green; F1–F6, S1 pass on emulator.

## Phase 9: User Story 5 — Pause and stop (P2)

**Goal**: user can pause/resume/stop a running copy; never leaves partial files.
**Independent test**: quickstart C1–C4.

### Tests (write first)

- [X] T089 [P] [US5] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/RunControlTest.kt: transitions per data-model.md table (RUN→PAUSE→RUN, RUN/PAUSE→STOP, `stop()` idempotent, `pause()`/`resume()` ignored in STOP, `reset()` → RUN)
- [X] T090 [P] [US5] Write app/src/test/kotlin/com/modernsmbsync/domain/copy/CopyEnginePauseStopTest.kt: pause during upload aborts within one chunk, deletes `.part`, phase PAUSED, log PAUSED, no retry counted; resume logs RESUMED and recopies the same file to completion; stop while running or paused → `.part` deleted, log STOPPED (WARNING), status STOPPED_BY_USER, remaining files not copied; pause before retry/network wait honored; paused run never auto-stops (virtual time hours)
- [X] T091 [P] [US5] Extend app/src/test/kotlin/com/modernsmbsync/ui/progress/CopyProgressViewModelTest.kt and app/src/test/kotlin/com/modernsmbsync/ui/progress/CopyProgressScreenTest.kt: tags `progress_pause`, `progress_resume`, `progress_stop`, `stop_confirm`; paused text "Paused", speed/ETA hidden; Stop dialog "Stop copy?" Cancel keeps running, Stop calls `RunControl.stop()`; "Checking file dates…" phase text
- [X] T092 [P] [US5] Extend app/src/test/kotlin/com/modernsmbsync/service/CopyNotificationsTest.kt: running → action "Pause" (`ACTION_PAUSE`), paused → "Resume" (`ACTION_RESUME`) and text "Paused · n of m"; no Stop action; summary text for STOPPED_BY_USER "Stopped by user" in app/src/test/kotlin/com/modernsmbsync/ui/summary/SummaryScreenTest.kt

### Implementation

- [X] T093 [US5] Implement app/src/main/kotlin/com/modernsmbsync/domain/copy/RunControl.kt (`StateFlow<RunCommand>`, pause/resume/stop/reset) and provide a singleton in app/src/main/kotlin/com/modernsmbsync/AppContainer.kt
- [X] T094 [US5] In app/src/main/kotlin/com/modernsmbsync/domain/copy/CopyEngine.kt: `reset()` at start; check command between files and before retries/waits; run `attemptOnce` in a child job cancelled by a watcher when command ≠ RUN; on PAUSE delete `.part`, emit PAUSED, log PAUSED, suspend until RUN (log RESUMED, reconnect if needed, retry same file) or STOP; on STOP finish `STOPPED_BY_USER` with STOPPED log (research R15)
- [X] T095 [US5] app/src/main/kotlin/com/modernsmbsync/service/CopyService.kt: handle `ACTION_PAUSE`/`ACTION_RESUME` (ignored when idle); release wake lock while paused, reacquire on resume (app/src/main/kotlin/com/modernsmbsync/service/WakeLockHolder.kt); app/src/main/kotlin/com/modernsmbsync/service/CopyNotifications.kt: Pause/Resume action PendingIntents and paused text
- [X] T096 [US5] app/src/main/kotlin/com/modernsmbsync/ui/progress/CopyProgressViewModel.kt, CopyProgressUiState.kt, CopyProgressScreen.kt: Pause/Resume/Stop buttons, paused state, stop confirmation dialog (replace "No cancel button" comment); summary status text in app/src/main/kotlin/com/modernsmbsync/ui/summary/; strings

**Checkpoint**: US5 tests green; C1–C4 on emulator with Samba container.

## Phase 10: User Story 6 — Log view order and default filter (P2)

**Independent test**: quickstart L1.

- [X] T097 [P] [US6] Extend app/src/test/kotlin/com/modernsmbsync/data/db/OperationLogDaoTest.kt / app/src/test/kotlin/com/modernsmbsync/data/db/LogRepositoryContract.kt: `entries` newest first (`timestamp DESC, id DESC`, ties by id), export stays oldest first; app/src/test/kotlin/com/modernsmbsync/ui/logs/LogViewerViewModelTest.kt + LogViewerScreenTest.kt: default selection {WARNING, ERROR, CRITICAL}, Info off, empty text "No warnings or errors. Turn on Info to see all entries."
- [X] T098 [US6] Change ordering in app/src/main/kotlin/com/modernsmbsync/data/db/OperationLogDao.kt (+ fake repo), default `selected` in app/src/main/kotlin/com/modernsmbsync/ui/logs/LogViewerUiState.kt, empty text in app/src/main/kotlin/com/modernsmbsync/ui/logs/LogViewerScreen.kt and strings.xml

## Phase 11: User Story 7 — Home labels (P3)

**Independent test**: quickstart H1.

- [X] T099 [P] [US7] Update app/src/test/kotlin/com/modernsmbsync/ui/home/HomeScreenTest.kt and app/src/test/kotlin/com/modernsmbsync/ui/home/HomeViewModel*Test.kt: titles "Local folder", "Destination", "Copy" without numbers; tags `home_destination_share` (`\\host\share`), `home_destination_folder` (`/remotePath/pattern` or "Select a folder"), `home_destination_filter` only when `FileFilter.summary()` ≠ null
- [X] T100 [US7] Implement in app/src/main/kotlin/com/modernsmbsync/ui/home/HomeUiState.kt, HomeViewModel.kt (combine `fileFilter`), HomeScreen.kt; change `step_title` in strings.xml to the name only; update "1 Local folder"-style lookups in app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt and app/src/androidTest/kotlin/com/modernsmbsync/saf/FolderPickerFlowTest.kt

## Phase 12: Polish (amendment)

- [X] T101 [P] Update README.md: Destination screen, filter, pause/stop, log view defaults
- [X] T102 Run `./gradlew spotlessApply` then `spotlessCheck lintDebug testDebugUnitTest sambaTest`; fix findings
- [X] T103 Run `connectedDebugAndroidTest -PsmbTestPort=1445` on emulator (see quickstart; stop Gradle daemons, `-memory 2048`) including AppDatabaseMigrationTest; record results
  - Result 2026-12-14: 24/24 on Pixel_9_Pro AVD (API 36), twice. Fixed on the way: completion notification gets its own ID (system re-post of the detached FGS notification overwrote it); migration test builds v1 from 1.json (room-testing needs kotlinx-serialization 1.8.1, app ships 1.7.3); DataStore test teardown waits for scope completion.
- [X] T104 Walk quickstart F1–F6, S1, C1–C4, L1, H1; note manual-only ones (notification on physical device)
  - Automated: F1/F6 DestinationScreen/ViewModel tests, F2 SettingsRepositoryTest, F3–F5 CopyEngineFilterTest (+ "Checking file dates…" text), S1 AppNavHostTest, C1–C3 CopyEnginePauseStopTest + CopyProgress/Notifications tests, C4 WakeLockHolderTest, L1 log tests, H1 HomeScreenTest. Manual-only on the physical phone: notification Pause/Resume (C1/C2), long pause (C4), discovery.

## Phase 13: User Story 8 — consistent interaction (amendment 2) 🎯

**Goal**: Destination hub with one screen per section; one picker layout for server, share and folder; editors with Save + "Discard changes?" (FR-044–FR-047, rules R1–R7).

- [X] T105 [US8] Add shared components in app/src/main/kotlin/com/modernsmbsync/ui/components/: `PickerScreen` (title, ←, ⟳, status line with Retry, list, footer), `PickerRow` (✓ current), `EditorScreen` (pinned Save, BackHandler, "Discard changes?" dialog), `HubRow`; strings
- [X] T106 [US8] Server and share pickers: replace DiscoverySheet.kt and SharePickerDialog.kt with full-screen pickers built on `PickerScreen`; trailing list icon in Server and Share fields (R6); SmbConfigScreen becomes an `EditorScreen` (dirty state in SmbConfigUiState); update SmbConfigScreen*Test
- [X] T107 [US8] Remote folder picker as route `remote_folder` built on `PickerScreen` (breadcrumb status, New folder, "Use this folder"); smb_config Save with folder reset navigates to it; FolderBrowserTest renamed to FolderPickerTest
- [X] T108 [US8] Split Destination: hub screen + `pattern` and `filter` editor routes sharing the hub's DestinationViewModel (scoped to the destination back-stack entry) (explicit Save, dirty check, FR-024 notice); hub snackbar "Saved"; update Destination tests, AppNavHostTest
- [ ] T109 Update README and quickstart; run `spotlessApply`, `spotlessCheck lintDebug testDebugUnitTest`, `connectedDebugAndroidTest` on emulator

## Dependencies (amendment)

- T073 → T075 → all US4/US5 tasks. T074 before T075.
- US4: tests T076–T080 → T081 → T082 → T083; T084 → T085 → T086 → T087; T088 after T083.
- US5 after T083 (both edit CopyEngine.kt): T089–T092 → T093 → T094 → T095, T096.
- US6 independent of US4/US5 (only after T073). US7 needs T081/T082 (filter summary).
- Polish last.

## Parallel examples

- After T075: T076, T077, T078, T079, T080, T089, T097 (different test files).
- US6 (T097–T098) can run alongside US4 implementation.

## Implementation strategy

1. Phase 7 foundation, then US4 (MVP of the amendment): usable Destination screen + filter.
2. US5 pause/stop. 3. US6 + US7 (small). 4. Polish, emulator run, then device test by the user.
