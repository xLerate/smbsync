# Quickstart & Validation Guide: Usability Enhancements

**Feature**: 002-usability-enhancements | **Date**: 2026-12-14 | **Plan**: [plan.md](plan.md)

Build, test layers, Samba container and emulator setup are unchanged from
[../001-local-to-smb-copy/quickstart.md](../001-local-to-smb-copy/quickstart.md).

## Automated checks

```bash
./gradlew spotlessCheck lintDebug
./gradlew testDebugUnitTest          # pattern, planner, SRVSVC codec, discovery parsers, Compose UI
./gradlew sambaTest                  # adds share listing against the Samba container
./gradlew connectedDebugAndroidTest -PsmbTestPort=1445   # adds media date reader on device
./gradlew koverVerify
```

## Test data

```bash
# Samba with mDNS + WS-Discovery announcements for discovery tests (host network, Linux):
docker run --rm -d --name smbsync-samba-lan --network host smbsync-samba
# (the image must run avahi-daemon and wsdd; see tasks for the Dockerfile change)

# Photos with known EXIF dates (exiftool on the host), pushed to the emulator:
exiftool -DateTimeOriginal="2025:03:07 21:30:00" -o p1.jpg base.jpg
exiftool -DateTimeOriginal="2025:04:01 08:00:00" -o p2.jpg base.jpg
exiftool -all= -o nodate.jpg base.jpg && touch -d 2024-12-24 nodate.jpg
adb push p1.jpg p2.jpg nodate.jpg /sdcard/Pictures/e2/
adb push p1.jpg /sdcard/Pictures/e2/sub/IMG_X.jpg && adb push p2.jpg /sdcard/Pictures/e2/IMG_X.jpg
```

Discovery cannot be tested from the emulator (its NAT network has no multicast to the host);
run D1–D4 on a physical device on the same LAN as the server.

## End-to-end validation scenarios

| # | Scenario | Steps | Expected |
|---|----------|-------|----------|
| D1 | Discover NAS/Samba (US1, SC-002) | Physical device, same Wi-Fi as `smbsync-samba-lan` → Destination → Share → list icon in Server | Server appears with name and IP within 10 s; tapping fills the host field. |
| D2 | Discover Windows (R1) | Windows PC with network discovery on | PC appears (WS-Discovery) within 10 s. |
| D3 | Nothing found / no LAN (FR-005) | Mobile data only, then a Wi-Fi without servers | "Connect to Wi-Fi…" resp. "No servers found…"; manual entry works. |
| D4 | Current server marked (US1-5) | Saved server is on the network | Its entry shows "Current". |
| S1 | Share list (FR-004a) | Host `10.0.2.2`, user `smbtest`, password → list icon in Share | `public`, `encrypted`, `readonly` listed; no `IPC$`; picking fills the field. |
| S2 | Share list errors | Wrong password → list icon in Share | "Sign-in failed…"; share field still editable. |
| U1 | Destination step (US2-1/2/3/6) | Fresh install → Home → tap Destination | Destination NOT_SET; tap opens server setup, Save opens the folder picker, Select returns home with `\\10.0.2.2\public\…`, all READY, Copy Now enabled. Tapping Destination again opens the folder picker directly. |
| U2 | Server change resets folder (US2-4/5, SC-004) | Remote folder `a/b` selected → Destination → Change → share `encrypted` → Save | No dialog; folder picker of `\\10.0.2.2\encrypted` opens. Back without Select → Destination "Select a folder on `\\10.0.2.2\encrypted`", Copy Now disabled with reason. |
| U3 | Credentials only (FR-014) | Destination → Change → change only the password → Save | Folder picker opens with the folder kept; Back → Destination still READY. |
| P1 | Pattern editor (FR-019) | Remote folder → pattern `Photos/{year}/{month}` | Preview `…\Photos\2025\04\…` for newest file; `{hour}` shows "Unknown variable {hour}…" and disables Select. |
| P2 | Date folders (US3-1/2/3, SC-006) | Copy `Pictures/e2` with P1's pattern | `Photos/2025/03/p1.jpg`, `Photos/2025/04/p2.jpg`, `Photos/2024/12/nodate.jpg`; INFO `FOLDER_CREATED` per new folder; WARNING `DATE_FALLBACK` for `nodate.jpg`. `p1` taken 21:30 stays in March (no time-zone shift). |
| P3 | Flatten + clash (FR-022, FR-027) | Same run as P2 (`IMG_X.jpg` and `sub/IMG_X.jpg`, different months → no clash); then copy two different `IMG_X.jpg` with the same date | Same-date pair: one `IMG_X.jpg`, one `IMG_X_1.jpg`, WARNING `RENAMED`. No `sub/` folder on the server. |
| P4 | Rerun stable (FR-027) | Run P2/P3 again | All skipped ("already exists"), nothing renamed, no new files. |
| P5 | No variables (FR-022, SC-008) | Clear pattern → run 001 E1/E4 | Behavior identical to 001 (mirrored tree, skip on rerun). |
| P6 | Pattern change (FR-024) | Change pattern to `{year}` → Select | Info dialog; next copy writes `2025/…`; old `Photos/…` untouched. |
| P7 | Video date | Phone video recorded 2025-01-05 | Lands in `…/2025/01/`. |
| R1 | Regression | 001 E1–E14, E16 (API 36) | Still pass. |

---

## Amendment 2026-12-14 — scenarios for US4–US7

Automated: same commands as above; additionally the Room migration test runs in
`connectedDebugAndroidTest` (`AppDatabaseMigrationTest`).

| ID | Steps | Expected |
|----|-------|----------|
| F1 | Fresh install, open Destination | Later sections dimmed until a share is set; Filter = Images + Videos, All time |
| F2 | Existing 001 setup, update app | Filter = All file types (R13) |
| F3 | Folder with jpg, mp4, pdf, txt; filter Images+Videos+`pdf`; copy | jpg/mp4/pdf copied, txt counted "Filtered out 1" |
| F4 | Range Last 7 days on photos dated 3 and 40 days ago | Only the recent one copied; "Checking file dates…" shown |
| F5 | Filter excludes everything | Summary 0 copied, WARNING "No files match the filter" |
| F6 | Invalid extension `a/b`, start > end, no type | Inline errors; last valid filter kept |
| S1 | Destination → Share, change share, Save | Folder reset; folder picker opens; back leads to Destination |
| C1 | Copy a large file, tap Pause | Within 5 s "Paused"; no `.part` on server; notification shows Resume |
| C2 | Resume (screen or notification) | Same file restarts and completes; log PAUSED/RESUMED |
| C3 | Stop → Cancel; then Stop → Stop | First keeps running; second ends "Stopped by user", no `.part` |
| C4 | Pause, leave for hours | Run stays paused, no wake lock |
| L1 | Open log after a run with warnings | Newest first; Info hidden; turning Info on shows all |
| H1 | Home after setup with pattern + filter | Titles without numbers; 3 Destination lines as in ui-contracts |

## Amendment 2 — scenarios for US8

| ID | Steps | Expected |
|----|-------|----------|
| U1 | Open Destination | Four rows with current values; Folder/Pattern/Filter dimmed with "Choose a share first" until a share is set |
| U2 | Share → list icon in Server, then list icon in Share | Both pickers full-screen with the same layout: ←, ⟳ (✕ while searching), status line, ✓ current, "Enter manually" |
| U3 | Root folder → open a subfolder → "Use this folder" | Back on Destination, row shows the folder, snackbar "Saved" |
| U4 | Folder pattern → change → ← | "Discard changes?"; Discard keeps the old pattern |
| U5 | Filter → change → Save | Back on Destination, row shows the new filter, snackbar "Saved" |
