# Manual Validation Log: Local-to-SMB Copy

Results of the manual quickstart.md E-scenarios. Emulator: Pixel 9 Pro AVD, debug build with
`-PsmbTestPort=1445`, host `10.0.2.2`, Samba container `smbsync-samba`. Timings were measured
from tapping the button to the message appearing, using a uiautomator script (they include
~5 s of UI-dump overhead).

| Scenario | Date | API level | Result | Notes |
|----------|------|-----------|--------|-------|
| E2a wrong password | 2026-11-29 | 36 | PASS | "Sign-in failed - check username and password" |
| E2b share `nope` | 2026-11-29 | 36 | PASS | "Share not found on the server" |
| E2c host `10.255.255.1` | 2026-11-29 | 36 | PASS | "The server did not respond in time" (8.4 s, under 10 s) |
| E2d server stopped | 2026-11-29 | 36 | PASS | "Server not reachable - check the address and your network" (under 10 s) |
| E3 `encrypted` share | 2026-11-29 | 36 | PASS (partial) | "Connected (SMB 3.1.1)" with an "Encrypted" badge. The `CONNECTED` log entry is checked again after US4 (T070). |
| E3 save and reopen | 2026-11-29 | 36 | PASS | Home shows `\\10.0.2.2\encrypted`. Reopening shows the stored-password placeholder, and testing with the stored password succeeds. Logcat has no `smbtest-pass`. |
| US3 browse `a` → `a/b` | 2026-11-29 | 36 | PASS | Root lists `a`; breadcrumb `public › a › b`; Up works |
| US3 select and persist | 2026-11-29 | 36 | PASS | Home shows `\\10.0.2.2\public\a\b`, also after relaunch |
| US3 server stopped mid-browse | 2026-11-29 | 36 | PASS | "Server not reachable" with Retry; Retry lists again after restart |
| E2/E3 on API 24 | — | 24 | PENDING | No API 24 emulator image available |
| E1 first copy | 2026-11-29 | 36 | PASS | Fresh install, `Pictures/e1` (3 nested files, 17 B) → `public/e1`. Confirm dialog "Copy 3 files (17 B) to \\10.0.2.2\public\e1?", notification rationale then system prompt. Copied 3; remote tree and contents identical. |
| E3 `CONNECTED` log entry | 2026-11-29 | 36 | PASS | Log shows "Connected (SMB 3.1.1, signing off, encryption on)". Closes the E3 partial above. |
| E2b during copy (password / folder) | 2026-11-29 | 36 | PASS | Password changed on the server: "Sign-in failed - check username and password" in 2.2 s. Remote folder renamed: "Remote folder not found" in 2.1 s. No dialog, no operation or log rows created. |
| E4 second run | 2026-11-29 | 36 | PASS | Skipped 3, each logged "Skipped: already exists". |
| E5 name sanitizing | 2026-11-29 | 36 | PASS (variant) | Android shared storage rejects `: ? * " < > \| \\` in file names (API 36, no root), so the literal case cannot be created. Reserved-name variant used instead: `CON.txt` → `_CON_1.txt` (WARNING, because `_CON.txt` exists and keeps its name), `end.` → `end` (WARNING). Second run skipped all 6. |
| E6 large copy, screen locked | 2026-11-29 | 36 | PASS (scaled) | Only ~590 MB free on the emulator, so 500 × 800 KB = 390.6 MB in 10 folders. "Calculating…" for ~3 s, then a time estimate; ~4–5 MB/s. The notification kept updating while locked. Finished in 83 s with no prompts; 500 files at full size, no `.part`. |
| E7 network loss | 2026-11-29 | 36 | FAIL → fixed | First run: after the network came back, the in-flight file failed 5 times with "unexpected error" and its `.part` remained. Cause: the dropped session's write handle stays open on the server, and the `.part` was opened with read-only sharing, so the retry got a sharing violation. Fixed in `e79a068` (red test `8062e48` in `SmbjGatewaySambaTest`). |
| E7 network loss (rerun) | 2026-11-29 | 36 | PASS | 250 × 800 KB, airplane mode for 60 s. "Waiting for network…" in the notification and the app 3.1 s after the cut; WAITING_FOR_NETWORK (ERROR) / NETWORK_RESTORED (INFO) logged; transfer resumed 3.3 s after the network returned. Copied 249, skipped 1, failed 0. The skip: the cut hit the final rename of `dir0/f70.jpg`, the server completed it, so the retry found the file and skipped it ("created during the copy"). The file is complete (full size). |
| E9 process death | 2026-11-29 | 36 | PASS | `kill -9` 12 s into the copy (65 copied, 1 `.part`). Relaunch: "Last copy was interrupted" banner plus "View log"; WARNING OPERATION_INTERRUPTED logged. Copy Now: `dir1/f221.jpg.smbsync.part` removed (INFO), copied 185, skipped 65, failed 0. |
| E10 no partial files | 2026-11-29 | 36 | PASS | After E7 and E9: every remote file is 819200 B, no `*.smbsync.part` anywhere on the share. |
| E11 log filter and export | 2026-11-29 | 36 | PASS | Deselecting Info/Error/Critical leaves only WARNING entries. Export via the system file picker saved `smbsync-log-20261129-2049.txt` with a "Log exported" snackbar. The export contains all entries, not just the filtered ones. |
| E12 no password leaks | 2026-11-29 | 36 | PASS | `smbtest-pass` (plain or base64) found nowhere in the app's private files (database, DataStore), the log export, or logcat. |
| E13 notifications denied | 2026-11-29 | 36 | PASS | Rationale → Continue → "Don't allow": the copy still ran to the summary (copied 1, skipped 6). Home shows the "Notifications are off…" note. |
| E14 1,500 files | 2026-11-29 | 36 | PASS | 1,500 small files plus 250 existing: copied 1500, skipped 250 in 85 s. Java heap sampled every ~7 s stayed flat at 14.6–16.0 MB (total PSS 128–137 MB). |
| E16 smooth UI | 2026-11-29 | 36 | PASS (reference) | Emulator uses software rendering (`ro.hardware.egl=emulation`), so jank is emulator-bound. The system Settings app list, flung the same way, has 57.5% janky frames (median 53 ms). (a) 2,000-folder remote list: 48.4% janky, median 48 ms, p99 250 ms. (b) E14 log list (1,750 entries): 17.6% janky, median 40 ms, p99 81 ms. No StrictMode violations from `com.modernsmbsync` in logcat (logcat cleared before E16, so E16 only). Repeat on a physical device for a meaningful number. |
| Phone: idle browser session | 2026-11-29 | 37 | FAIL → fixed | Samsung SM-S948B (Android 17, Wi-Fi, host `192.168.2.162`). Browser left open for a few minutes: the server session disappeared (`smbstatus` empty within ~1 min), and the next listing showed "Server not reachable" until Retry. The browser now reconnects once, silently, when a reused session fails with a connection error. Fixed in `599c1b7` (red test `ffb164f`); after the fix, opening a folder after 4 idle minutes listed it without an error. |
| Phone: StrictMode | 2026-11-29 | 37 | FAIL → fixed | `SmbjGateway.testConnection` closed its session (network logoff) on the main thread. It now closes on the IO dispatcher; covered by `SmbjSmokeTest.testConnectionDoesNoNetworkIoOnTheMainThread` (same commits). Other main-thread reports during the folder picker come from Samsung system code (`ASKSManagerService`, `IdsController`), not from the app. |
| Phone: E1 first copy | 2026-11-29 | 37 | PASS | `Pictures/smbsync-test/small` (3 nested files, 9 B) → `public/phone-small`. Confirm dialog, notification rationale, then system prompt. Copied 3; remote tree identical. |
| Phone: E4 second run | 2026-11-29 | 37 | PASS | Copied 0, skipped 3. |
| Phone: E7a Wi-Fi off, mobile data on | 2026-11-29 | 37 | PASS | 300 × 4 MB (1.2 GB) → `public/phone-big`, Wi-Fi off for 60 s at file 8. "Waiting for network…" after ~6 s (the server is not reachable over mobile data); resumed ~24 s after Wi-Fi was turned back on (reconnect and validation time). Copied 300, failed 0; all files full size, no `.part`. |
| Phone: E7b airplane mode | 2026-11-29 | 37 | PASS | Same data, airplane mode for 60 s at file 35. "Waiting for network…" after ~6 s; resumed ~12 s after airplane mode ended. Copied 299, skipped 1 (the cut hit the final rename, as in the emulator E7), failed 0; 300 files full size, no `.part`. |
| Phone: E9 process death | 2026-11-29 | 37 | PASS | `kill -9` 12 s in (22 files and 1 `.part` on the server). Relaunch: "Last copy was interrupted" banner; WARNING OPERATION_INTERRUPTED logged. Rerun: PART_FILE_REMOVED, copied 278, skipped 22, failed 0; 300 files full size, no `.part`. The interrupted row shows 0 copied because counters are saved every 50 files (data-model.md). |
| Phone: E16 smooth UI | 2026-11-29 | 37 | PASS | 120 Hz display, 8 flings down and back up. (a) 2,000-folder remote list: 948 frames, 1.79% janky, median 5 ms, p99 13 ms. (b) Log list (~305 entries): 931 frames, 1.07% janky, median 5 ms, p99 9 ms. No StrictMode violations from `com.modernsmbsync` during E16. |
| T109 keep modified time | 2026-11-30 | 36 | PASS | After Copy Now, the remote `a.txt` and `sub/b.txt` have the source last-modified time, not the copy time. |
| T108 final gate | 2026-11-30 | 36 | PASS | `spotlessCheck lintDebug testDebugUnitTest koverVerify assembleDebug assembleRelease connectedDebugAndroidTest` (20/20 device tests) and `sambaTest` all green. |
| E1–E16 on API 24 | — | 24 | PENDING | No API 24 emulator image available |
| E15 battery | — | — | PENDING | Needs a physical device |
