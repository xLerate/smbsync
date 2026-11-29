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
