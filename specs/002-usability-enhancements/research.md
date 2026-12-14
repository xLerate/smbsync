# Research: Usability Enhancements

**Feature**: 002-usability-enhancements | **Date**: 2026-12-14 | **Plan**: [plan.md](plan.md)

## R1 — How are SMB servers discovered on the local network?

**Decision**: Run two discovery sources in parallel for at most 10 s and merge the results:

1. **DNS-SD / mDNS** for service type `_smb._tcp` via Android `NsdManager`
   (`discoverServices` → `resolveService`). NAS devices (Synology, QNAP, TrueNAS), macOS and
   Samba with Avahi advertise this.
2. **WS-Discovery** probe (SOAP over UDP multicast to `239.255.255.250:3702`, type
   `wsdp:Device`). Windows 10/11 answers when "Network discovery" is on; Samba hosts with
   `wsdd`/`wsdd2` also answer. The reply carries the device's address (`XAddrs`); the display
   name is the reverse-DNS name if available, otherwise the IP address.

Results are de-duplicated by IP address (FR-002); a name from DNS-SD wins over an address-only
entry. Only IPv4 addresses on the current Wi-Fi/Ethernet network are kept (FR-008).

**Rationale**: Together these cover NAS, Linux and Windows hosts without probing every address
and without credentials (FR-006). Both are standard and passive from the server's point of view.

**Alternatives considered**:
- *TCP port 445 sweep of the /24 subnet*: finds everything, but it is a port scan (254
  connections), can trigger security software, and contradicts FR-006's "no connection beyond
  identification" spirit. Rejected.
- *NetBIOS name query (UDP 137)*: NetBIOS is disabled on many current Windows and NAS setups and
  is tied to the SMB1 era (Principle II). Rejected.
- *DNS-SD only*: misses most Windows PCs. Rejected as the only source.

## R2 — Which Android permissions does discovery need?

**Decision**: `NsdManager` needs only `INTERNET` (already declared). The WS-Discovery probe needs
a `WifiManager.MulticastLock`, which requires `CHANGE_WIFI_MULTICAST_STATE` (a *normal*,
install-time permission, no runtime prompt). No location or `NEARBY_WIFI_DEVICES` permission is
requested.

**Rationale**: FR-007 asks for no unexplained permission; normal permissions need no prompt, and
no dangerous permission is involved, so no rationale screen is needed. If the network is not
Wi-Fi/Ethernet (`ConnectivityManager` transport check), discovery is not started and the UI
shows "Connect to a local network to find servers".

**Notes**:
- On API < 34, `NsdManager.resolveService` allows only one resolve at a time
  (`FAILURE_ALREADY_ACTIVE`); resolves are therefore queued sequentially. On API 34+ the same
  queue is used for simplicity.
- The multicast lock is held only for the 10 s window and released in `finally`.

## R3 — How is a server's share list obtained?

**Decision**: Implement a minimal **SRVSVC `NetrShareEnum` (info level 1)** client
(`SrvsvcClient`) on top of smbj's named-pipe support: connect the `IPC$` share
(`PipeShare`), open pipe `srvsvc`, send a DCE/RPC `bind` (SRVSVC UUID
`4b324fc8-1670-01d3-1278-5a47bf6ee188` v3.0, NDR transfer syntax), then a `request` for opnum 15
and decode the NDR response. Keep only disk shares (`STYPE_DISKTREE`), drop names ending with
`$` (FR-004a). The session is opened with the user's credential through the existing
`SmbGateway`, so dialect, encryption and error mapping are reused; the same 10 s timeout as the
connection test applies.

**Rationale**: smbj has no share enumeration. The protocol subset is small and fixed (one bind,
one call, ~300 lines), fully unit-testable with recorded byte fixtures, and verified against
Samba in `sambaTest`.

**Alternatives considered**:
- *`com.rapid7.client:dcerpc` (smbj-rpc 0.12.13)*: provides `ServerService.getShares1()`, but
  pulls in Guava, commons-io and commons-lang3 (≈3.5 MB, larger attack surface) for one call.
  Rejected under "minimize third-party dependencies".
- *Try-connect to common share names*: guesswork, many failed tree connects. Rejected.

## R4 — What happens if listing is not allowed?

**Decision**: Map errors through the existing `SmbErrorMapper` (auth failure, timeout, host
unreachable). `ACCESS_DENIED` on `srvsvc` maps to a new message "This server does not allow
listing shares – enter the share name". Manual share entry stays available in every case.

## R5 — How is "remote folder not selected" represented?

**Decision**: Add a boolean `remoteFolderSelected` next to `remotePath` in settings.
`remotePath = ""` with `remoteFolderSelected = true` means *share root selected*.
Saving a server whose host or share differs from the saved one sets
`remoteFolderSelected = false` and `remotePath = ""`. Changes to domain, user name or password
keep both (FR-014).

**Migration**: if the key is missing and a server is saved, `remoteFolderSelected` reads as
`true`, so existing installs keep working (their copy target was valid before).

**Rationale**: Today a host/share change silently falls back to the share root, which is a
valid target, so the user may copy into the wrong place — the root cause of the confusion in
US2. An explicit state lets Copy Now be blocked (FR-013, SC-004).

## R6 — Which date is used for `{year}/{month}/{day}`, and in which time zone?

**Decision** (FR-017, FR-026):

| File | Source | Time zone |
|------|--------|-----------|
| Image (`image/*`, or extension jpg/jpeg/heic/heif/png/webp/dng/…) | EXIF `DateTimeOriginal`, else `DateTimeDigitized` (`androidx.exifinterface`) | Wall-clock value as stored (EXIF has no zone; the camera's local time is what users expect) |
| Video (`video/*`) | `MediaMetadataRetriever.METADATA_KEY_DATE` | Stored as UTC → converted to the device's current time zone |
| Anything else, or no/invalid value (e.g. `0000:00:00`, year < 1970) | Source last-modified time from SAF | Device time zone |
| Last-modified also unknown (0) | Folder `Unknown date` replaces the date part | — |

Every fallback is logged as WARNING `DATE_FALLBACK` with the reason (FR-020).

**Rationale**: EXIF wall-clock matches the photo's displayed date; treating it as local avoids
shifting late-evening photos into the next day.

## R7 — When and how are dates read?

**Decision**: Only when the pattern contains a variable. Dates are resolved in the
"preparing" phase, before planning, on the I/O dispatcher, streaming each file through
`ExifInterface(InputStream)` / `MediaMetadataRetriever.setDataSource(context, uri)`. Only
headers are read; nothing is cached across runs. The pre-flight confirmation dialog shows
counts and size as today; resolution happens after the user confirms.

**Rationale**: The planner needs final paths before uploading to decide skip/rename (FR-027).
Measured header reads on SAF are ~5–15 ms per file, i.e. ≤ 30 s for 1,500 files (plan goal).

## R8 — New dependency review: `androidx.exifinterface`

- **Why**: platform `android.media.ExifInterface` lacks HEIF/stream fixes on older API levels;
  the AndroidX backport is the recommended API and supports `InputStream` on API 24.
- **License**: Apache 2.0. **Maintenance**: AndroidX, 1.4.2 stable. **Vulnerabilities**: none
  known. **Size**: ~100 KB.

## R9 — Pattern-mode planning, collisions and skip (FR-022, FR-025, FR-027)

**Decision**:
- No variables in the pattern (or empty pattern): the existing `TransferPlanner` path is used
  unchanged — the local structure is mirrored. Fixed text in such a pattern is prepended
  (`Backup/` + mirrored path).
- With variables: target folder = `remotePath / resolved(pattern)`, file name = sanitized
  source name; local subfolders are dropped (flatten).
- `RemoteIndex` stores **size per path**. For each file in a resolved folder, in sorted
  original-path order:
  1. Candidate names: `name`, `name_1`, `name_2`, … (same suffix rule as `CollisionResolver`).
  2. If a candidate exists on the server (or was claimed earlier in this run) **with the same
     size** → skip (INFO "already exists").
  3. Otherwise the first candidate that is neither on the server nor claimed → copy under it;
     if it is not `name`, log WARNING `RENAMED`.
  This makes reruns stable (SC-006): the renamed copy is found again in step 2.
- Each resolved folder segment is sanitized with `FileNameSanitizer` (FR-021); changes are logged
  as `RENAMED`. Folders are created with `ensureDirectories` once per folder per run and logged
  as INFO `FOLDER_CREATED` only when they did not exist before (FR-018).

**Alternatives considered**: content hashing for duplicate detection — requires reading remote
files; rejected as too slow over SMB and out of MVP scope.

## R10 — Pattern syntax and validation (FR-019, FR-025)

**Decision**: Pattern is a `/`-separated relative path; variables are `{year}`, `{month}`,
`{day}` (case-sensitive, lowercase). Rejected with a specific message: unknown `{name}`,
unbalanced braces, empty segment (`a//b`, leading/trailing `/`), `.` or `..` segments,
backslash, length > 200 characters. Pattern stays when the server or remote folder changes
(it is a sorting rule relative to the remote folder, not a server location). The preview uses
the newest file of the selected local folder (or "today" if none) and renders the full target
`\\host\share\remote\2025\03\IMG_0001.jpg`.

## R11 — How is the UI prototype built (FR-015a)?

**Status**: **Decided** — text wireframes in `contracts/ui-contracts.md` (spec clarification; constitution 2.2.0). The candidates below are kept for history.

**Requirements for the choice**: rough look is fine, but every step, state and transition of
US1–US3 must be clickable; runs locally with sample data only (no real hosts, credentials or
user files); throwaway and separate from production code (no app code, theme or strings are
generated from it). Approval is recorded in `checklists/ui-prototype-review.md`.

**Candidates**:
- *Compose prototype* (real screens with fake state): exact look and reusable, but slower to
  iterate on flow changes before the layout is agreed; screens are still built test-first
  afterwards (Principle VI).
- *Figma*: good visuals, weaker for detailed state/flow walk-throughs.

---

# Amendment 2026-12-14 (User Stories 4–7)

## R12 — How are the Destination screen and the folder chooser overlay built (US4, FR-028–FR-031)?

**Decision**: New route `destination` with a `DestinationViewModel` and a stateless
`DestinationScreen` listing four section cards (Share, Root folder, Folder pattern, Filter).
The Root folder section opens a full-height `ModalBottomSheet` that hosts the existing folder
browser (extracted from `RemoteFolderScreen` into a reusable `FolderBrowser` composable driven
by the existing `RemoteFolderViewModel`, minus its pattern section and Change action). The
pattern editor (`PatternSection`) moves into the Folder pattern card. The `remote_folder` route
is removed; Home → `destination`; `smb_config` Save/Back → back to `destination`. When Save
reset the folder (host or share changed), `smb_config` sets a one-shot
`openFolderChooser = true` on the `destination` back-stack entry's `SavedStateHandle`, and
the Destination screen opens the overlay (FR-012).

**Saving**: Root folder on "Select this folder" (as today). Pattern: saved when valid and
changed, on focus loss of the field or when leaving the screen; invalid text is never saved
and keeps its inline error (FR-031). The FR-024 "files are not moved" notice is a dialog shown
after saving a changed pattern when an earlier copy exists (unchanged rule). Filter: every
change saved immediately (FR-036).

**Rationale**: Bottom sheet = "overlay" without leaving the screen; reusing the browser and
view model keeps the tested listing, new-folder and selection logic. SavedStateHandle result
passing is the standard Navigation-Compose pattern and survives process death.

**Alternatives**: full-screen dialog (no swipe-to-dismiss, worse on small screens); keeping
`remote_folder` as a screen (contradicts "overlay"); a separate Save button (rejected in spec
assumptions).

## R13 — How is the file filter stored and defaulted (FR-032–FR-034)?

**Decision**: DataStore keys `filter_types` (`ALL` or a comma list of `IMAGE`, `VIDEO`),
`filter_extensions` (comma list, normalized: lowercase, no dot, trimmed, de-duplicated),
`filter_range` (`ALL`, `LAST_7_DAYS`, `LAST_30_DAYS`, `THIS_YEAR`, `CUSTOM`),
`filter_from` / `filter_to` (ISO `yyyy-MM-dd`, only for `CUSTOM`). Defaults are set once by a
DataStore `DataMigration`: if `filter_types` is missing and the store already contains
`local_tree_uri` or `smb_host` (a pre-update setup) → `ALL`; otherwise `IMAGE,VIDEO` (FR-034,
SC-013). `filter_range` missing → `ALL`.

**Rationale**: a migration decides once and keeps reads simple; deciding at read time would
flip the default for a user who sets up the app after the update but before saving a filter.

**Alternatives**: a version marker key (more state, same effect); Room (overkill for
settings).

## R14 — How does the filter decide per file (FR-032, FR-033, FR-035)?

**Decision**: New pure `FileFilter` (domain) with `matchesType(file)` and
`matchesDate(date, today)`.
- Type: `ALL`, or `MediaKind.of(file)` ∈ selected kinds (existing MIME/extension rule,
  research R6), or the file name's extension (case-insensitive) ∈ extensions.
- Range: resolved once at copy start from `Clock` + device zone to a `[from, to]` of
  `LocalDate`: Last 7 days = `[today − 6, today]`, Last 30 days = `[today − 29, today]`, This
  year = `[1 Jan, 31 Dec]`, Custom = `[from, to]` inclusive. The file's date is
  `MediaDateReader.dateOf(file)` (EXIF / video metadata / last-modified, FR-026); `Unknown`
  matches only `ALL`.
- Order in the engine: list files → type filter (cheap) → if a range is set or the pattern has
  variables, read dates once for the remaining files (`READING_DATES` phase, text "Checking
  file dates…" without pattern) → range filter → plan. Dates read for the filter are reused
  for the pattern.
- Counting: `filteredFiles` = files removed by either filter; `totalFiles`/`totalBytes` count
  only the matching files. One `FILTERED` INFO log entry with the count and the filter
  description; a WARNING when all files were filtered out.

**Rationale**: type first avoids reading metadata of files that are excluded anyway; one date
read serves both features; fixed range resolution makes runs reproducible (edge case
"evaluated once").

## R15 — How do Pause, Resume and Stop work (FR-037–FR-040)?

**Decision**: New `RunControl` (domain/copy, singleton in `AppContainer`) with
`state: StateFlow<RunCommand>` (`RUN`, `PAUSE`, `STOP`), `pause()`, `resume()`, `stop()`, and
`reset()` at run start. `CopyEngine` checks it:
- Between files and before every retry/network wait.
- During a transfer: `attemptOnce` runs in a child coroutine; a watcher cancels it when the
  command leaves `RUN`. The upload loop already checks cancellation per 1 MiB chunk
  (`SmbjSession.upload`), so data transfer stops well within 5 s (SC-011). The aborted
  attempt deletes its `.part` file and does **not** count as a retry.
- `PAUSE`: emit phase `PAUSED`, log `PAUSED`, release the wake lock, suspend until the
  command is `RUN` (log `RESUMED`, reacquire the wake lock, re-connect if the session was
  dropped, retry the same file from the start) or `STOP`.
- `STOP`: delete the current `.part`, log `STOPPED` (WARNING), finish with the new status
  `STOPPED_BY_USER`; completed files stay.
- No timer ends a pause (clarification). The Android 15+ `onTimeout` and process death keep
  their 001 behavior (`INTERRUPTED`).

UI: the progress screen calls `RunControl` directly (same process); Stop shows a confirmation
dialog first. The notification gets one action — Pause or Resume — as a `PendingIntent` to
`CopyService` with `ACTION_PAUSE` / `ACTION_RESUME` (no Stop, clarification).

**Rationale**: cooperative pause through the existing cancellation points needs no change to
the gateway; deleting the partial file keeps the integrity rules simple (no resume of partial
uploads, FR-038).

**Alternatives**: keeping the half-written `.part` for byte-level resume (more integrity
risk, not required); stopping the foreground service while paused (would lose the run state
and count as interrupted).

## R16 — Which storage changes do Stop and the filter need?

**Decision**: Room schema **v2**: `copy_operations.filtered_files INTEGER NOT NULL DEFAULT 0`,
added by `MIGRATION_1_2` (`ALTER TABLE … ADD COLUMN`), covered by a `MigrationTestHelper`
test against the exported `1.json`. `OperationStatus.STOPPED_BY_USER` and the `LogAction`
values `FILTERED`, `PAUSED`, `RESUMED`, `STOPPED` are stored as names in existing `TEXT`
columns (no migration).

**Rationale**: the summary must show "filtered out" for past runs; the AppDatabase comment
already requires tested, non-destructive migrations.

## R17 — Log view order and default filter (FR-041, FR-042)

**Decision**: `OperationLogDao.entries` orders `timestamp DESC, id DESC`; `all()` (export)
stays ascending. `LogViewerUiState.selected` defaults to `{WARNING, ERROR, CRITICAL}` each time
the view opens (not persisted). The list keeps its scroll position at the top while new entries
arrive when it is already at the top.

**Rationale**: smallest change; export format and order unchanged (spec assumption).

