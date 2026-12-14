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

**Decision**: **A2UI prototype** (Google A2UI 1.0, Apache-2.0). The four affected screens and
all their states are written as A2UI v1.0 component messages (built with small TypeScript
helpers in `prototype/src/screens.ts` instead of hand-written JSON) and rendered locally in the browser
with the `@a2ui/lit` renderer from npm (basic component catalog). A small local stub handles
button actions by swapping to the next message set, so the full click-through flow of US1–US3
works without an agent, backend or network access. Location: `prototype/` in the repository
root (not part of the Gradle build). Run with `npm install && npm run dev`. Approval is
recorded in `checklists/ui-prototype-review.md`.

**Rationale**: the user needs a quick, rough idea of the app with the UX flow shown in detail;
the visual look does not need to match Material 3. JSON screens are fast to change during
review, and the prototype is clearly separated from production code.

**Constraints**: throwaway; no app code, theme or strings are generated from it. Sample data
only (no real hosts, credentials or user files). The hosted A2UI Composer is not used, so
nothing is sent to third-party sites.

**Alternatives considered**:
- *Compose prototype* (real screens with fake state): exact look and reusable, but slower to
  iterate on flow changes before the layout is agreed. Rejected by the user for this step; the
  stateless screens are still built test-first afterwards (Principle VI).
- *Figma*: good visuals, weaker for detailed state/flow walk-throughs.
