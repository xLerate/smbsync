# Feature Specification: Usability Enhancements (Discovery, Clearer Setup, Dynamic Folders)

**Feature Branch**: `002-usability-enhancements`

**Created**: 2026-12-14

**Status**: Draft

**Input**: User description: "Usability enhancements: automatic discovery of SMB servers on the local network, UI improvements (the dependency between server and folder is not clear), and path variables for automatically creating remote folders depending on photo metadata or other parameters (to be discussed)."

**Amendment (2026-12-14, after device test)**: "Destination screen is separated in sections: 1) choose share 2) choose root folder (opens an overlay with folder chooser) 3) choose folder pattern 4) filter (filter for file types and time: default to image and video file types and all time range); progress screen (add manual pause or stop button); log view: order log items descending by time (latest on top), show only warning and error by default; main screen: remove numbers in front of the button title; destination button label: two rows: first row: server + share, second row: folder pattern (with variables if any)."

## Clarifications

### Session 2026-12-14

- Q: When a pattern like `Photos/{year}/{month}` is used, what should happen to the subfolders inside the selected local folder? → A: Flatten: files from all local subfolders go directly into the resolved date folder.
- Q: If two different photos with the same file name end up in the same date folder, what should happen? → A: Copy both; rename the second (`IMG_0001_1.jpg`) with a warning. A file counts as already copied only if name and size match.
- Q: After you pick a discovered server, should the app also list that server's shares so you can choose one instead of typing its name? → A: Yes. After user name and password are entered, the app lists the shares to pick from; manual entry stays possible.
- Q: When a date pattern is set, how should videos and other non-photo files be sorted? → A: All files use the pattern: photos and videos use their stored recording date, every other file its last-modified date (FR-026 fallback).
- Q: Before the new screens are implemented, should a clickable prototype be reviewed and approved, and if so, which kind? → A: Yes, a rough, throwaway clickable prototype (tool to be decided); the look only approximates the app, but the UX flow (every step, state and transition) is shown in detail. Reviewed and approved before the screens are implemented.
- Q: How should the home screen show server and remote folder? → A: No full UI rework. Server, share and remote folder are combined into one "Destination" step. Without a saved server, tapping it opens the server setup (with discovery and share list) and then the folder picker. With a saved server, it opens the folder picker directly, which offers "Change" for server and share. Changing server or share resets the folder without a confirmation dialog and leads straight to the folder picker of the new share. Leaving the picker without selecting leaves Destination at "Select a folder on <server>" with Copy Now disabled.
- Q: Which prototype form is used for this feature, given no prototype tool is decided yet? → A: Text wireframes of every screen state in `contracts/ui-contracts.md`, reviewed and approved by the product owner.

### Session 2026-12-14 (amendment)

- Q: Which time ranges should the filter offer? → A: All time (default), the presets Last 7 days, Last 30 days and This year, and a custom from–to range.
- Q: Which file types should the filter offer? → A: Images and Videos as checkboxes, plus a free list of extra file extensions (for example `pdf, mp3`).
- Q: Which filter applies to setups saved before this update (they copy every file today)? → A: Existing setups keep "All file types"; new setups default to Images + Videos.
- Q: Should the home screen show that a file filter is active? → A: Yes, as a small third line on the Destination step, only when the filter is not "All file types, All time" (for example `Images, Videos · Last 30 days`).
- Q: Should a paused copy stop on its own if it is not resumed for a long time? → A: No. It stays paused until the user taps Resume or Stop, or the system ends the run (then it is marked as interrupted).
- Q: How should Stop behave in the copy notification, where a confirmation dialog cannot be shown? → A: The notification offers only Pause and Resume; Stop is offered only on the progress screen, with confirmation.

### Session 2026-12-14 (amendment 2, after second device test)

- Q: The sectioned Destination screen is confusing, and "Find servers", "Choose" (share) and the folder chooser look and behave differently. What should change? → A: Destination becomes a hub list; each section opens its own screen. All pickers (server, share, remote folder) use one full-screen layout. App-wide interaction rules R1–R7 apply (`contracts/ui-contracts.md`).
- Q: How should editors save? → A: Each editor (Share, Folder pattern, Filter) has a Save button pinned at the bottom; leaving with unsaved changes asks "Discard changes?". This replaces autosave for pattern and filter.
- Q: The start-copy confirmation shows a file count and size that differ from the result when a filter is set. What should it show? → A: Only the target ("Copy to \\\\server\\share\\folder?"); count and size are left out (FR-048).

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

1. **Given** a server and a remote folder are set, **When** the user views the home screen, **Then** one Destination step shows server, share and folder together (two lines, see User Story 7 and FR-010); there is no separate server or remote folder setting.
2. *(Amended by User Story 4)* **Given** any configuration, **When** the user taps Destination, **Then** the Destination screen opens; the server setup (with discovery and share list) is reached through its Share section.
3. *(Amended by User Story 4)* **Given** a share is configured, **When** the user taps Root folder on the Destination screen, **Then** the folder chooser opens as an overlay and shows the server and share.
4. **Given** a remote folder is selected, **When** the user changes the server or share via the Share section and saves, **Then** the remote folder is reset without a confirmation dialog and the folder chooser of the new share opens.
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

### User Story 4 - Configure the destination in one sectioned screen (Priority: P1)

Tapping Destination on the home screen always opens one Destination screen with four sections in a fixed order: **Share** (server and share), **Root folder**, **Folder pattern** and **Filter**. Each section shows its current value. The share is chosen through the existing server setup (with discovery and share list); the root folder is chosen in a folder chooser that opens as an overlay on top of the Destination screen; the pattern is edited in place with its preview; the filter limits which files are copied by file type and by date. New setups copy only images and videos from all time.

**Why this priority**: The device test showed that jumping between separate screens hides how share, folder, pattern and filter relate. One screen with all four parts makes the destination understandable and adds the most-wanted filter.

**Independent Test**: On a fresh install, open Destination, set the share, pick a root folder in the overlay, enter `{year}/{month}`, keep the default filter, and copy a folder with photos, a video and a PDF: the photo and video are copied into date folders, the PDF is not copied, and the summary says one file was filtered out.

**Acceptance Scenarios**:

1. **Given** any configuration, **When** the user taps Destination on the home screen, **Then** the Destination screen opens with the sections Share, Root folder, Folder pattern and Filter in this order, each showing its current value or "Not set".
2. **Given** no share is set, **When** the user views the Destination screen, **Then** Root folder, Folder pattern and Filter are visibly disabled and say that a share must be chosen first.
3. **Given** the user taps Share, **When** they save a server and share in the server setup, **Then** they return to the Destination screen; if server or share changed, the root folder is reset without a dialog and the folder chooser overlay opens automatically.
4. **Given** a share is set, **When** the user taps Root folder, **Then** a folder chooser opens as an overlay on the Destination screen, showing the server and share; selecting a folder closes the overlay and shows the folder in the section; dismissing it changes nothing.
5. **Given** a root folder is set, **When** the user edits the Folder pattern section, **Then** the live preview, validation and change notice of User Story 3 apply in that section.
6. **Given** a new setup, **When** the user opens the Filter section, **Then** Images and Videos are selected, no extra extensions are listed, and the time range is All time.
7. **Given** a setup saved before this update, **When** the user opens the Filter section, **Then** "All file types" is selected and the time range is All time, so copies behave as before.
8. **Given** a filter is set, **When** a copy runs, **Then** only files that match both the type and the time range are copied; all other files are skipped without an error and counted as "filtered out" in the summary.
9. **Given** the time range is a preset or a custom range, **When** a file's date is outside it or the file has no usable date, **Then** the file is filtered out.

---

### User Story 5 - Pause or stop a running copy (Priority: P2)

While a copy runs, the user can pause and resume it from the progress screen and from the notification, and stop it for good from the progress screen.

**Why this priority**: Long copies block the network or drain the battery at a bad moment; today the only way to stop is to kill the app.

**Independent Test**: Start a copy of many files, tap Pause, verify no more files are transferred, tap Resume and verify the copy finishes; start again, tap Stop, confirm, and verify the summary says "Stopped" and a rerun skips the files already copied.

**Acceptance Scenarios**:

1. **Given** a copy is running, **When** the user taps Pause, **Then** within 5 seconds no more data is transferred, the progress screen and notification show "Paused"; the progress screen offers Resume and Stop, the notification offers Resume.
2. **Given** a copy is paused, **When** the user taps Resume, **Then** the copy continues with the next file not yet completed and finishes as usual.
3. **Given** a copy is running or paused, **When** the user taps Stop and confirms, **Then** the copy ends, the incomplete file is cleaned up, files already copied stay on the server, and the summary shows "Stopped by user" with the counts so far.
4. **Given** the user taps Stop, **When** they cancel the confirmation, **Then** the copy continues in its previous state (running or paused).
5. **Given** a copy was paused or stopped, **When** the log is opened, **Then** each pause, resume and stop is logged with its time.

---

### User Story 6 - See the latest problems first in the log (Priority: P2)

The log view lists the newest entries at the top and initially shows only warnings and errors, so problems are visible without scrolling or filtering.

**Why this priority**: After a run the user wants to know what went wrong; info entries and old entries currently hide the problems.

**Independent Test**: Run a copy that produces info, warning and error entries, open the log: the newest entry is on top and only warning, error and critical entries are shown until the user turns Info on.

**Acceptance Scenarios**:

1. **Given** a log with several entries, **When** the user opens the log view, **Then** the entries are sorted by time, newest first.
2. **Given** the log view is opened, **When** no filter has been changed in this view yet, **Then** Warning, Error and Critical are selected and Info is not.
3. **Given** the default filter, **When** the user turns Info on, **Then** info entries appear in the same newest-first order.
4. **Given** a run is in progress, **When** new entries are written, **Then** they appear at the top.

---

### User Story 7 - Clearer home screen labels (Priority: P3)

The home steps show their titles without numbers ("Local folder", "Destination", "Copy"). The Destination step shows two lines: the first with server and share, the second with the root folder and the folder pattern, including its variables.

**Why this priority**: Small visual corrections from the device test; the order of the steps already shows the sequence.

**Independent Test**: With server `nas`, share `photos`, root folder `Backup` and pattern `{year}/{month}`, the home screen shows "Destination" with the lines `\\nas\photos` and `/Backup/{year}/{month}`, and no step title starts with a number.

**Acceptance Scenarios**:

1. **Given** the home screen, **When** it is shown, **Then** the step titles are "Local folder", "Destination" and "Copy" without leading numbers.
2. **Given** server, share, root folder and pattern are set, **When** the home screen is shown, **Then** the Destination step's first line shows `\\server\share` and its second line shows the root folder followed by the pattern as entered, for example `/Backup/{year}/{month}`.
3. **Given** no pattern is set, **When** the home screen is shown, **Then** the second line shows only the root folder.
4. **Given** the root folder is not selected, **When** the home screen is shown, **Then** the second line says "Select a folder" and Copy Now stays disabled as in User Story 2.
5. **Given** the filter is anything other than All file types and All time, **When** the home screen is shown, **Then** the Destination step shows a small third line summarizing it (for example `Images, Videos · Last 30 days`); with All file types and All time there is no third line.

---

### User Story 8 - One consistent way to configure and choose (Priority: P1)

The Destination screen is a short list: Share, Root folder, Folder pattern, Filter, each with its current value. Tapping a row opens a screen for that item only. Server, share and remote folder are chosen in pickers that all look and work the same: a full screen with ←, a status line, the list with the current value marked, and reload. Editors all save with a Save button and ask before discarding changes.

**Why this priority**: The second device test found the sectioned screen confusing and the three pickers inconsistent (bottom sheet, dialog, overlay).

**Independent Test**: From home, open Destination, then Share; open the server picker from the Server field and pick a server; open the share picker from the Share field and pick a share; Save leads to the folder picker; choose a folder and return to the hub. Open Folder pattern, change it, press ←, and confirm "Discard changes?"; the hub still shows the old pattern.

**Acceptance Scenarios**:

1. **Given** the Destination hub, **When** it is shown, **Then** it lists Share, Root folder, Folder pattern and Filter with their current values; the last three are dimmed with "Choose a share first" while no share is set.
2. **Given** the Share editor, **When** the user taps the list icon in the Server field or in the Share field, **Then** a full-screen picker opens with the same layout for both; tapping an entry fills the field and returns; ← returns without a change.
3. **Given** a share was changed and saved, **When** saving finishes, **Then** the folder picker of the new share opens; choosing a folder returns to the hub.
4. **Given** any editor with unsaved changes, **When** the user presses ← or the system back, **Then** "Discard changes?" is asked; Discard leaves without saving, Cancel stays.
5. **Given** an editor without changes, **When** the user presses ←, **Then** it closes without a question.
6. **Given** the pattern or filter editor, **When** the user taps Save with valid input, **Then** the value is saved, the editor closes and the hub shows "Saved" briefly; invalid input keeps Save disabled and shows the error.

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
- Filter with no type selected (Images and Videos off and no extra extension): not allowed; the section shows "Select at least one file type" and keeps the last valid filter.
- Extra extensions entered with a dot, in upper case, or with spaces (` .PDF `): accepted and normalized (`pdf`); duplicates are removed; invalid entries (containing `/`, `\` or `*`) are rejected with a message.
- Custom date range with "from" after "to": rejected with a message; both dates are inclusive days in the device's time zone.
- A filter that matches no files: the copy finishes immediately with "0 copied, N filtered out" and a warning in the log.
- Relative presets (Last 7 days, Last 30 days, This year) are evaluated once when the copy starts.
- Pausing while a file is half written: the partial file is discarded and copied again from the start on resume.
- A run stays paused for hours: it is not stopped by the app; if the system ends it (for example the daily background time limit), it is marked as interrupted.
- The app process is killed while a run is paused: the run is marked as interrupted (existing behavior) and the next Copy Now starts a new run that skips copied files.
- Network loss while paused: no retry happens while paused; on resume the existing wait-and-retry behavior applies.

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

- **FR-009**: The home screen MUST present local folder, destination (server, share and remote folder combined in one step), and copy as one ordered flow, each with a clear state (not set, needs attention, ready). Step titles MUST NOT carry leading numbers. No complete UI rework beyond this is required.
- **FR-010**: The Destination step MUST show two lines: the first with server and share (`\\server\share`), the second with the root folder followed by the folder pattern exactly as entered, including variables (for example `/Backup/{year}/{month}`); without a pattern, only the root folder. When the file filter is not "All file types, All time", a smaller third line MUST summarize it (types and time range). *(Amended: replaces the single `\\server\share\folder` line.)*
- **FR-011**: Steps that depend on an earlier step MUST be visibly disabled, and MUST say which step is required first.
- **FR-012**: Saving a change to the server address or share MUST reset the selected remote folder and open the folder chooser of the new share directly (as the overlay of FR-030); no confirmation dialog is shown.
- **FR-012a**: Tapping Destination MUST open the Destination screen (FR-028). *(Amended: replaces the direct jump to server setup or folder picker.)*
- **FR-013**: After the remote folder is reset, the system MUST show that a new selection is required and MUST keep Copy Now disabled with a visible reason until it is made.
- **FR-014**: Changing only the user name or password (same server and share) MUST NOT reset the remote folder.
- **FR-015**: The folder chooser MUST show which server and share it is browsing. Changing server or share is done in the Share section of the Destination screen. *(Amended: the "Change" action inside the picker is no longer required.)*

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

**Destination screen and filter**

- **FR-028**: The Destination screen MUST show the sections Share, Root folder, Folder pattern and Filter in this order, each with its current value or "Not set". Root folder, Folder pattern and Filter MUST be disabled with the reason "Choose a share first" while no share is set.
- **FR-029**: The Share section MUST open the server setup (discovery, share list, connection test) and return to the Destination screen after saving or leaving it.
- **FR-030**: The Root folder section MUST open the folder chooser as an overlay on the Destination screen. Selecting a folder MUST save it and close the overlay; dismissing the overlay MUST leave the previous selection unchanged.
- **FR-031**: The Folder pattern section MUST provide the pattern editor of FR-016–FR-019 and FR-024 in place. A valid pattern MUST be saved without a separate confirmation step (the FR-024 notice still applies); an invalid pattern MUST NOT be saved and MUST show its error.
- **FR-032**: The Filter section MUST let the user choose the file types to copy: "All file types", or any combination of Images, Videos and a list of extra file extensions. At least one type MUST be selected. Images and videos are the files the device identifies as images or videos; extra extensions match the file name ending, case-insensitive.
- **FR-033**: The Filter section MUST let the user choose a time range: All time, Last 7 days, Last 30 days, This year, or a custom from–to range (both days inclusive, device time zone). The date compared is the file's creation date with the fallback of FR-026; files without any usable date MUST match only All time.
- **FR-034**: New setups MUST default to Images + Videos and All time. Setups saved before this filter existed MUST default to All file types and All time.
- **FR-035**: Files that do not match the filter MUST NOT be copied, MUST NOT count as errors, and MUST be reported as "filtered out" with their number in the run summary and once in the log (one entry with the count and the active filter). The filter MUST apply in the same way with and without a folder pattern.
- **FR-036**: Filter changes MUST be saved immediately and MUST apply from the next copy; they MUST NOT move or delete files already on the server.

**Pause and stop**

- **FR-037**: The progress screen and the copy notification MUST offer Pause while a copy runs and Resume while it is paused. Stop MUST be offered only on the progress screen, while the copy runs or is paused; the notification MUST NOT offer Stop.
- **FR-038**: Pause MUST stop data transfer within 5 seconds and keep the run open; a partially written file MUST be discarded and copied again from the start on resume. Resume MUST continue with the next file not yet completed. A paused run MUST NOT end on its own; it stays paused until Resume or Stop, unless the system ends it, in which case it is marked as interrupted (existing behavior).
- **FR-039**: Stop MUST ask for confirmation. After confirmation, the run MUST end, incomplete files MUST be cleaned up, completed files MUST stay on the server, and the summary MUST show "Stopped by user" with the counts so far.
- **FR-040**: Every pause, resume and stop MUST be logged with its time.

**Log view**

- **FR-041**: The log view MUST list entries newest first, and new entries during a running copy MUST appear at the top.
- **FR-042**: When the log view is opened, the severity filter MUST show Warning, Error and Critical and hide Info; the user can change the filter while the view is open. The log export is not affected by the view's order or filter.

**Prototype for the amendment**

- **FR-043**: Before User Stories 4–7 are implemented, text wireframes of every new or changed state (Destination screen with all four sections and their disabled, empty, error and set states; folder chooser overlay; filter editing; progress screen running/paused/stopping; log view default; home step labels) MUST be added to `contracts/ui-contracts.md` and approved by the product owner (constitution Review Requirements).

**Consistent interaction (User Story 8; supersedes the in-place editing and overlay parts of FR-029–FR-031 and the immediate saving of FR-036)**

- **FR-044**: The app MUST follow the interaction rules R1–R7 in `contracts/ui-contracts.md`: configuration and choice happen on full screens with ←; no bottom sheets; dialogs only for confirmations, warnings and a single text input; short confirmations as a snackbar.
- **FR-045**: The Destination screen MUST be a hub list of Share, Root folder, Folder pattern and Filter; each row shows its current value and opens its own screen. The FR-028 disabled state applies to the rows.
- **FR-046**: Server, share and remote folder pickers MUST share one layout: title with ←, reload action, status line (loading, empty, error with Retry), list with the current value marked, and "Enter manually" where typing is possible. Tapping an entry picks it and returns; ← returns without a change.
- **FR-047**: The Share, Folder pattern and Filter editors MUST save only with a Save button pinned at the bottom. Leaving with unsaved changes MUST ask "Discard changes?". Saving a changed server or share MUST open the folder picker of the new share (FR-030 folder reset).
- **FR-048**: The confirmation before a copy MUST show only the target path, without file count or total size (replaces 001 FR-014a's count and size; the result's counts are in the progress screen and summary).

### Key Entities

- **Discovered Server**: A server found on the local network during a scan. Attributes: display name, address, time found. It is temporary and is only kept if the user selects it.
- **Setup Step State**: The state of each step of the home flow (not set, needs attention, ready) and the reason, derived from the saved configuration.
- **Target Path Pattern**: A user-defined path made of fixed text and variables, belonging to a remote folder selection. Attributes: pattern text, validity, preview.
- **Resolved Target Path**: The folder that a specific file receives after the variables are evaluated, including which fallbacks were used.
- **File Filter**: The saved selection of which files to copy. Attributes: type selection (all file types, or images, videos and extra extensions), time range (all time, a preset, or a custom from–to range). Belongs to the destination.
- **Run Control State**: Whether a running copy is running, paused or stopping, and who requested the change; ends with the run.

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
- **SC-009**: A user can change share, root folder, pattern and filter from the Destination screen without leaving it except for the server setup, and completes a full destination setup in under 3 minutes.
- **SC-010**: In a test folder with photos, videos and other files from different dates, 100% of copied files match the active filter, and the number of files filtered out in the summary equals the number of non-matching files.
- **SC-011**: After Pause, no further data is written to the server within 5 seconds in 100% of tries; after Stop, no `.part` file remains on the server.
- **SC-012**: When the log view opens after a run with warnings, the newest warning or error is visible without scrolling or changing a filter.
- **SC-013**: Setups saved before the update copy exactly the same files as before (filter defaults to All file types).

## Assumptions

- Users are on a home or office Wi-Fi/LAN; discovery across routers, VPNs and different network segments is out of scope.
- Discovery only finds servers that advertise themselves on the local network; servers that do not advertise remain reachable through manual address entry.
- Only one server and one remote folder are configured at a time, as in the first version; support for several servers or profiles is out of scope.
- The creation date is read from the file's own metadata (photo date taken, video recording date) where it exists; all other files use the fallback in FR-026.
- The path variables apply to the remote folder structure only; renaming files by pattern is out of scope.
- The existing security rules stay in force: SMB1 is not supported, credentials are never logged, and discovery sends no credentials.
- The UI change (story 2) is a rearrangement and clarification of the existing home and server screens; it adds no new data about the server beyond what is already saved.
- Destination screen changes (share, root folder, pattern, filter) are saved immediately; there is no separate Save button on the Destination screen.
- Pause and Stop affect only the current run; a paused run is not resumed automatically after a process restart.
- The filter has no file size or name filters other than extensions; those are out of scope.
- The log export keeps its current content and order.
- The first version's backlog items (API 24 validation, accessibility tests, dependency check) are independent and not part of this feature.
