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

---

# Amendment 2026-12-14 (User Stories 4–7) — wireframes for approval (FR-043)

These sections **supersede** the earlier "Destination flow", the HomeScreen Destination row,
and the RemoteFolderScreen header/pattern placement above. Everything not mentioned stays.

## Navigation (amended)

| Route | Change |
|-------|--------|
| `home` | Destination tap → `destination` (always) |
| `destination` | **New** screen with sections Share · Root folder · Folder pattern · Filter |
| `smb_config` | Opened from the Share section; Save/Back return to `destination` |
| `remote_folder` | **Removed** as a route; its browser becomes the folder chooser overlay |

```text
home ──tap Destination──► destination
                            │ Share ──► smb_config ──Save──┬─ host/share changed ─► destination + folder chooser opens (folder reset)
                            │                              ├─ only domain/user/password ─► destination (folder kept)
                            │                    Back ─────┴─────────────────────────────► destination (unchanged)
                            │ Root folder ──► folder chooser overlay ──Select──► destination (saved)
                            │                                       └─swipe down / ✕──► destination (unchanged)
                            │ Folder pattern / Filter: edited in place
                            └ ← Back ──► home
```

## HomeScreen (amended, US7, FR-009, FR-010)

- Step titles without numbers: "Local folder", "Destination", "Copy".
- Destination detail: line 1 `\\host\share` · line 2 root folder + pattern as entered ·
  optional smaller line 3 = filter summary, only when the filter is restrictive.
- Tags: `home_destination_share`, `home_destination_folder`, `home_destination_filter`.

```text
Ready (pattern + filter)          Ready (old setup, no pattern)     Folder reset
┌──────────────────────────────┐  ┌──────────────────────────────┐  ┌──────────────────────────────┐
│ ✓ Local folder               │  │ ✓ Local folder               │  │ ✓ Local folder               │
│     DCIM/Camera · 1,248 files│  │     DCIM/Camera · 1,248 files│  │     DCIM/Camera · 1,248 files│
│ ✓ Destination                │  │ ✓ Destination                │  │ ⚠ Destination                │
│     \\NAS\photos             │  │     \\NAS\photos             │  │     \\NAS\media              │
│     /Handy/{year}/{month}    │  │     /Handy                   │  │     Select a folder          │
│     Images, Videos · All time│  │                              │  │     Images, Videos · All time│
│ ✓ Copy                       │  │ ✓ Copy                       │  │ 🔒 Copy                      │
│   [Copy now]                 │  │   [Copy now]                 │  │   [Copy now] (disabled)      │
└──────────────────────────────┘  └──────────────────────────────┘  │   Select a remote folder first│
                                   (All file types · All time →      └──────────────────────────────┘
                                    no third line)
Nothing set up: Destination ○ "Choose server and folder" (unchanged).
```
Note: "Images, Videos · All time" is restrictive (types), so it is shown.

## DestinationScreen (new, US4, FR-028–FR-036)

**State**: `share: ShareUi?` (`\\host\share`, user), `folder: FolderUi` (path / not
selected), `pattern: PatternUi` (existing pattern state), `filter: FilterUi`
(types, extensions text, range, from/to, error), `chooserOpen: Boolean`,
`patternNotice: Boolean`.

**Events**: `OpenShare`, `OpenFolderChooser`, `CloseFolderChooser`, `FolderSelected(path)`,
`PatternChanged(text)`, `PatternCommitted`, `ToggleAllTypes(on)`, `ToggleKind(kind)`,
`ExtensionsChanged(text)`, `ExtensionsCommitted`, `RangeSelected(range)`,
`CustomFrom(date)`, `CustomTo(date)`, `NoticeDismissed`.

**Tags**: `dest_share`, `dest_folder`, `dest_pattern`, `dest_filter`,
`dest_section_disabled_<name>`, `filter_all_types`, `filter_kind_image`,
`filter_kind_video`, `filter_extensions`, `filter_range_<ALL|LAST_7_DAYS|…>`,
`filter_from`, `filter_to`, `filter_error`, `folder_chooser`.

```text
No share yet                              Everything set
┌──────────────────────────────────────┐  ┌──────────────────────────────────────┐
│ ← Destination                        │  │ ← Destination                        │
│ SHARE                                │  │ SHARE                                │
│ ○ Not set                         ›  │  │ \\NAS\photos · ronald             ›  │
│ ─────────────────────────────────── │  │ ─────────────────────────────────── │
│ ROOT FOLDER                (dimmed)  │  │ ROOT FOLDER                          │
│ Choose a share first                 │  │ /Handy                            ›  │
│ ─────────────────────────────────── │  │ ─────────────────────────────────── │
│ FOLDER PATTERN             (dimmed)  │  │ FOLDER PATTERN (optional)            │
│ Choose a share first                 │  │ [Photos/{year}/{month}          ]    │
│ ─────────────────────────────────── │  │ [{year}] [{month}] [{day}]           │
│ FILTER                     (dimmed)  │  │ Example: \\NAS\photos\Handy\Photos\  │
│ Choose a share first                 │  │          2025\03\IMG_4711.jpg        │
└──────────────────────────────────────┘  │ Files are placed directly into these │
                                          │ folders; local subfolders are not kept│
                                          │ ─────────────────────────────────── │
                                          │ FILTER                               │
                                          │ File types                           │
                                          │ ☐ All file types                     │
                                          │ ☑ Images   ☑ Videos                  │
                                          │ Other extensions [pdf, mp3        ]  │
                                          │ Time range                           │
                                          │ (•) All time   ( ) Last 7 days       │
                                          │ ( ) Last 30 days ( ) This year       │
                                          │ ( ) Custom                           │
                                          └──────────────────────────────────────┘
```

**Share section** → `smb_config`. **Root folder** → overlay. When the share is set but no
folder: "⚠ Select a folder" in the Root folder card.

**Folder pattern** (FR-031): same field, chips, preview, flatten note and inline errors as
before; saved on focus loss or leaving the screen when valid and changed. After saving a
changed pattern with earlier copies: dialog "Files already on the server are not moved. The
next copy uses the new folders." [OK] (FR-024). Invalid text: error shown, not saved; leaving
the screen keeps the last saved pattern (no blocking).

**Filter** (FR-032–FR-036), every change saved immediately:

```text
All file types on               Custom range                     Errors
│ ☑ All file types          │   │ (•) Custom                   │   │ ☐ All file types             │
│ ☐ Images ☐ Videos (dimmed)│   │ From [2025-01-01] 📅         │   │ ☐ Images  ☐ Videos           │
│ Other extensions (dimmed) │   │ To   [2025-03-31] 📅         │   │ Other extensions [        ]  │
                                                                  │ ⚠ Select at least one file type│
                                                                  │ Other extensions [pdf, a/b ]  │
                                                                  │ ⚠ "a/b" is not a valid extension│
                                                                  │ From 2025-04-01 To 2025-03-31 │
                                                                  │ ⚠ Start date is after end date│
```
- "All file types" on disables the kind checkboxes and the extension field.
- Extensions are committed on focus loss / Done; shown normalized (`pdf, mp3`).
- Custom dates use the Material date picker; Custom without dates keeps the last valid range
  until both are set.
- With an error the last valid filter stays saved (edge case).

### Folder chooser overlay (FR-030)

Full-height bottom sheet over the Destination screen; swipe down or ✕ = dismiss without
change. Opens automatically after a server/share change (folder reset).

```text
┌──────────────────────────────────────┐
│ Choose root folder                 ✕ │
│ Folders on \\NAS\photos              │
│ /Handy                               │
│ 📁 .. (up)                            │
│ 📁 2024                               │
│ 📁 Urlaub                             │
│ + New folder                         │
│                 [Select this folder] │
└──────────────────────────────────────┘
After reset: starts at the share root with hint "Select a folder for the copy".
Errors (offline, access denied): existing RemoteFolder error states inside the sheet.
```

## CopyProgressScreen (amended, US5, FR-037–FR-040)

- Buttons at the bottom: running → [Pause] [Stop]; paused → [Resume] [Stop].
- Paused: phase text "Paused", progress bar frozen, speed/ETA hidden.
- Stop → dialog "Stop copy? Files already copied stay on the server." [Cancel] [Stop].
- After stop: summary as usual with status "Stopped by user".
- Phase text "Checking file dates… (n / total)" when only the time filter reads dates.
- Tags: `progress_pause`, `progress_resume`, `progress_stop`, `stop_confirm`.

```text
Running                           Paused                            Stop confirmation
┌──────────────────────────────┐  ┌──────────────────────────────┐  ┌──────────────────────────────┐
│ ← Copy progress              │  │ ← Copy progress              │  │ Stop copy?                   │
│ Copying files                │  │ Paused                       │  │ Files already copied stay on │
│ IMG_4711.jpg                 │  │ ▬▬▬▬▬▬░░░░  412 / 1,248      │  │ the server.                  │
│ ▬▬▬▬▬▬░░░░  412 / 1,248      │  │ 1.2 GB of 3.4 GB             │  │          [Cancel]  [Stop]    │
│ 1.2 GB of 3.4 GB · 8 MB/s    │  │                              │  └──────────────────────────────┘
│ about 5 min left             │  │                              │
│ [Pause]            [Stop]    │  │ [Resume]           [Stop]    │
└──────────────────────────────┘  └──────────────────────────────┘
Notification: running "Copying · 412 of 1,248" [Pause]; paused "Paused · 412 of 1,248" [Resume].
```

**Summary** (amended): adds the row "Filtered out  N" (only when N > 0) and the status
"Stopped by user".

```text
┌──────────────────────────────────────┐
│ ← Copy summary                       │
│ Stopped by user                      │
│ Copied 412 · Skipped 6 · Failed 0    │
│ Filtered out 37                      │
│ Transferred 1.2 GB · Duration 3 min  │
│ [View logs]                          │
└──────────────────────────────────────┘
```

## LogViewerScreen (amended, US6, FR-041, FR-042)

- Newest entry on top; new entries appear at the top.
- Severity chips on open: Info ☐, Warning ☑, Error ☑, Critical ☑.
- Empty with default filter: "No warnings or errors. Turn on Info to see all entries."

```text
┌──────────────────────────────────────┐
│ ← Copy log                  [Export] │
│ [Info] [✓Warning] [✓Error] [✓Critical]│
│ 14:32:10 ⚠ Stopped by user           │
│ 14:31:58 ✖ IMG_0100.jpg Not copied:… │
│ 14:30:02 ⚠ scan.pdf Date fallback …  │
│ …                                    │
└──────────────────────────────────────┘
```


---

# Amendment 2 (2026-12-14, User Story 8) — approved

Approved by the product owner on 2026-12-14. **Supersedes** "DestinationScreen (new)", the
"Folder chooser overlay", the "Discovery bottom sheet" and the "Share picker dialog" above.

## App-wide interaction rules (FR-044)

| Rule | Content |
|------|---------|
| R1 Screens | Everything the user configures or chooses opens as a full screen with ← in the top bar. No bottom sheets. |
| R2 Dialogs | Only for confirmations, warnings and a single text input ("New folder", "Stop copying?", "Discard changes?"). Never for lists. |
| R3 Pickers | Server, share and remote folder share one layout (below). Tap = pick and return; current value has ✓; ← = no change; ⟳ = reload. |
| R4 Editors | Share, Folder pattern, Filter: Save button pinned at the bottom; ← with unsaved changes asks "Discard changes?"; no autosave. |
| R5 Hubs | Rows show title, current value and ›; unusable rows are dimmed with the reason. |
| R6 Field pickers | Text fields that can also be chosen from a list have the same trailing list icon that opens the R3 picker; typing stays possible. |
| R7 Feedback | Short confirmations ("Saved", "Exported") as a snackbar. |

Exception: the local source folder uses the Android system folder picker.

## Navigation (amendment 2)

```text
home ──► destination (hub)
           ├ Share ──────► smb_config (editor)
           │                 ├ Server [≡] ──► server picker ──pick/←──► smb_config
           │                 ├ Share  [≡] ──► share picker  ──pick/←──► smb_config
           │                 └ Save ─┬ host/share changed ─► remote_folder (picker) ─► destination
           │                         └ otherwise ──────────► destination
           ├ Root folder ─► remote_folder (picker) ──Use this folder / ←──► destination
           ├ Folder pattern ─► pattern (editor) ──Save / ←──► destination
           └ Filter ───────► filter (editor) ──Save / ←──► destination
```

## Destination hub (FR-045)

Tags: `dest_share`, `dest_folder`, `dest_pattern`, `dest_filter`, `dest_<name>_disabled` (reason text of a disabled row).

```text
No share yet                         Everything set
┌ ← Destination ───────────────┐     ┌ ← Destination ───────────────┐
│ Share                      › │     │ Share                      › │
│   Not set                    │     │   \\nas\photos · ronald      │
│ Root folder        (dimmed)  │     │ Root folder                › │
│   Choose a share first       │     │   /Backup                    │
│ Folder pattern     (dimmed)  │     │ Folder pattern             › │
│   Choose a share first       │     │   {year}/{month}             │
│ Filter             (dimmed)  │     │ Filter                     › │
│   Choose a share first       │     │   Images, Videos · All time  │
└──────────────────────────────┘     └──────────────────────────────┘
Share set, no folder: Root folder shows "⚠ Select a folder". No pattern: "None".
After an editor saved: snackbar "Saved".
```

## Picker layout (FR-046, R3)

Tags: `picker_<server|share|folder>`, `picker_refresh`, `picker_status`, `picker_retry`,
`picker_manual`, item tags `discovery_item_<address>`, `share_item_<name>`.

```text
┌ ← Choose server ─────── ⟳ ──┐  ┌ ← Choose share ──────── ⟳ ──┐  ┌ ← Choose folder ─────── ⟳ ──┐
│ ▔▔▔ Searching…               │  │ ▔▔▔ Loading shares…          │  │ \\nas\photos › Backup     ↑  │
│ ✓ nas.local   192.168.1.10   │  │ ✓ photos   Family photos     │  │ 📁 2024                      │
│   fritz.box   192.168.1.1    │  │   media                      │  │ 📁 Urlaub                    │
│ ──────────────────────────── │  │ ──────────────────────────── │  │ ──────────────────────────── │
│ ✎ Enter manually             │  │ ✎ Enter manually             │  │ + New folder                 │
└──────────────────────────────┘  └──────────────────────────────┘  │ [     Use this folder      ] │
Empty / error: message in the status line, [Retry].                  └──────────────────────────────┘
"Enter manually" returns to the editor (same as ←).
```

## Editors (FR-047, R4)

```text
Share editor                            Pattern editor                       Filter editor
┌ ← Share ─────────────────────┐        ┌ ← Folder pattern ────────────┐     ┌ ← Filter ────────────────────┐
│ Server [nas.local       ≡]   │        │ [{year}/{month}            ] │     │ File types / Time range      │
│ Share  [photos          ≡]   │        │ [{year}] [{month}] [{day}]   │     │ (as in amendment 1)          │
│ Domain [                 ]   │        │ Example: \\nas\photos\…      │     │                              │
│ User   [ronald           ]   │        │ Flatten note                 │     │                              │
│ Pass.  [••••••        👁]    │        │                              │     │                              │
│ ✓ Connected · SMB 3.1.1      │        │                              │     │                              │
│ [Test connection]            │        │                              │     │                              │
│ [          Save          ]   │        │ [          Save          ]   │     │ [          Save          ]   │
└──────────────────────────────┘        └──────────────────────────────┘     └──────────────────────────────┘
Save disabled while nothing changed or the input is invalid.
← with changes: dialog "Discard changes?" [Cancel] [Discard].
Pattern saved while earlier copies exist: FR-024 notice dialog, then back to the hub.
```
