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
