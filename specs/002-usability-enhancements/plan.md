# Implementation Plan: Usability Enhancements (Discovery, Clearer Setup, Dynamic Folders)

**Branch**: `002-usability-enhancements` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-usability-enhancements/spec.md`

## Summary

Three usability improvements on top of the 001 MVP:

1. **Server discovery and share list (US1, P1)**: find SMB servers on the local network with
   DNS-SD (`_smb._tcp`, Android `NsdManager`) plus a WS-Discovery probe for Windows hosts, and
   list a server's shares with a small, self-written SRVSVC `NetrShareEnum` call over smbj's
   named-pipe API (research R1–R3).
2. **Clear server → folder dependency (US2, P1)**: no full UI rework: server, share and remote
   folder are merged into one home step "Destination" (local folder → destination → copy)
   that leads through server setup and folder picker. The saved configuration gains an explicit
   "remote folder selected" state, so changing server or share resets the folder to *not
   selected* (today it silently falls back to the share root), and leads straight to the folder picker
   (research R5).
3. **Date path variables (US3, P2)**: an optional target path pattern with `{year}`, `{month}`,
   `{day}`, resolved per file from EXIF date taken (photos), the stored recording date
   (videos) or the last-modified date (fallback). With variables, local subfolders are
   flattened; name clashes are renamed and "already copied" requires name **and** size to match
   (research R6–R9).

4. **UI prototype gate (FR-015a)**: a throwaway clickable prototype (tool to be decided,
   research R11) walks through the full UX flow of US1–US3 and is
   approved before UI implementation starts.

## Technical Context

**Language/Version**: Kotlin 2.4.21, JVM target 17 (unchanged)

**Primary Dependencies**: unchanged stack (Compose BOM 2026.11.01, Navigation, Lifecycle,
Room, DataStore, smbj 0.15.0). **New**: `androidx.exifinterface:exifinterface:1.4.2` (AndroidX,
Apache 2.0). Platform APIs: `NsdManager`, `WifiManager.MulticastLock`,
`MediaMetadataRetriever`. No new third-party library (smbj-rpc rejected, research R3).

**Storage**: DataStore Preferences: new keys `smb_remote_selected` and `path_pattern`
(backward-compatible defaults, data-model.md). No Room schema change.

**Testing**: JUnit4, kotlinx-coroutines-test, Turbine, Robolectric, Compose UI tests;
`sambaTest` (Testcontainers) extended for share listing; device tests for discovery and media
dates.

**Target Platform**: Android, minSdk 24, targetSdk/compileSdk unchanged.

**Project Type**: mobile-app (single Gradle app module)

**Performance Goals**: servers listed within 10 s (SC-002); share list within the 10 s test
timeout; date resolution for 1,500 files adds ≤ 30 s to the preparing phase and keeps memory
flat (only metadata headers are read).

**Constraints**: no new dangerous permissions (only `CHANGE_WIFI_MULTICAST_STATE`, a normal
permission); discovery sends no credentials and stops after 10 s; no main-thread I/O
(StrictMode); 001 behavior unchanged when no pattern is set (FR-022, SC-008).

**Scale/Scope**: ~5 changed screens/view models, 4 new domain/data components, 1 settings
migration path.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Check | Status |
|-----------|-------|--------|
| I. Data Integrity | Flattening can create name clashes → never skip a different file: skip only when name **and** size match, else rename (FR-027). Folder creation and fallbacks logged (FR-018, FR-020). `.part`, size check and skip logic reused unchanged. | PASS |
| II. Protocol Robustness | Share listing uses SMB2/3 sessions from the existing gateway (no SMB1, no NetBIOS session). Discovery and listing have explicit timeouts (10 s). | PASS |
| III. Modern Android | Kotlin, coroutines/Flow (`callbackFlow` around `NsdManager`), Compose M3, DataStore, AndroidX `exifinterface`. No new dangerous permission. | PASS |
| IV. Observability | New log actions `FOLDER_CREATED`, `DATE_FALLBACK`; existing `RENAMED` reused; discovery/listing errors are typed. | PASS |
| V. MVP-First | Only `{year}/{month}/{day}`; no profiles, no extra variables, no file renaming. SMBSync2 not consulted for code. | PASS |
| VI. Test-First | Each story has red tests first: planner/pattern unit tests, discovery parser tests, SRVSVC codec tests + Samba test, Compose UI tests for home steps and the Destination flow. | PASS |
| Security | Discovery sends no credentials; share listing uses the same Keystore credential and never logs it; untrusted discovery replies are length-limited and validated like typed host names. | PASS |
| UX Prototype (workflow step 4) | Click-through prototype of US1–US3 approved before UI tasks (FR-015a, research R11). | PASS (planned gate) |
| Third-party review | Only new app artifact is AndroidX (research R8). | PASS |

**Post-design re-check (after Phase 1)**: PASS. The design adds no violation; Complexity
Tracking stays empty.

## Project Structure

### Documentation (this feature)

```text
specs/002-usability-enhancements/
├── plan.md              # This file
├── research.md          # Phase 0
├── data-model.md        # Phase 1
├── quickstart.md        # Phase 1
├── contracts/
│   ├── service-interfaces.md
│   └── ui-contracts.md
├── checklists/requirements.md
├── checklists/ui-prototype-review.md  # approval record (FR-015a)
└── tasks.md             # Phase 2 (/speckit-tasks)
```

### Source Code (repository root)

```text
app/src/main/kotlin/com/modernsmbsync/
├── data/
│   ├── discovery/                     # NEW (US1)
│   │   ├── ServerDiscovery.kt         # interface + DiscoveredServer
│   │   ├── NsdServerDiscovery.kt      # DNS-SD _smb._tcp via NsdManager
│   │   ├── WsDiscoveryProbe.kt        # UDP 239.255.255.250:3702 probe + reply parser
│   │   └── CompositeServerDiscovery.kt# merge, de-duplicate, 10 s cap
│   ├── smb/
│   │   ├── SmbGateway.kt              # + listShares(...)
│   │   ├── SmbjGateway.kt             # implements listShares via SrvsvcClient
│   │   └── SrvsvcClient.kt            # NEW: DCE/RPC bind + NetrShareEnum level 1 over IPC$
│   ├── media/                         # NEW (US3)
│   │   ├── MediaDateReader.kt         # interface
│   │   └── AndroidMediaDateReader.kt  # ExifInterface + MediaMetadataRetriever
│   └── settings/                      # + remoteFolderSelected, pathPattern
├── domain/
│   ├── pattern/                       # NEW (US3)
│   │   ├── PathPattern.kt             # parse/validate/resolve
│   │   └── TargetPathResolver.kt      # file → resolved folder + fallback info
│   ├── copy/TransferPlanner.kt        # + pattern mode (flatten, FR-027 rename/skip)
│   ├── copy/RemoteScanner.kt          # RemoteIndex keeps sizes
│   └── setup/SetupSteps.kt            # NEW (US2): step states derived from settings
└── ui/
    ├── home/                          # step list (US2)
    ├── smbconfig/                     # Find servers, share picker, save → folder picker (US1, US2)
    ├── discovery/                     # NEW bottom sheet: discovered servers (US1)
    └── remotefolder/                  # header shows server/share; pattern editor + preview (US3)

app/src/test/kotlin/…                  # JVM unit + Robolectric/Compose tests (mirrors packages)
app/src/test/kotlin/…/integration/samba/  # Samba (Testcontainers, `sambaTest` task): share listing
app/src/androidTest/…                  # discovery smoke, media date reader on device
```


**Structure Decision**: keep the single `app` module and the existing package layout
(`data/`, `domain/`, `ui/`); new concerns get their own packages (`data/discovery`,
`data/media`, `domain/pattern`, `domain/setup`, `ui/discovery`).

## Complexity Tracking

No violations.

---

## Amendment 2026-12-14 — User Stories 4–7

**Input**: spec.md amendment (US4–US7, FR-028–FR-043, SC-009–SC-013), clarifications
2026-12-14 (session 3). Decisions: research.md R12–R17.

### Summary (additions)

5. **Destination screen** (US4): new route `destination` with four sections: Share, Root folder
   (full-height bottom-sheet chooser reusing the RemoteFolder browser), Folder pattern
   (moved here), Filter. Route `remote_folder` is removed.
6. **File filter** (US4): pure `FileFilter` (types + extensions, time range) stored in
   DataStore; applied by `CopyEngine` before planning; filtered files counted separately
   (Room v2 column `filtered_files`).
7. **Pause / Stop** (US5): in-memory `RunControl` read by `CopyEngine`; in-flight upload aborted
   by cancelling a child job; `.part` deleted; notification Pause/Resume action; Stop with
   confirmation on the progress screen; new status `STOPPED_BY_USER`.
8. **Log view and Home labels** (US6, US7): log newest first, default Warning/Error/Critical;
   step titles without numbers; Destination shown as 2–3 lines.

### Technical Context (changes)

- **Storage**: Room schema version 1 → 2 (`MIGRATION_1_2`, tested with
  `MigrationTestHelper`); DataStore keys `filter_*` with a one-time `DataMigration` for the
  default.
- **Testing**: new JVM tests for `FileFilter`, `RunControl`, engine filter/pause/stop paths,
  ViewModels; instrumented: migration test, Destination screen, progress pause/stop, log view.
- **Constraints**: pause takes effect within 5 s (chunked upload already checks
  cancellation per 1 MiB); a paused run holds no wake lock.
- No new dependencies. No NEEDS CLARIFICATION remain.

### Constitution Check (amendment)

| Principle | Status | Notes |
|-----------|--------|-------|
| I. Data integrity | ✅ | Pause/stop abort only the current attempt and delete `.part`; never a partial final file. Filter only excludes files from copying, never deletes. Migration is additive and tested. |
| II. Test-first | ✅ | Tests listed per story; tasks will put them before implementation. |
| III. Resilient transfer | ✅ | Resume reconnects and restarts the current file; pause attempts don't consume retries. |
| IV. Transparency | ✅ | Pause/resume/stop and filter counts logged; summary shows "Filtered out" and "Stopped by user". |
| V. Simplicity | ✅ | No new libraries; `RunControl` is a small state holder; one screen replaces one route. |
| UX prototype gate (2.2.0) | ⏳ | Wireframes in contracts/ui-contracts.md § Amendment 2026-12-14; approval pending (FR-043). Implementation of UI tasks blocked until approved. |

**Post-design re-check**: unchanged — all ✅, prototype gate pending user approval.

### Project Structure (additions)

```text
app/src/main/java/com/modernsmbsync/
├── domain/filter/FileFilter.kt            # new: model, validation, matching, summary
├── domain/copy/RunControl.kt              # new
├── domain/copy/CopyEngine.kt              # filter, pause/stop
├── data/settings/                         # filter keys + DataMigration
├── data/db/                               # v2, MIGRATION_1_2, filtered_files, DESC order
├── service/CopyService.kt, CopyNotifications.kt   # pause/resume actions
├── ui/destination/                        # new: DestinationScreen, DestinationViewModel, FilterSection
├── ui/remotefolder/FolderBrowser.kt       # extracted browser for the overlay
├── ui/progress/, ui/summary/, ui/logs/, ui/home/, ui/navigation/
app/schemas/.../AppDatabase/2.json         # exported schema
```

