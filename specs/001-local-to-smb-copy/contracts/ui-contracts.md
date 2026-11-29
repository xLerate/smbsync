# Contracts: UI Screens and Navigation

**Feature**: 001-local-to-smb-copy | **Date**: 2026-11-29

Each screen follows the same pattern:
- A stateless composable `XScreen(state: XUiState, onEvent: (XEvent) -> Unit)`.
- A stateful wrapper `XRoute(viewModel)` that collects `StateFlow<XUiState>` with
  `collectAsStateWithLifecycle`.

Compose UI tests target the stateless composable through `testTag`s and content descriptions.
They are written before the composable (Principle VI). ViewModel tests use Turbine on `uiState`.

## Navigation (`Routes`)

| Route | Screen | Entry |
|-------|--------|-------|
| `home` | HomeScreen | start destination |
| `local_folder` | LocalFolderScreen | Home → "Select local folder" |
| `smb_config` | SmbConfigScreen | Home → "Configure server" |
| `remote_folder` | RemoteFolderScreen | Home or SmbConfig → "Select remote folder" (requires saved config) |
| `copy_progress` | CopyProgressScreen | Home → Copy Now → confirm |
| `summary/{operationId}` | SummaryScreen | progress end, completion notification, home "last run" card |
| `logs/{operationId}` | LogViewerScreen | Summary → "View logs" |

## HomeScreen (FR-013, FR-014a, FR-022, FR-037)

**State**:
- local folder display path and file count
- `\\host\share\path`
- `canCopy` and the reasons it is false
- last operation card, including the interrupted banner
- `isRunning`

**Behavior**:
- **Copy Now**: validates first, then shows the confirmation dialog with the recursive file
  count and total size. Validation (FR-022) has two steps:
  1. Local checks: folder permission, config, password present, network online.
  2. Server pre-flight, with a progress indicator and a 10 s cap: `SmbGateway.open(...)`, then
     `listFolders(remotePath)` on the selected remote folder, then close the session. A failure
     shows the typed `SmbErrorType` message (e.g. "Authentication failed", "Remote folder not
     found") and does not start the copy.
- **Empty folder**: shows the error "No files found…" and does not start the copy.
- **Notifications (API 33+)**: on the first Copy Now, when the permission hasn't been decided yet,
  the system permission dialog is shown, preceded by an in-app rationale. Denial is allowed:
  the copy proceeds and an inline note is shown.
- **Running copy**: while `isRunning`, Copy Now shows "Copy in progress" and navigates to the
  progress screen.

## LocalFolderScreen (US1, FR-001–003)

- Launches `ActivityResultContracts.OpenDocumentTree` and takes the persistable permission.
- Shows the path and the recursive count with a loading state.
- If permission is denied or the result is cancelled, shows an explanation with a Retry button
  (US1 scenario 5).

## SmbConfigScreen (US2, FR-004–009, SC-003)

- **Fields**: host, share, domain (optional), username, password (masked, with a show/hide
  toggle).
- **Validation**: inline field errors.
- **Path preview**: `\\host\share` updates live.
- **Test Connection**:
  - shows an indeterminate progress indicator
  - the result arrives in 10 s or less
  - success shows the dialect and an "Encrypted" or "Signed" badge
  - failure shows a typed message (FR-009)
- **Save**: enabled when the fields are valid. It does not require a successful test, but warns
  when the configuration was never tested. It persists the config and the encrypted password.
- **Re-open**: when a password is stored, the field shows a "••••••" placeholder and keeps the
  stored password unless the user edits it.

## RemoteFolderScreen (US3, FR-010–012)

- Shows the folder list, a breadcrumb, an Up button, "Select this folder" and loading/error/empty
  states.
- Timeout or connection errors show the message and a Retry button (US3 scenario 5).

## CopyProgressScreen (US4, FR-015, FR-031)

- Shows the phase label, current file, `processed/total`, percent, bytes, speed, ETA
  ("about 4 min left"; "Calculating…" while `etaSeconds == null`), and a "Waiting for
  network…" state.
- There is no cancel button: unattended operation per the spec; cancel is not in the spec.
- When the copy is done, it navigates to the summary.

## SummaryScreen (FR-027)

- Shows copied, skipped and failed counts, bytes, duration and the status text. It has a
  specific message for `STOPPED_DISK_FULL` and for `INTERRUPTED`.
- Has a "View logs" button.

## LogViewerScreen (FR-029, SC-009, SC-010)

- **List**: a lazy list of entries with a severity chip (color plus text label, so it is not
  color-only), time, path and message.
- **Filter**: severity filter chips (multi-select), all selected by default.
- **Export**: opens SAF `CreateDocument("text/plain")` with the default name
  `smbsync-log-<yyyyMMdd-HHmm>.txt`, and shows a snackbar for the result.

## Accessibility and layout (constitution review requirements)

- Every icon-only button has a `contentDescription`.
- Touch targets are at least 48 dp.
- Text scales to 200% without clipping.
- Light and dark themes are supported.
- Compose tests run at phone size, with one tablet-size layout test per screen.
