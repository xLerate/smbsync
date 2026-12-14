# Feature Specification: Usability Enhancements (Discovery, Clearer Setup, Dynamic Folders)

**Feature Branch**: `002-usability-enhancements`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "Usability enhancements: automatic discovery of SMB servers on the local network, UI improvements (the dependency between server and folder is not clear), and path variables for automatically creating remote folders depending on photo metadata or other parameters (to be discussed)."

## Clarifications

### Session 2026-12-14

- Q: When a pattern like `Photos/{year}/{month}` is used, what should happen to the subfolders inside the selected local folder? → A: Flatten: files from all local subfolders go directly into the resolved date folder.
- Q: If two different photos with the same file name end up in the same date folder, what should happen? → A: Copy both; rename the second (`IMG_0001_1.jpg`) with a warning. A file counts as already copied only if name and size match.
- Q: After you pick a discovered server, should the app also list that server's shares so you can choose one instead of typing its name? → A: Yes. After user name and password are entered, the app lists the shares to pick from; manual entry stays possible.
- Q: When a date pattern is set, how should videos and other non-photo files be sorted? → A: All files use the pattern: photos and videos use their stored recording date, every other file its last-modified date (FR-026 fallback).
- Q: Before the new screens are implemented, should a clickable prototype be reviewed and approved, and if so, which kind? → A: Yes, a rough, throwaway clickable prototype (tool to be decided); the look only approximates the app, but the UX flow (every step, state and transition) is shown in detail. Reviewed and approved before the screens are implemented.
- Q: How should the home screen show server and remote folder? → A: No full UI rework. Server, share and remote folder are combined into one "Destination" step. Without a saved server, tapping it opens the server setup (with discovery and share list) and then the folder picker. With a saved server, it opens the folder picker directly, which offers "Change" for server and share. Changing server or share resets the folder without a confirmation dialog and leads straight to the folder picker of the new share. Leaving the picker without selecting leaves Destination at "Select a folder on <server>" with Copy Now disabled.
- Q: Which prototype form is used for this feature, given no prototype tool is decided yet? → A: Text wireframes of every screen state in `contracts/ui-contracts.md`, reviewed and approved by the product owner.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Find servers on the local network (Priority: P1)

A user setting up a connection no longer has to know or type a server address. On the server screen they tap "Find servers" and see the SMB servers (NAS devices, PCs) that are reachable on the current network. They pick one and the address is filled in. After entering user name and password, they pick the share from a list instead of typing its name.

**Why this priority**: Typing IP addresses is the biggest barrier in first-time setup, and most users do not know their server's address.

**Independent Test**: With a reachable SMB server on the same network, open the server screen, tap "Find servers", pick the server, and confirm the address is pre-filled and the connection test can run.

**Acceptance Scenarios**:

1. **Given** at least one SMB server is on the same network, **When** the user opens discovery, **Then** the server appears in the list with its name and address within 10 seconds.
2. **Given** discovery is running, **When** more servers answer, **Then** they are added to the list without the user having to refresh.
3. **Given** the user selects a discovered server, **When** the selection is confirmed, **Then** the server address is pre-filled and the user can continue with user name and password.
4. **Given** no server is found (or the device is not on a local network), **When** discovery finishes, **Then** the user sees a clear "No servers found" message and can still enter an address manually.
5. **Given** the server list is shown, **When** a server is already the saved server, **Then** it is marked as the current one.
6. **Given** a server address, user name and password are entered, **When** the user opens the share list, **Then** the shares the user may access are listed and selecting one fills in the share name.
7. **Given** the share list cannot be loaded (wrong password, server refuses listing), **When** the user opens it, **Then** the same typed error as the connection test is shown and the share name can still be typed.

---

### User Story 2 - Understand how server and folder belong together (Priority: P1)

A user can see at a glance that the remote folder belongs to a specific server and share. The home screen is not reworked completely; instead, server, share and remote folder are combined into a single "Destination" step, so the setup reads local folder → destination → copy, with each step showing its state. Tapping Destination leads through server setup and folder selection in one flow. When the user changes the server or share, the folder has to be chosen again right away.

**Why this priority**: Today a remote folder looks like an independent setting, so users change the server and are surprised that the folder is lost or points to the wrong place.

**Independent Test**: Configure a server and a remote folder, then change the server or share. Verify that the home screen shows the remote folder as "needs to be selected again", and that Copy Now is unavailable until it is.

**Acceptance Scenarios**:

1. **Given** a server and a remote folder are set, **When** the user views the home screen, **Then** one Destination step shows server, share and folder together as `\\server\share\folder`; there is no separate server or remote folder setting.
2. **Given** no server is configured, **When** the user taps Destination, **Then** the server setup opens (with server discovery and share list), and after saving the folder picker of that share opens.
3. **Given** a server is configured, **When** the user taps Destination, **Then** the folder picker opens directly, shows the server and share, and offers "Change" to change server or share.
4. **Given** a remote folder is selected, **When** the user changes the server or share via "Change" and saves, **Then** the remote folder is reset without a confirmation dialog and the folder picker of the new share opens.
5. **Given** the remote folder was reset, **When** the user leaves the folder picker without selecting a folder, **Then** Destination shows "Select a folder on <server>" and Copy Now is disabled with a reason shown.
6. **Given** all steps are complete, **When** the user views the home screen, **Then** each step shows a completed state and Copy Now is enabled.

---

### User Story 3 - Create target folders from variables (Priority: P2)

A user can define the remote target path with variables, so that files are sorted into folders automatically. For example `Photos/{year}/{month}` places a photo taken in March 2025 into `Photos/2025/03`. While editing, the user sees a preview of the resulting path for a sample file. The variables `{year}` (4 digits), `{month}` (2 digits) and `{day}` (2 digits) are filled from the photo's creation date.

**Why this priority**: It saves manual sorting after upload and is the main step towards a photo-backup use case, but it builds on a working server and folder setup (stories 1 and 2).

**Independent Test**: Set a target path with `{year}/{month}`, copy files taken in different months, and verify they land in the matching folders on the server, which are created if missing.

**Acceptance Scenarios**:

1. **Given** the target path contains variables, **When** a file is copied, **Then** the variables are replaced with values for that file and the file lands in the resulting folder under the selected remote folder.
2. **Given** the resulting folder does not exist, **When** the file is copied, **Then** the missing folders are created automatically and the creation is logged.
3. **Given** a photo has a date-taken value, **When** `{year}`, `{month}` or `{day}` is used, **Then** the date taken is used, not the file's modification date.
4. **Given** a file has no creation date, **When** it is copied, **Then** its last-modified date is used (or the folder `Unknown date` if there is none), the file is still copied, and the fallback is logged as a warning.
5. **Given** the user edits the path pattern, **When** a sample is available, **Then** a live preview shows the resulting path, and an invalid pattern is rejected with a message that names the problem.
6. **Given** a variable value contains characters not allowed on the server, **When** the folder name is built, **Then** the value is sanitized following the same rules as file names, and the change is logged.
7. **Given** a path pattern with no variables, **When** files are copied, **Then** behavior is unchanged from the current version (the local folder structure is mirrored).

---

### Edge Cases

- Discovery on a network that blocks multicast or broadcast traffic: the list stays empty and manual entry remains available.
- Discovery while the device is on mobile data only, or the network is off: the user is told that a local network is needed.
- A discovered server that is found but refuses the connection or has no shares: it still appears; the share list shows "No shares available" or the typed error, and manual entry remains possible.
- The same server found under several addresses (IPv4 and IPv6, or name and IP): shown once.
- Server name changes after discovery: the saved address stays valid; the name is only a label.
- A path pattern that produces an empty segment (for example a missing variable at the start) or a very long path: rejected or shortened with a clear message, never silently producing a wrong folder.
- Two files from different local subfolders that end up with the same name in the same generated folder (because the structure is flattened): both are copied, the second is renamed per FR-027, and the rename is logged as a warning.
- Files whose metadata is unreadable or corrupt: the fallback applies, the copy does not fail.
- Changing the pattern between runs: files already copied under the old pattern are not moved; a second run copies them again into the new folders (the user is told about this when changing the pattern).
- Pre-flight check (Copy Now) with a pattern: the remote folder is validated as before; generated sub-folders are created only during the copy.

## Requirements *(mandatory)*

### Functional Requirements

**Server discovery**

- **FR-001**: Users MUST be able to start a scan for SMB servers on the local network from the server setup screen.
- **FR-002**: The scan MUST show each found server with a readable name and its address, without duplicates.
- **FR-003**: The list MUST update while the scan runs, and the user MUST be able to stop or restart it.
- **FR-004**: Selecting a discovered server MUST fill in the server address and leave the share, user name and password to the user.
- **FR-004a**: After a server address, user name and password are entered, users MUST be able to load a list of the server's shares and pick one, which fills in the share name. Administrative or hidden shares (names ending in `$`) MUST NOT be listed. Typing the share name manually MUST remain possible, and listing failures MUST show the same typed errors as the connection test.
- **FR-005**: When nothing is found, the system MUST say so and keep manual address entry fully available.
- **FR-006**: Discovery MUST NOT send any credentials and MUST NOT connect to a server beyond identifying that it offers file sharing.
- **FR-007**: Discovery MUST work without any permission that is not explained to the user, and the user MUST be told in plain language why a permission is needed before it is requested. A denied permission MUST leave manual entry working.
- **FR-008**: Discovery MUST be limited to the local network the device is connected to and MUST stop on its own after a bounded time.

**Server and folder relationship**

- **FR-009**: The home screen MUST present local folder, destination (server, share and remote folder combined in one step), and copy as one ordered flow, each with a clear state (not set, needs attention, ready). No complete UI rework beyond this is required.
- **FR-010**: The destination MUST be displayed as one path made of server, share and remote folder (`\\server\share\folder`).
- **FR-011**: Steps that depend on an earlier step MUST be visibly disabled, and MUST say which step is required first.
- **FR-012**: Saving a change to the server address or share MUST reset the selected remote folder and open the folder picker of the new share directly; no confirmation dialog is shown.
- **FR-012a**: Tapping Destination MUST open the server setup followed by the folder picker when no server is saved, and the folder picker directly when a server is saved.
- **FR-013**: After the remote folder is reset, the system MUST show that a new selection is required and MUST keep Copy Now disabled with a visible reason until it is made.
- **FR-014**: Changing only the user name or password (same server and share) MUST NOT reset the remote folder.
- **FR-015**: The folder picker MUST show which server and share it is browsing and MUST offer an action to change server or share.

- **FR-015a**: Before the new and changed screens (home steps, server search, share list, folder pattern editor) are implemented, a prototype MUST be available that walks through the complete UX flow of all three user stories with sample data, including every empty, loading, error and warning state and every transition named in the acceptance scenarios. Its visual look only needs to approximate the app. It MUST be reviewed and approved by the product owner; findings are fed back into this spec before implementation starts. The prototype is throwaway and not part of the app. For this feature, text wireframes of every screen state in `contracts/ui-contracts.md` are the prototype.

**Path variables**

- **FR-016**: Users MUST be able to enter a target path pattern with variables in addition to the remote folder.
- **FR-017**: The system MUST support exactly three variables in the first release: `{year}` (4 digits, for example 2025), `{month}` (2 digits, for example 03) and `{day}` (2 digits, for example 07). They are taken from the file's creation date: for photos the date taken, for videos the recording date stored in the file. For all other files (and photos or videos without a stored date), the fallback in FR-026 applies. The pattern applies to every copied file. Other variables (camera model, file type, source folder, custom text) are out of scope.
- **FR-018**: The system MUST create missing destination folders automatically and log each creation.
- **FR-019**: The editor MUST show a live preview of the resulting path for a sample file and MUST reject unknown variables or invalid patterns with a message naming the problem.
- **FR-020**: When metadata for a variable is not available, the system MUST use a documented fallback (see FR-026), copy the file anyway, and log a warning with the reason.
- **FR-021**: Generated folder names MUST be sanitized by the same rules as file names, and every change MUST be logged.
- **FR-022**: A pattern without variables MUST behave exactly as the current version (the local folder structure is mirrored). When the pattern contains at least one variable, the local subfolder structure MUST NOT be reproduced: every file is placed directly in its resolved folder (for example `Photos/2025/03/img.jpg`, regardless of the local subfolder it came from).
- **FR-023**: Every rule from the first version (integrity checks, skip-if-exists, partial-file handling, logging of every operation) MUST apply unchanged to files copied into generated folders.
- **FR-024**: Changing the pattern MUST NOT move or delete files that are already on the server, and the user MUST be told this when saving the change.
- **FR-025**: The variables MUST be usable anywhere in the target path, in any order and more than once (for example `Photos/{year}/{month}/{day}` or `{year}-{month}`), and a variable name written differently from the supported ones MUST be rejected per FR-019.
- **FR-026**: When a file has no creation date in its metadata, the system MUST use the file's last-modified date for `{year}`, `{month}` and `{day}`. If that is also unavailable, the system MUST use the folder name `Unknown date` instead of the three variables' values, and each fallback MUST be logged as a warning.
- **FR-027**: When the pattern contains a variable and a file with the same name already exists in the resolved folder, the system MUST treat the source file as already copied only if the existing file (or an earlier renamed copy such as `IMG_0001_1.jpg`) has the same size. Otherwise it MUST copy the file under the next free name (`<name>_1.<ext>`, `<name>_2.<ext>`, …) and log a warning `RENAMED` with the original and new name. Later runs MUST skip both files again.

### Key Entities

- **Discovered Server**: A server found on the local network during a scan. Attributes: display name, address, time found. It is temporary and is only kept if the user selects it.
- **Setup Step State**: The state of each step of the home flow (not set, needs attention, ready) and the reason, derived from the saved configuration.
- **Target Path Pattern**: A user-defined path made of fixed text and variables, belonging to a remote folder selection. Attributes: pattern text, validity, preview.
- **Resolved Target Path**: The folder that a specific file receives after the variables are evaluated, including which fallbacks were used.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A first-time user with a server on the same network can finish connecting to it without typing an address, in under 2 minutes from opening the server screen.
- **SC-002**: At least 90% of servers present on the local network at the time of the scan appear in the list within 10 seconds.
- **SC-003**: In a usability check with at least 5 people, at least 90% can correctly say which server a selected remote folder belongs to, and what happens to it when the server is changed.
- **SC-004**: No user can start a copy with a remote folder that belongs to a different server or share than the one saved (0 occurrences in testing).
- **SC-005**: A user can set up and verify a date-based folder pattern (for example year/month) in under 3 minutes, using the preview.
- **SC-006**: In a test with 100 photos from at least 3 different months, 100% are placed in the folder that matches their date taken, and 0 files fail because of missing metadata.
- **SC-007**: Every folder creation, fallback and sanitized name is visible in the operation log (100% of cases).
- **SC-008**: Setups that do not use variables behave identically to the previous version in the existing validation scenarios (no regressions).

## Assumptions

- Users are on a home or office Wi-Fi/LAN; discovery across routers, VPNs and different network segments is out of scope.
- Discovery only finds servers that advertise themselves on the local network; servers that do not advertise remain reachable through manual address entry.
- Only one server and one remote folder are configured at a time, as in the first version; support for several servers or profiles is out of scope.
- The creation date is read from the file's own metadata (photo date taken, video recording date) where it exists; all other files use the fallback in FR-026.
- The path variables apply to the remote folder structure only; renaming files by pattern is out of scope.
- The existing security rules stay in force: SMB1 is not supported, credentials are never logged, and discovery sends no credentials.
- The UI change (story 2) is a rearrangement and clarification of the existing home and server screens; it adds no new data about the server beyond what is already saved.
- The first version's backlog items (API 24 validation, accessibility tests, dependency check) are independent and not part of this feature.
