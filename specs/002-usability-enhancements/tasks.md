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
