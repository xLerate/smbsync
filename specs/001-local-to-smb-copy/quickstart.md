# Quickstart & Validation Guide: Local to SMB File Copy (MVP)

**Feature**: 001-local-to-smb-copy | **Date**: 2026-11-29 | **Plan**: [plan.md](plan.md)

This guide shows how to build the app, run every test layer, and validate the feature end to end.
For type and interface details, see [data-model.md](data-model.md) and [contracts/](contracts/).

## Prerequisites

| Tool | Version | Check |
|------|---------|-------|
| JDK | 17 (Gradle toolchain; JDK 21 also works as the launcher) | `java -version` |
| Android SDK | platform 37, build-tools 36, emulator images API 24 and API 36 | `sdkmanager --list_installed` |
| Docker | any recent version (for Samba tests) | `docker info` |
| Device/emulator | API 24 and API 36 AVDs | `emulator -list-avds` |

## Build and static checks

```bash
./gradlew spotlessCheck lintDebug        # formatting (ktlint) + Android Lint, must be clean
./gradlew assembleDebug                  # builds app/build/outputs/apk/debug/app-debug.apk
```

Expected: `BUILD SUCCESSFUL`, and no `.java` files remain in `app/src`:

```bash
find app/src -name '*.java' | wc -l      # → 0 after the Kotlin migration phase
```

## Test layers

```bash
./gradlew testDebugUnitTest              # JVM: domain, ViewModels, fakes, Robolectric (Room/DataStore/Compose)
./gradlew sambaTest                      # JVM: SmbGateway contract tests against Samba container (needs Docker)
./gradlew koverVerify                    # >80% line coverage on domain/ and data/smb/
./gradlew connectedDebugAndroidTest      # device: SAF, foreground service, notification, Keystore, API-24 smoke
NVD_API_KEY=… ./gradlew dependencyCheckAnalyze   # known-vulnerability scan; fails on CVSS ≥ 7
```

Expected:
- All tasks pass.
- `sambaTest` starts the container from `testing/samba/Dockerfile` with these shares:
  - `public`
  - `encrypted`: `smb encrypt = required`
  - `tiny`: 1 MiB tmpfs
  - `readonly`

## Manual Samba for device testing

```bash
docker build -t smbsync-samba testing/samba
docker run --rm -d --name smbsync-samba -p 1445:445 smbsync-samba
```

- **Emulator**: the debug build reads the SMB port override from `BuildConfig.SMB_TEST_PORT`
  (debug only, default 445). Use host `10.0.2.2` with port 1445.
- **Physical device on the LAN**: run the container with `-p 445:445` (requires root/rootless
  configuration) or use a NAS.
- **Credentials**: user `smbtest`, password `smbtest-pass` (test-only, defined in the
  Dockerfile).

## End-to-end validation scenarios

Each scenario lists the spec references it proves. Run each on API 24 and API 36.

| # | Scenario | Steps | Expected |
|---|----------|-------|----------|
| E1 | First-run workflow (SC-001) | Fresh install → select local folder with 3 nested files → configure server → Test → Save → select remote folder → Copy Now → Confirm | Confirmation shows 3 files and the total size. Summary: copied 3. Remote tree mirrors the subfolders (FR-016). Under 5 min. |
| E2 | Test Connection errors (FR-009, SC-003) | Test with (a) wrong password, (b) share `nope`, (c) host `10.255.255.1`, (d) server stopped | Typed message each time; (c) and (d) answer within 10 s. |
| E2b | Copy Now pre-flight (FR-022) | (a) Change the server password, then tap Copy Now; (b) delete the selected remote folder on the server, then tap Copy Now | (a) "Authentication failed", (b) "Remote folder not found", each within 10 s. No confirmation dialog, no operation row, no log entries. |
| E3 | Encryption visibility (Principle II) | Test against the `encrypted` share | Success with an "Encrypted" badge; log entry `CONNECTED … SMB 3.1.1, encrypted`. |
| E4 | Skip existing (FR-025) | Run E1 a second time | Summary: skipped 3, copied 0. INFO "already exists" for each. |
| E5 | Sanitization and collision (FR-036) | Local files `a:b.txt` and `a?b.txt` | Remote has `a_b.txt` and `a_b_1.txt` (sorted order). Two WARNING `RENAMED` entries. A second run skips both. |
| E6 | Unattended and locked (SC-004/005, FR-019, FR-034) | Copy 500 files (~2 GB), lock the screen immediately | Notification progress updates while locked. The progress screen shows an ETA ("Calculating…" for the first 3 s). Completes with no prompts. |
| E7 | Network loss (FR-031, SC-008) | During E6, turn Wi-Fi off for 60 s, then on | Notification shows "Waiting for network…". Resumes 30 s or less after Wi-Fi returns. No duplicates. 100% accounted for. |
| E8 | Disk full (FR-023) | Target the `tiny` share with 3 × 600 KB files | File 1 copied. File 2 hits disk full, logged CRITICAL. Status `STOPPED_DISK_FULL`; files 2–3 failed "insufficient space". No `.part` left. |
| E9 | Process death (FR-037, FR-035) | During a copy: `adb shell am kill com.modernsmbsync` (or `adb shell am force-stop`), then relaunch | Home shows an "interrupted" banner, with a WARNING in the log. Copy Now again: the leftover `.part` is deleted (INFO), copied files are skipped, and the rest are copied. |
| E10 | No partial final files (SC-006, SC-012) | After E7, E8 and E9, list the remote tree | No file under a final name differs in size from its source. No `*.smbsync.part` remains after a completed run. |
| E11 | Logs (FR-029, SC-009/010) | Open logs → filter ERROR only → Export | Only ERROR entries shown. The exported `.txt` opens and contains readable reasons. |
| E12 | Credentials (FR-007/008, SC-013) | `grep -r smbtest-pass` over `adb shell run-as com.modernsmbsync` files, the exported log and logcat | No matches. |
| E13 | Notification denied (API 36) | Deny POST_NOTIFICATIONS, then Copy Now | The copy runs. In-app progress is shown with an inline note. The summary is reached. |
| E14 | 1000+ files (SC-002) | Copy 1,500 small files while watching the Android Studio memory profiler | Completes; heap stays flat (no growth per file). |
| E15 | Battery (SC-014) | 60 min of continuous transfer on a physical device, `adb shell dumpsys batterystats` | Under 10% per hour of drain attributed to the app. |
| E16 | Smooth UI (SC-011) | Debug build. (a) Create 2,000 subfolders in the `public` share (`docker exec <container> sh -c 'i=1; while [ $i -le 2000 ]; do mkdir -p /shares/public/many/d$i; i=$((i+1)); done'`), open Select Remote Folder → `many`, and fling top to bottom and back. (b) After E14, open that operation's logs (≥ 1,500 entries) and do the same. (c) Run `adb shell dumpsys gfxinfo com.modernsmbsync reset` before and `adb shell dumpsys gfxinfo com.modernsmbsync` after each list. | No visible stutter in either list. The "Janky frames" percentage is recorded in validation.md for reference. During E1–E16, logcat shows no `StrictMode` violations whose stack trace contains `com.modernsmbsync`. |

## Definition of done for this feature

- [ ] Kotlin Migration Gate complete: zero `.java` files, and RxJava, Gson, jcifs-ng and
      `security-crypto` removed.
- [ ] All four test commands pass. `koverVerify` passes. `dependencyCheckAnalyze` reports nothing at CVSS ≥ 7 (or each is suppressed with a justification).
- [ ] E1–E14 and E16 pass on API 24 and API 36. E15 passes on one physical device.
- [ ] `checklists/security-review.md` is complete, with no open findings (or each one explicitly accepted).
- [ ] `spotlessCheck` and `lintDebug` are clean.
- [ ] README updated: setup, Samba test instructions, permissions explanation.
