# Simple SMB Sync

[![CI](https://github.com/xLerate/smbsync/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/xLerate/smbsync/actions/workflows/ci.yml)

An Android app that copies a local folder (picked with the Storage Access Framework) to a folder
on an SMB 2/3 share. Copies run unattended in a foreground service, skip files that already exist,
and are written to the server as `.smbsync.part` files that are renamed only after the size checks
out. Every run is logged with INFO / WARNING / ERROR / CRITICAL entries that you can filter and
export.

Feature specs, plans and tasks: [`specs/001-local-to-smb-copy/`](specs/001-local-to-smb-copy/),
[`specs/002-usability-enhancements/`](specs/002-usability-enhancements/) and
[`specs/003-play-store-launch/`](specs/003-play-store-launch/).

Every push and pull request to `main` runs the `check` workflow (format, lint, unit, Samba and
coverage checks); `main` accepts changes only through pull requests with a green check. Releases
are built from `vX.Y.Z` tags, see [`RELEASING.md`](RELEASING.md).

## Features

- Pick a local source folder (SAF; the read permission is persisted).
- Configure an SMB server (host, share, domain, user, password) and test the connection. The test
  shows the negotiated dialect and whether signing and encryption are on.
- Find servers on the local network (see [Server discovery](#server-discovery)) and pick a share
  from the server's share list instead of typing it.
- Home screen as three steps (Local folder, Destination, Copy), each showing whether it is
  ready, needs attention or not set. Destination shows `\\server\share` on the first line, the
  root folder plus folder pattern (for example `/Handy/{year}/{month}`) on the second, and the
  file filter on a third line when it restricts anything.
- Destination screen as a list of four rows (Share, Root folder, Folder pattern, Filter), each
  showing its current value and opening its own screen. Server, share and root folder are chosen
  in the same full-screen picker layout (⟳ to reload, ✓ marks the current entry, "Enter
  manually" where typing is possible; the folder picker adds "+ New folder" and "Use this
  folder"). The share, pattern and filter screens save only with their Save button; leaving with
  unsaved changes asks "Discard changes?", and saving shows "Saved". Saving a different server or
  share resets the root folder and opens the folder picker; Copy Now stays disabled until a folder
  is picked. Changing only the user name or password keeps it.
- Optional folder pattern to sort files by date (see [Folder pattern](#folder-pattern)).
- File filter by type (Images, Videos and/or extensions such as `pdf, txt`) and time range (All
  time, last 7 / 30 days, this year, custom). New setups default to Images and Videos, all time;
  existing setups keep copying everything. Filtered files are counted in the summary
  ("Filtered out N") and the log.
- Copy Now: recursive copy that keeps the folder structure and the files' last-modified time.
  Existing files are skipped, and names Windows cannot store are sanitized (`a:b.txt` → `a_b.txt`).
- Survives a locked screen and network loss: waits for the network, retries with backoff, and
  reconnects. If the process is killed, the run is marked as interrupted and the next run cleans
  up leftover `.part` files.
- Pause, Resume and Stop on the progress screen (Pause/Resume also in the notification). Pausing
  releases the wake lock and keeps already copied files; Stop asks for confirmation and ends the
  run as "Stopped by user".
- Progress screen and notification with ETA, a summary, and a log viewer with severity filter and
  `.txt` export. The log shows the newest entries first and only warnings and errors by default.

## Server discovery

The list icon in the Server field opens the server picker, which scans the Wi-Fi network you are connected to for about
10 seconds using two methods at once:

- DNS-SD / mDNS (`_smb._tcp`): NAS devices, macOS, Samba with Avahi.
- WS-Discovery (UDP multicast on port 3702): Windows computers.

Discovery sends no credentials and does not log in. Picking a server fills in only the address.
The list icon in the Share field then logs in with the user name and password you entered and lists the server's
shares; administrative and hidden shares (ending in `$`) are not shown. You can always type the
address and share by hand.

Limits: servers that announce neither service (for example Samba without Avahi or wsdd, or a
Windows PC with network discovery turned off) are not found; servers on another subnet or reached
over VPN are not found; some guest or client-isolated Wi-Fi networks block multicast. Discovery
cannot be tested on the emulator; use a real device.

## Folder pattern

On the Folder pattern screen (Destination → Folder pattern), a pattern adds subfolders below the
root folder, for example:

| Pattern | Photo taken on 7 March 2025 goes to |
|---------|--------------------------------------|
| `{year}/{month}` | `<folder>/2025/03/` |
| `Photos/{year}/{month}/{day}` | `<folder>/Photos/2025/03/07/` |
| `{year}-{month}` | `<folder>/2025-03/` |

Only `{year}` (4 digits), `{month}` and `{day}` (2 digits) are supported; they can appear in any
order and more than once. Unknown variables and invalid paths are rejected with a message, and a
live preview shows the resulting path. With a pattern set, subfolders of the local folder are
flattened: every file goes directly into its date folder. Missing folders are created; files that
already exist there are skipped.

The date is taken, in this order, from:

1. The photo's date taken (EXIF) or the video's stored recording date.
2. The file's last-modified date (all other files, and photos or videos without a stored date).
3. If neither is available, the folder `Unknown date` replaces the date part.

Each fallback is logged as a warning; the file is copied anyway.

## Tech stack

- Kotlin 2.4, JVM target 17; Jetpack Compose with Material 3; Navigation Compose
- Room (operations and logs), Preferences DataStore (settings)
- [smbj](https://github.com/hierynomus/smbj) 0.15 (SMB 2.0.2–3.1.1; SMB1 is not supported)
- Coroutines and Flow; manual dependency injection (`AppContainer`)
- minSdk 24, targetSdk 36, compileSdk 37

```
app/src/main/kotlin/com/modernsmbsync/
├── core/      dispatchers, clock, StrictMode setup
├── data/      credentials, db (Room), local (SAF), network, settings, smb (smbj gateway)
├── domain/    copy engine, models, name sanitizing, retry policy
├── service/   foreground copy service, notifications, wake lock
└── ui/        Compose screens: home, local folder, destination (folder chooser, pattern, filter),
               SMB config, progress, summary, logs
```

## Requirements

| Tool | Version |
|------|---------|
| JDK | 17 and 21 (the build targets 17; tests run on 21, which Robolectric's SDK 36 sandbox needs) |
| Android SDK | platform 37, build-tools 36, an API 36 emulator image |
| Docker | any recent version (only for the Samba tests) |

## Build and test

```bash
./gradlew assembleDebug                  # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug                   # install on the connected device

./gradlew spotlessCheck lintDebug        # ktlint formatting + Android Lint (spotlessApply fixes formatting)
./gradlew testDebugUnitTest              # JVM: domain, ViewModels, Robolectric (Room, DataStore, Compose)
./gradlew sambaTest                      # SMB gateway contract tests against a Samba container (Docker)
./gradlew koverVerify                    # ≥ 80% line coverage on domain/ and data/smb/
./gradlew connectedDebugAndroidTest      # device: SAF, foreground service, notifications, Keystore
```

`connectedDebugAndroidTest` needs a running emulator or device. The SAF tests use the helper
documents provider in `:testdocprovider`, which Gradle installs alongside the test APK.

## Testing against Samba

`sambaTest` builds and starts its own container from [`testing/samba/`](testing/samba/README.md)
(shares `public`, `encrypted` with `smb encrypt = required`, and `readonly`).

For manual tests on an emulator or phone, run the same image yourself:

```bash
docker build -t smbsync-samba testing/samba
docker run --rm -d --name smbsync-samba -p 1445:445 smbsync-samba
./gradlew installDebug -PsmbTestPort=1445
```

- Emulator: host `10.0.2.2`, share `public`, user `smbtest`, password `smbtest-pass`
  (test-only credentials from the Dockerfile).
- Phone on the same LAN: use your computer's LAN IP as the host.
- `-PsmbTestPort` changes the port for **every** server in that debug build. Install without it
  to connect to a real server on port 445. Release builds always use 445.

## Permissions

| Permission | Why |
|------------|-----|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Talk to the SMB server; detect network loss and wait for it to come back. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` | Keep a copy running with the screen locked or the app in the background. |
| `WAKE_LOCK` | A partial wake lock keeps the CPU awake during a copy; it is released when the run ends. |
| `POST_NOTIFICATIONS` (Android 13+) | Show copy progress and the result. Asked for, after a short explanation, when you confirm your first copy. If you deny it, the copy still runs; progress is shown in the app only, with a note explaining why. |

The source folder is accessed through SAF: the app can read only the folder you picked, and you
can revoke that in the system settings. No storage permission is requested.

The SMB password is encrypted with an AES-256-GCM key held in the Android Keystore. The
encrypted value is stored in a DataStore file that is excluded from backups and device transfer.
The password is never logged.

## Known limits

- No automatic resume: an interrupted run (process killed, or Android 15+'s 6-hour data-sync
  limit reached) is marked as interrupted, and you start it again with Copy Now. Already-copied
  files are skipped.
- One-way copy only: nothing is deleted on the server, and files that changed after they were
  copied are not updated.
- Only the last-modified time is kept; the creation time on the server is the copy time.
- The SMB port is fixed at 445.
- Server discovery finds only servers that announce themselves on the local network (see
  [Server discovery](#server-discovery)).
- The folder pattern supports only the date variables `{year}`, `{month}` and `{day}`.

## License and privacy

Licensed under the [Apache License 2.0](LICENSE). The app collects no data; see the
[privacy policy](PRIVACY.md).
