# Contracts: UI Screens

**Feature**: 002-usability-enhancements | **Date**: 2026-12-14

Same pattern as 001 ([../../001-local-to-smb-copy/contracts/ui-contracts.md](../../001-local-to-smb-copy/contracts/ui-contracts.md)):
stateless `XScreen(state, onEvent)`, stateful `XRoute(viewModel)`, Compose UI tests via
`testTag`s written first. Strings are resources (English; German if the app already has it).

## Navigation changes

| Route | Change |
|-------|--------|
| `smb_config` | Hosts the discovery bottom sheet and the share picker dialog (no new route) |
| `remote_folder` | Header shows `\\host\share`; gains the "Folder pattern" section |

## HomeScreen — step list (US2, FR-009–FR-013)

**State**: `steps: List<SetupStepUi>` where `SetupStepUi(step, state, title, detail, reason?)`,
plus the existing copy state and last-operation card.

**Layout** (top to bottom, numbered 1–4, connected by a vertical line):

| # | Step | Detail line when READY | Tap |
|---|------|------------------------|-----|
| 1 | Local folder | display path · N files | `local_folder` |
| 2 | Server | `\\host\share` · user | `smb_config` |
| 3 | Remote folder | `\\host\share\path` (or "Share root"), and the pattern if set: `→ Photos/{year}/{month}` | `remote_folder` |
| 4 | Copy | Copy Now button | Copy flow (001) |

- Each step shows an icon per state: check (READY), warning (NEEDS_ATTENTION), empty circle
  (NOT_SET), lock (BLOCKED). Icons have content descriptions ("Ready", "Needs attention", …).
- BLOCKED steps are disabled and show the reason, e.g. "Set up a server first" (FR-011).
- REMOTE_FOLDER NEEDS_ATTENTION shows "Select a folder on `\\host\share`" (US2 scenario 4).
- Copy Now disabled shows the first blocker as text, including the new `REMOTE_FOLDER`
  blocker "Select a remote folder first" (FR-013).
- Test tags: `step_local`, `step_server`, `step_remote`, `step_copy`, `step_state_<step>`.

## SmbConfigScreen (US1, US2)

**New elements**
- **"Find servers"** button next to the host field → opens the discovery sheet.
- **"Choose"** button next to the share field, enabled when host, user name and password are
  filled → loads and shows the share picker.
- **Reset warning dialog** (FR-012): on Save, if a remote folder is selected and host or share
  changed: title "Change server?", text "The selected remote folder `<path>` belongs to
  `\\oldhost\oldshare` and will be reset. You will need to select a folder again.", buttons
  "Change server" / "Cancel". Shown before the untested-connection warning.
- After saving with a reset, navigation goes to `remote_folder` directly if the connection
  test succeeded; otherwise back home.

**Events**: `FindServers`, `ServerPicked(address)`, `ChooseShare`, `SharePicked(name)`,
`ConfirmServerChange`, `CancelServerChange`.

### Discovery bottom sheet

- `Scanning`: linear progress, list grows live (FR-003), "Stop" button.
- `Finished` with results: list items `displayName` / `address`; the saved server shows a
  "Current" chip (US1 scenario 5); "Scan again" button.
- `Finished` empty: "No servers found. Some servers don't announce themselves – enter the
  address manually." + "Scan again" + "Enter manually" (FR-005).
- `Unavailable(NO_LOCAL_NETWORK)`: "Connect to Wi-Fi or a local network to find servers."
- Picking a server closes the sheet and fills the host field; share stays as typed (FR-004).
- Tags: `discovery_sheet`, `discovery_item_<address>`, `discovery_stop`, `discovery_rescan`.

### Share picker dialog

- `Loading`: spinner, cancel.
- `Loaded`: single-choice list of share names with remark; picking fills the share field.
- `Empty`: "No shares available for this user."
- `Failed`: the typed error message as in the connection test; for `ACCESS_DENIED`:
  "This server does not allow listing shares – enter the share name." (FR-004a)
- Tags: `share_picker`, `share_item_<name>`.

## RemoteFolderScreen (US2, US3)

- **Header**: "Folders on `\\host\share`" (FR-015).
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
