# Data Model: Usability Enhancements

**Feature**: 002-usability-enhancements | **Date**: 2026-12-14 | **Plan**: [plan.md](plan.md)

Only additions and changes to the 001 model ([../001-local-to-smb-copy/data-model.md](../001-local-to-smb-copy/data-model.md)) are listed.

## Persisted settings (DataStore Preferences)

| Key | Type | Default when missing | Meaning |
|-----|------|----------------------|---------|
| `smb_remote_selected` | Boolean | `true` if `smb_host` is set, else `false` | A remote folder was chosen for the saved server and share (`smb_remote_path` = `""` then means the share root). Migration-free: old installs keep their target (research R5). |
| `path_pattern` | String | `""` | Target path pattern relative to the remote folder (research R10). `""` = mirror local structure (001 behavior). |

No Room schema change. Two new `LogAction` values are stored as enum names (existing
`TEXT` column), so no migration is needed.

## SmbConnection (changed)

```text
SmbConnection(host, share, domain, username, remotePath, remoteFolderSelected: Boolean)
```

**Rules**
- `withServer(host, share, domain, username)`: if `host` (case-insensitive) or `share`
  (case-insensitive) differs from the current value → `remotePath = ""`,
  `remoteFolderSelected = false`; else both are kept (FR-012, FR-014).
- `displayPath()` unchanged; `remoteFolderSelected = false` is shown as "Select a folder on
  `\\host\share`" by the UI, never as the share root.

## DiscoveredServer (new, in memory only)

| Field | Type | Rule |
|-------|------|------|
| `address` | String | IPv4 literal; identity key (FR-002) |
| `displayName` | String | DNS-SD instance name, else reverse-DNS host name, else `address`; trimmed, control characters removed, max 63 chars |
| `source` | enum `DNS_SD`, `WS_DISCOVERY` | DNS-SD wins on merge |
| `isCurrent` | Boolean | `address` or `displayName` equals the saved host (case-insensitive) (US1 scenario 5) |

Lifecycle: created during a scan, discarded when the sheet closes; only `address` is copied into
the server form on selection.

**DiscoveryState**: `Idle` → `Scanning(servers)` → `Finished(servers)` |
`Unavailable(reason: NO_LOCAL_NETWORK | FAILED)`. Stop or 10 s timeout → `Finished`.

## ShareInfo (new, in memory only)

| Field | Type | Rule |
|-------|------|------|
| `name` | String | From NetrShareEnum level 1; entries with type ≠ disk or name ending in `$` are dropped |
| `remark` | String | Optional comment, shown as secondary text, max 120 chars |

Sorted by name (case-insensitive). **ShareListState**: `Idle` → `Loading` → `Loaded(shares)` |
`Empty` | `Failed(SmbErrorType)`.

## SetupStep / StepState (new, derived)

Derived in `domain/setup/SetupSteps.kt` from local folder, connection, password presence and
network state. Never persisted.

| Step | `READY` when | `NEEDS_ATTENTION` when | `BLOCKED` when |
|------|--------------|------------------------|----------------|
| `LOCAL_FOLDER` | folder selected and permission valid | permission lost | — |
| `DESTINATION` | connection saved, password stored and `remoteFolderSelected` | connection saved and (password missing or `remoteFolderSelected = false`) | — |
| `COPY` | all previous `READY` and online | offline | any previous step not `READY` |

`NOT_SET` applies to `LOCAL_FOLDER` and `DESTINATION` when nothing is saved. `DESTINATION`
combines server, share and remote folder (FR-009); its NEEDS_ATTENTION reason distinguishes
"Select a folder on `\\host\share`" from "Password missing". Each non-`READY` state
carries a reason string resource (FR-011, FR-013). `CopyBlocker` gains `REMOTE_FOLDER`.

## PathPattern (new)

```text
PathPattern.parse(text): PatternResult = Valid(PathPattern) | Invalid(PatternError, position)
PathPattern.segments: List<Segment>, Segment = list of Literal(text) | Variable(YEAR|MONTH|DAY)
PathPattern.hasVariables: Boolean
```

**PatternError**: `UNKNOWN_VARIABLE(name)`, `UNBALANCED_BRACE`, `EMPTY_SEGMENT`,
`DOT_SEGMENT`, `BACKSLASH`, `TOO_LONG` (> 200 chars). Empty text is valid with no segments.

**Formatting**: `YEAR` → 4 digits, `MONTH` → 2 digits (01–12), `DAY` → 2 digits (01–31).
If the date is `Unknown`, every segment that contains a variable collapses into a single
segment `Unknown date` (e.g. `Photos/{year}/{month}` → `Photos/Unknown date`).

## FileDate (new)

```text
FileDate = Known(localDate: LocalDate, source: EXIF | VIDEO_METADATA | LAST_MODIFIED) | Unknown
```

Resolution order and time zones: research R6. A result with source `LAST_MODIFIED` for an
image or video, or `Unknown`, produces one WARNING `DATE_FALLBACK` log entry per file.

## ResolvedTarget (new)

| Field | Type | Meaning |
|-------|------|---------|
| `folder` | String | Sanitized folder relative to the remote folder, `/`-separated |
| `date` | FileDate | Used for logging and preview |
| `sanitizedSegments` | List<Pair<String,String>> | Original → sanitized folder names, for `RENAMED` log entries |

## RemoteIndex (changed)

Stores `lowercase(path) → sizeBytes` instead of a path set (`RemoteEntry.sizeBytes` is already
listed). New queries: `sizeOf(path): Long?`, `add(path, size)`. Existing `contains(path)`
unchanged for mirror mode.

## PlannedFile (changed)

Gains `createsFolder: String?` — the resolved folder for pattern mode, used to create each folder
once and log `FOLDER_CREATED` if it did not exist in the index.

## LogAction (changed)

| New value | Severity | When |
|-----------|----------|------|
| `FOLDER_CREATED` | INFO | A resolved folder did not exist and was created (FR-018) |
| `DATE_FALLBACK` | WARNING | A file used last-modified date or `Unknown date` (FR-020, FR-026) |

`RENAMED` (existing) is reused for clash renames (FR-027) and sanitized folder segments (FR-021).

---

# Amendment 2026-12-14 (User Stories 4–7)

## Persisted settings (added keys)

| Key | Type | Default when missing | Meaning |
|-----|------|----------------------|---------|
| `filter_types` | String | set once by migration: `ALL` if `local_tree_uri` or `smb_host` exists, else `IMAGE,VIDEO` (research R13) | `ALL`, or comma list of `IMAGE`, `VIDEO` |
| `filter_extensions` | String | `""` | Comma list of extra extensions, normalized (lowercase, no dot, trimmed, unique) |
| `filter_range` | String | `ALL` | `ALL`, `LAST_7_DAYS`, `LAST_30_DAYS`, `THIS_YEAR`, `CUSTOM` |
| `filter_from`, `filter_to` | String (ISO date) | absent | Only for `CUSTOM`; both inclusive |

## FileFilter (new, `domain/filter`)

```text
FileFilter(types: TypeSelection, range: TimeRange)
TypeSelection = All | Selected(kinds: Set<MediaKind /* IMAGE, VIDEO */>, extensions: Set<String>)
TimeRange     = All | Last7Days | Last30Days | ThisYear | Custom(from: LocalDate, to: LocalDate)
```

**Validation**
- `Selected` needs at least one kind or extension ("Select at least one file type").
- Extension: after normalization `[a-z0-9]{1,10}`; `/`, `\`, `*`, `.` inside → rejected with
  the entry named.
- `Custom`: `from ≤ to`, otherwise "Start date is after end date".
- `isRestrictive` = not (`All` types and `All` range): drives the home third line (FR-010).

**Evaluation** (research R14): `bounds(today)` → `ClosedRange<LocalDate>?` once per run;
`matchesType(file)`, `matchesDate(FileDate)` (`Unknown` → only `All`).

**Summary text** for Home and log, e.g. `Images, Videos · Last 30 days`,
`Images, pdf · 2025-01-01 – 2025-03-31`, `All file types · This year`.

## RunCommand / RunControl (new, in memory only)

```text
RunCommand = RUN | PAUSE | STOP
```

| From | Event | To | Effect |
|------|-------|----|--------|
| RUN | pause() | PAUSE | current attempt aborted, `.part` deleted, phase `PAUSED`, log `PAUSED` |
| PAUSE | resume() | RUN | log `RESUMED`, same file restarted |
| RUN / PAUSE | stop() (after confirmation in UI) | STOP | `.part` deleted, log `STOPPED`, status `STOPPED_BY_USER` |
| any | run starts | RUN | `reset()` |

`stop()` is idempotent; `pause()`/`resume()` are ignored in `STOP`.

## CopyPhase (changed)

Adds `PAUSED`. `READING_DATES` is also used for the time filter without a pattern.

## CopyOperation / `copy_operations` (changed, Room v2)

- New field `filteredFiles: Int` / column `filtered_files INTEGER NOT NULL DEFAULT 0`
  (`MIGRATION_1_2`, research R16).
- `totalFiles` / `totalBytes` count only files that match the filter.
- `OperationStatus` adds `STOPPED_BY_USER` (summary "Stopped by user").

## LogAction (changed)

Adds `FILTERED` (INFO; WARNING when every file was filtered out), `PAUSED` (INFO), `RESUMED`
(INFO), `STOPPED` (WARNING).

## SetupStep detail (changed, home)

Destination detail becomes three fields: `sharePath` (`\\host\share`), `folderLine`
(`/<remotePath>` + `/<pattern>` if set, or "Select a folder"), `filterLine` (summary text, only
when `isRestrictive`).

