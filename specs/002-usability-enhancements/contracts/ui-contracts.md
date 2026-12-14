# Contracts: UI Screens

**Feature**: 002-usability-enhancements | **Date**: 2026-12-14

Same pattern as 001 ([../../001-local-to-smb-copy/contracts/ui-contracts.md](../../001-local-to-smb-copy/contracts/ui-contracts.md)):
stateless `XScreen(state, onEvent)`, stateful `XRoute(viewModel)`, Compose UI tests via
`testTag`s written first. Strings are resources (English; German if the app already has it).

## Navigation changes

| Route | Change |
|-------|--------|
| `home` | Steps "Server" and "Remote folder" are replaced by one **Destination** step (FR-009) |
| `smb_config` | Hosts the discovery bottom sheet and the share picker dialog (no new route). Opened from Destination (no server yet) or from "Change" in `remote_folder` |
| `remote_folder` | Header shows `\\host\share` with a **Change** action; gains the "Folder pattern" section |

**Destination flow** (FR-012, FR-012a):

```text
tap Destination ─┬─ no server saved ─► smb_config ──Save──► remote_folder ──Select──► home
                 └─ server saved ────► remote_folder ──Select──► home
                                          │ Change
                                          ▼
                                       smb_config ──Save──┬─ host/share changed ─► folder reset ─► remote_folder (new share)
                                                          ├─ only domain/user/password ─► remote_folder (folder kept, FR-014)
                                       Back (no save) ───┴─────────────────────────► remote_folder (unchanged)
Back from remote_folder without Select ─► home (Destination keeps its state; after a reset: NEEDS_ATTENTION)
```

- Save keeps the 001 untested-connection warning. There is **no** "Change server?" dialog.
- `smb_config` opened from Destination with no server: Back returns home, nothing saved.

## HomeScreen — step list (US2, FR-009–FR-013)

**State**: `steps: List<SetupStepUi>` where `SetupStepUi(step, state, title, detail, reason?)`,
plus the existing copy state and last-operation card. The rest of the home screen stays as in
001; only the server and remote folder entries are merged.

**Layout** (top to bottom, numbered 1–3):

| # | Step | Detail line when READY | Tap |
|---|------|------------------------|-----|
| 1 | Local folder | display path · N files | `local_folder` |
| 2 | Destination | `\\host\share\path` (or `\\host\share` for the share root) · user; plus the pattern if set: `→ Photos/{year}/{month}` | no server: `smb_config`, else `remote_folder` |
| 3 | Copy | Copy Now button | Copy flow (001) |

- Each step shows an icon per state: check (READY), warning (NEEDS_ATTENTION), empty circle
  (NOT_SET), lock (BLOCKED). Icons have content descriptions ("Ready", "Needs attention", …).
- Destination NOT_SET: "Choose server and folder". NEEDS_ATTENTION: "Select a folder on
  `\\host\share`" (folder reset) or "Password missing" (US2 scenario 5).
- Copy Now disabled shows the first blocker as text, including the new `REMOTE_FOLDER`
  blocker "Select a remote folder first" (FR-013).
- Test tags: `step_local`, `step_destination`, `step_copy`, `step_state_<step>`.

**Wireframes**

```text
Nothing set up                    Ready                                Folder reset
┌──────────────────────────────┐  ┌──────────────────────────────┐    ┌──────────────────────────────┐
│ ○ 1 Local folder             │  │ ✓ 1 Local folder             │    │ ✓ 1 Local folder             │
│     Choose a folder          │  │     DCIM/Camera · 1,248 files│    │     DCIM/Camera · 1,248 files│
│ ○ 2 Destination              │  │ ✓ 2 Destination              │    │ ⚠ 2 Destination              │
│     Choose server and folder │  │     \\NAS\photos\Handy · ron │    │     Select a folder on       │
│ 🔒 3 Copy                    │  │     → Photos/{year}/{month}  │    │     \\NAS\media              │
│   [Copy now] (disabled)      │  │ ✓ 3 Copy                     │    │ 🔒 3 Copy                    │
│   Choose a local folder first│  │   [Copy now]                 │    │   [Copy now] (disabled)      │
└──────────────────────────────┘  └──────────────────────────────┘    │   Select a remote folder first│
                                                                       └──────────────────────────────┘
Offline: Copy ⚠ "No network connection", Copy Now disabled (001 behavior).
```

## SmbConfigScreen (US1, US2)

**New elements**
- **"Find servers"** button next to the host field → opens the discovery sheet.
- **"Choose"** button next to the share field, enabled when host, user name and password are
  filled → loads and shows the share picker.
- Save: `SmbConnection.withServer(...)` decides whether the folder is reset; navigation then
  always goes to `remote_folder` (see Destination flow). No reset warning dialog.

**Events**: `FindServers`, `ServerPicked(address)`, `ChooseShare`, `SharePicked(name)`.

```text
┌──────────────────────────────────────┐
│ ← Server                             │
│ Server address [192.168.1.20 ] [Find servers] │
│ Share          [photos       ] [Choose]       │
│ Domain (optional) [WORKGROUP ]       │
│ User name      [ronald       ]       │
│ Password       [••••••       ]       │
│ [Test connection]          [Save]    │
└──────────────────────────────────────┘
"Choose" disabled with hint "Enter server, user name and password to list shares".
```

### Discovery bottom sheet

- `Scanning`: linear progress, list grows live (FR-003), "Stop" button.
- `Finished` with results: list items `displayName` / `address`; the saved server shows a
  "Current" chip (US1 scenario 5); "Scan again" button.
- `Finished` empty: "No servers found. Some servers don't announce themselves – enter the
  address manually." + "Scan again" + "Enter manually" (FR-005).
- `Unavailable(NO_LOCAL_NETWORK)`: "Connect to Wi-Fi or a local network to find servers."
- Picking a server closes the sheet and fills the host field; share stays as typed (FR-004).

```text
Scanning                         Finished                          Empty / no network
┌────────────────────────────┐  ┌────────────────────────────┐    ┌────────────────────────────┐
│ Servers on this network  ✕ │  │ Servers on this network  ✕ │    │ Servers on this network  ✕ │
│ ▬▬▬▬▬▬░░░░ searching…      │  │ NAS-Wohnzimmer  [Current]  │    │ No servers found. Some     │
│ NAS-Wohnzimmer             │  │   192.168.1.20             │    │ servers don't announce     │
│   192.168.1.20             │  │ DESKTOP-RONALD             │    │ themselves – enter the     │
│ DESKTOP-RONALD             │  │   192.168.1.35             │    │ address manually.          │
│   192.168.1.35             │  │ 192.168.1.50               │    │ [Scan again] [Enter manually]│
│                    [Stop]  │  │              [Scan again]  │    │ (no LAN: "Connect to Wi-Fi │
└────────────────────────────┘  └────────────────────────────┘    │ or a local network…")      │
                                                                    └────────────────────────────┘
```
- Tags: `discovery_sheet`, `discovery_item_<address>`, `discovery_stop`, `discovery_rescan`.

### Share picker dialog

- `Loading`: spinner, cancel.
- `Loaded`: single-choice list of share names with remark; picking fills the share field.
- `Empty`: "No shares available for this user."
- `Failed`: the typed error message as in the connection test; for `ACCESS_DENIED`:
  "This server does not allow listing shares – enter the share name." (FR-004a)
- Tags: `share_picker`, `share_item_<name>`.

```text
Loading               Loaded                     Empty                    Failed (ACCESS_DENIED)
┌─────────────────┐   ┌──────────────────────┐   ┌───────────────────┐    ┌─────────────────────────┐
│ Choose share    │   │ Choose share         │   │ Choose share      │    │ Choose share            │
│ ◌ Loading…      │   │ ◉ photos  Family pics│   │ No shares avail-  │    │ This server does not    │
│        [Cancel] │   │ ○ media              │   │ able for this user│    │ allow listing shares –  │
└─────────────────┘   │ ○ backup  Nightly    │   │             [OK]  │    │ enter the share name.   │
                      │          [Cancel]    │   └───────────────────┘    │                   [OK]  │
                      └──────────────────────┘                            └─────────────────────────┘
```

## RemoteFolderScreen (US2, US3)

- **Header**: "Folders on `\\host\share`" with a **Change** text button that opens
  `smb_config` (FR-015). Tag `remote_change_server`.
- After a reset (folder not selected), the browser starts at the share root and shows the
  hint "Select a folder for the copy"; nothing is selected until the user taps Select.

```text
┌──────────────────────────────────────┐
│ ← Remote folder                      │
│ Folders on \\NAS\photos      [Change] │
│ 📁 .. (up)                            │
│ 📁 Handy                              │
│ 📁 Urlaub                             │
│ + New folder                         │
│ ▸ Sort into subfolders (optional)    │
│                       [Select this folder] │
└──────────────────────────────────────┘
Pattern expanded:
│ ▾ Sort into subfolders (optional)    │
│ [Photos/{year}/{month}         ]     │
│ [{year}] [{month}] [{day}]           │
│ Example: \\NAS\photos\Handy\Photos\2025\03\IMG_4711.jpg │
│ Files are placed directly into these folders; local subfolders are not kept. │
Invalid: "Unknown variable {hour}. Use {year}, {month} or {day}." – Select disabled.
```
- **Folder pattern section** (below the browser, collapsible, collapsed when the pattern is
  empty):
  - Text field "Sort into subfolders (optional)" with helper "Use {year}, {month}, {day} –
    e.g. Photos/{year}/{month}".
  - Chips `{year}` `{month}` `{day}` insert at the cursor.
  - Live preview line: "Example: `\\host\share\<selected>\2025\03\IMG_0001.jpg`" using the
    newest local file and its resolved date (async; shows "…" while reading) (FR-019).
  - Inline error under the field for invalid patterns, naming the problem (e.g. "Unknown
    variable {hour}. Use {year}, {month} or {day}."); Select is disabled while invalid.
  - If a pattern with variables is set: note "Files are placed directly into these folders;
    local subfolders are not kept." (FR-022 clarification).
  - On Select with a changed pattern while earlier copies exist: dialog "Files already on the
    server are not moved. The next copy uses the new folders." (FR-024).
- Tags: `pattern_field`, `pattern_preview`, `pattern_error`, `pattern_chip_<var>`.

## CopyProgressScreen

- New phase text "Reading photo dates… (n / total)" during target resolution (pattern mode
  only).
- Summary/log shows the new entries `FOLDER_CREATED` (INFO), `DATE_FALLBACK` and `RENAMED`
  (WARNING) (FR-018, FR-020, FR-027).

```text
Reading dates                       Summary
┌──────────────────────────────┐    ┌──────────────────────────────────────────┐
│ Copying to                   │    │ ← Copy finished                          │
│ \\NAS\photos\Handy\Photos\…  │    │ 1,240 copied · 6 skipped · 2 renamed · 0 failed │
│ Reading photo dates…         │    │ 14 folders created                       │
│ ▬▬▬▬▬▬░░░░  812 / 1,248      │    │ ℹ Folder created · Photos/2025/03        │
│                    [Cancel]  │    │ ⚠ Date fallback · scan.pdf · no date →   │
└──────────────────────────────┘    │   "Unknown date"                         │
                                    │ ⚠ Renamed · IMG_0001.jpg → IMG_0001_1.jpg│
                                    │                                  [Done]  │
                                    └──────────────────────────────────────────┘
```
