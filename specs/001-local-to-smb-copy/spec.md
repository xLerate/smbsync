# Feature Specification: Local to SMB File Copy (MVP)

**Feature Branch**: `001-local-to-smb-copy`  
**Created**: 2025-11-29  
**Status**: Draft  
**Input**: User description: "MVP: Copy files from local Android folder to remote SMB share with folder selection and credential input"

## Clarifications

### Session 2026-11-29

- Q: How should the app keep an interrupted transfer from leaving a half-written file under the real file name? → A: Upload as `<name>.smbsync.part`, verify size, then rename to the final name; leftover `.part` files are deleted on the next run
- Q: When two source files map to the same remote name after sanitization, what happens to the second file? → A: Add a numeric suffix (e.g., `photo_1.jpg`) and log WARNING with original → final name
- Q: When the remote share is full, should the copy stop or continue with remaining files? → A: Stop: log CRITICAL, mark all remaining files failed ("insufficient space"), show partial-success summary
- Q: If Android kills the app or the device reboots during a copy, what happens? → A: No automatic resume in this feature; the operation is logged as "interrupted" and the user restarts it (already-copied files are skipped). Automatic resume is a separate future story
- Q: What is the maximum time "Test Connection" may take before reporting a result? → A: 10 seconds, with a progress indicator

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Select Local Folder for Sync (Priority: P1)

As a user, I want to select a folder on my Android device so that I can specify which files to copy to my network storage.

**Why this priority**: This is the fundamental starting point - users must be able to choose what to copy. Without this, no file operations are possible. This is the first visible value the MVP delivers.

**Independent Test**: Can be fully tested by launching the app, tapping a "Select Local Folder" button, choosing a folder from the Android file picker, and verifying the selected path is displayed. Delivers the value of folder selection without requiring any network connectivity.

**Acceptance Scenarios**:

1. **Given** the app is launched for the first time, **When** the user taps "Select Local Folder", **Then** the Android Storage Access Framework (SAF) folder picker is displayed
2. **Given** the folder picker is displayed, **When** the user selects a folder and confirms, **Then** the app displays the selected folder path and requests persistent access permission
3. **Given** a folder has been selected, **When** the user views the main screen, **Then** the selected folder path is clearly visible with a count of files within it
4. **Given** a folder is already selected, **When** the user taps "Change Folder", **Then** the folder picker reopens allowing selection of a different folder
5. **Given** the user denies folder access permission, **When** returning to the app, **Then** the app displays a clear message explaining why folder access is needed and provides a retry option

---

### User Story 2 - Configure SMB Server Connection (Priority: P1)

As a user, I want to enter my network storage credentials and server details so that the app can connect to my SMB share.

**Why this priority**: This is the second essential component - without SMB connection capability, files cannot be transferred to the network. Together with US1, this forms the minimum connection setup.

**Independent Test**: Can be fully tested by entering server details (hostname/IP, share name, username, password) and tapping "Test Connection". The app should validate the connection and display success/failure without performing any file operations.

**Acceptance Scenarios**:

1. **Given** the user is on the SMB configuration screen, **When** they enter a server hostname or IP address, **Then** the input is validated for basic format correctness
2. **Given** the user has entered server details, **When** they enter a share name (e.g., "backup"), **Then** the full SMB path preview is displayed (e.g., "\\\\192.168.1.100\\backup")
3. **Given** the user enters username and password, **When** they tap "Test Connection", **Then** the app attempts to connect to the SMB share and displays connection status
4. **Given** the connection test succeeds, **When** the user taps "Save", **Then** the credentials are securely stored using Android Keystore and the SMB configuration is saved
5. **Given** the connection test fails, **When** the error is displayed, **Then** the error message indicates the specific problem (network unreachable, invalid credentials, share not found, etc.)
6. **Given** credentials are stored, **When** the user views the SMB settings, **Then** the password is masked but all other details are visible
7. **Given** the user is on a different network, **When** they test the connection, **Then** the app provides a clear message if the server is not reachable

---

### User Story 3 - Select Remote SMB Folder (Priority: P1)

As a user, I want to browse and select a destination folder on my SMB share so that I can control where files are copied.

**Why this priority**: Users need to specify the destination location. Without this, the app would need to assume a default location which may not match user needs. This completes the source→destination path setup.

**Independent Test**: Can be fully tested by successfully connecting to an SMB share (using US2) and then browsing the folder structure to select a destination folder. Verifies folder browsing works without performing any copy operations.

**Acceptance Scenarios**:

1. **Given** the SMB connection is configured and tested successfully, **When** the user taps "Select Remote Folder", **Then** the app displays the root level of the SMB share with a list of folders
2. **Given** the remote folder browser is displayed, **When** the user taps on a folder, **Then** the app navigates into that folder and displays its contents
3. **Given** the user is browsing folders, **When** they tap a "back" or "up" button, **Then** the app navigates to the parent folder
4. **Given** the user has navigated to their desired folder, **When** they tap "Select This Folder", **Then** the app saves the selected remote path and displays it on the main screen
5. **Given** the SMB connection times out while browsing, **When** the timeout occurs, **Then** the app displays an error message and allows the user to retry
6. **Given** a remote folder is selected, **When** the user views the main screen, **Then** both the local folder path and remote folder path are clearly displayed together

---

### User Story 4 - Initiate File Copy Operation (Priority: P1)

As a user, I want to tap a "Copy Now" button so that my selected local files are copied to the remote SMB folder.

**Why this priority**: This is the core value proposition of the MVP - actually transferring files from local to remote. This completes the minimum viable workflow: select source → configure destination → copy files.

**Independent Test**: Can be fully tested by setting up local and remote folders (US1, US2, US3), placing test files in the local folder, tapping "Copy Now", and verifying the files appear in the remote SMB folder. Delivers the complete end-to-end value of the MVP.

**Acceptance Scenarios**:

1. **Given** both local and remote folders are selected, **When** the user taps "Copy Now", **Then** the app validates configuration (folders exist, network reachable) and either starts immediately or displays specific error requiring user action (e.g., "Network unreachable", "Local folder empty")
2. **Given** configuration validation passes, **When** the copy operation starts, **Then** the app displays a confirmation showing total number of files (including all files in subfolders) and total size
3. **Given** the user confirms the copy operation, **When** the copy begins, **Then** the app displays a progress indicator showing the current file being copied (with relative path) and overall progress (files completed / total files)
4. **Given** the copy is in progress, **When** a file is successfully copied, **Then** the file is placed in the remote folder maintaining the same subfolder structure as the source
5. **Given** the copy is in progress, **When** the user navigates away from the app or locks the device, **Then** the copy continues unattended using a foreground service with persistent notification
6. **Given** the copy operation encounters a file that already exists in the remote folder, **When** checking the file, **Then** the app silently skips that file and logs it as "already exists" without prompting the user
7. **Given** the copy operation encounters an error for a specific file (network timeout, permission denied), **When** the error occurs, **Then** the app logs the error with appropriate severity level, skips that file, and continues with remaining files without user intervention
8. **Given** the device is locked during copy, **When** files continue to transfer, **Then** the foreground service maintains a wake lock and the notification shows current progress
9. **Given** all files are processed (copied, skipped, or failed), **When** the operation completes, **Then** the app displays a completion summary with statistics and allows the user to view detailed logs
10. **Given** the copy completes with some errors or skipped files, **When** the summary is displayed, **Then** it shows successful files count, skipped files count (already existed), and failed files count with access to detailed error logs
11. **Given** the user taps "Copy Now" without both folders selected, **When** the button is tapped, **Then** the app displays a clear error message indicating which selection is missing (pre-operation validation)

---

### Edge Cases

- **What happens when the local folder is empty (no files in folder or any subfolders)?**  
  The app detects this during pre-operation validation (before "Copy Now" is confirmed) and immediately displays an error: "No files found in selected folder or subfolders. Please select a different folder or add files." This prevents starting an operation that cannot succeed.

- **What happens when the network connection is lost during copy?**  
  The app silently detects the network failure, logs it with ERROR severity, pauses the operation internally, and continues retrying with exponential backoff (without user prompt). The notification shows "Waiting for network..." status. When connectivity returns, the operation resumes automatically from where it left off. Already copied files are not re-copied. User can view connection issues in detailed logs after completion.

- **What happens when the remote SMB share runs out of space during copy?**  
  The app detects the "disk full" error, logs it with CRITICAL severity, stops the operation (no further files are attempted), marks all remaining files as failed due to "insufficient space", and shows a partial-success summary indicating the failure reason. The partially uploaded `.smbsync.part` file is deleted if possible. No user prompt during operation - user reviews the log afterward.

- **What happens when a file with the same name already exists in the remote folder?**  
  The app silently skips existing files without user prompt. Files with matching names in the remote folder are not overwritten or re-copied. This is logged with INFO severity as "file already exists - skipped". The completion summary shows the count of skipped files due to conflicts.

- **What happens when the user's SMB credentials expire or change during copy?**  
  Credentials are checked against the server before the copy starts (FR-022), so invalid credentials are reported before any file is touched. If authentication fails mid-run on an individual file, the app logs it with ERROR severity, marks that file as failed due to "authentication error", and continues attempting remaining files (in case it's intermittent). If the session cannot be opened at all at operation start, the operation fails fast: it logs CRITICAL and marks every file as failed with "authentication error" without attempting them. Operation completes showing failures. No user prompt during operation - user can review logs and update credentials for retry.

- **What happens when files contain special characters or very long names?**  
  The app sanitizes filenames according to SMB/Windows naming rules automatically, logs any renaming with WARNING severity (original → sanitized name), and continues the operation. If two source files in the same folder map to the same sanitized name, the later one receives a numeric suffix before the extension (e.g., `photo_1.jpg`, `photo_2.jpg`), also logged with WARNING (original → final name); no source file is skipped because of a sanitization collision. User can review renamed files in the detailed logs.

- **What happens when a transfer is interrupted mid-file (network loss, error, app killed)?**  
  Files are always uploaded under a temporary name (`<name>.smbsync.part`) and renamed to the final name only after the transferred size has been verified. A partially written file therefore never appears under its final name and can never be mistaken for an already-existing file. Leftover `.smbsync.part` files in the target folders are deleted at the start of the next copy operation (logged with INFO).

- **What happens when Android kills the app process or the device reboots during copy?**  
  The operation is not resumed automatically. On next app start, the unfinished operation is marked "interrupted" in the logs (WARNING) and shown on the home screen; the user can tap "Copy Now" again. Files already copied are skipped (FR-025) and leftover `.smbsync.part` files are cleaned up, so restarting redoes only unfinished files.

- **What happens when the Android device goes to sleep or gets locked during copy?**  
  The foreground service maintains a partial wake lock to keep the network active and continue transferring files. The persistent notification remains visible on the lock screen showing current progress. The operation continues completely unattended until completion. The wake lock is held for the whole copy run (gaps between files are too short to be worth releasing it) and released as soon as the run ends, fails or is cancelled; the device can then sleep normally.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: System MUST use Android Storage Access Framework (SAF) to allow users to select a local folder from any accessible storage (internal, SD card, USB-OTG)
- **FR-002**: System MUST persist the selected local folder path across app restarts using saved URI permissions
- **FR-003**: System MUST display the number of files in the selected local folder, counted recursively including all subfolders (same count as FR-014), before copy operation begins
- **FR-003a**: System MUST copy all files in the selected local folder AND all files in subfolders recursively (matching traditional backup behavior)
- **FR-004**: System MUST provide a form for users to enter SMB connection details: server hostname/IP, share name, optional domain/workgroup, username, and password
- **FR-005**: System MUST validate SMB server address format (hostname or IP address) before attempting connection
- **FR-006**: System MUST provide a "Test Connection" function that attempts to connect to the SMB share without performing file operations
- **FR-007**: System MUST encrypt and store SMB credentials using Android Keystore API
- **FR-008**: System MUST never log SMB credentials in plain text (passwords must be redacted in all logs)
- **FR-009**: System MUST display SMB connection errors with specific error types: network unreachable, authentication failed, share not found, timeout
- **FR-010**: System MUST allow users to browse the SMB share folder structure to select a destination folder
- **FR-011**: System MUST display folder navigation controls (up/back, breadcrumb path) while browsing SMB folders
- **FR-012**: System MUST persist the selected remote folder path across app sessions
- **FR-013**: System MUST display both local and remote folder paths clearly on the main screen before copy operation
- **FR-014**: System MUST count all files in the selected folder and all subfolders recursively before starting copy operation (this count is the one displayed per FR-003 and confirmed per FR-014a)
- **FR-014a**: System MUST show a confirmation dialog before starting copy operation, including total file count (recursive) and total size
- **FR-015**: System MUST display real-time progress during copy operations: current file with relative path, files completed/total, and percentage
- **FR-016**: System MUST preserve the subfolder structure when copying files (e.g., if source has "Photos/2024/Jan/pic.jpg", remote will have the same path structure)
- **FR-017**: System MUST perform file copy operations in a background thread to avoid blocking the UI
- **FR-018**: System MUST use a foreground service with persistent notification for copy operations to ensure unattended completion even when app is backgrounded or device is locked
- **FR-019**: System MUST hold a partial wake lock for the duration of a copy run (from start until completion, failure or cancellation) to prevent network interruption when the device sleeps, and MUST release it when the run ends
- **FR-020**: System MUST upload each file under a temporary name (`<name>.smbsync.part`), verify the remote size equals the source size, and only then rename it to the final name and mark it complete; on verification failure the temporary file is deleted and the file is marked failed
- **FR-021**: System MUST operate in fully unattended mode - no user prompts or interaction required during copy operation
- **FR-022**: System MUST validate all pre-conditions before starting copy (folders exist, network reachable, credentials valid) and only prompt user for configuration errors detected before operation starts
- **FR-023**: System MUST handle runtime errors (network failures, authentication errors, file conflicts, permission errors) by logging them and continuing with remaining files without user intervention; the sole exception is "disk full" on the remote share, which stops the operation, logs CRITICAL, and marks all remaining files failed ("insufficient space")
- **FR-024**: System MUST implement structured logging with severity levels: INFO (file copied, file skipped), WARNING (filename sanitized), ERROR (file failed, network issue), CRITICAL (operation-level failures like disk full)
- **FR-025**: System MUST skip files that already exist in the remote folder (same name and path) silently, logging with INFO severity
- **FR-026**: System MUST automatically retry network operations with exponential backoff when transient failures occur (connection timeout, temporary unavailability); loss of device connectivity is handled per FR-031
- **FR-027**: System MUST provide a completion summary showing: total files copied, files skipped (already existed), failed files count, total size transferred, time taken, and access to detailed logs
- **FR-028**: System MUST persist detailed operation logs including: timestamp, file path, action (copied/skipped/failed), reason (if skipped/failed), and severity level
- **FR-029**: System MUST allow users to view, filter (by severity), and export detailed logs after operation completes
- **FR-030**: System MUST support SMB2 and SMB3 protocols (SMB1 is excluded due to security vulnerabilities and modern systems having it disabled by default)
- **FR-031**: System MUST handle network interruptions by automatically retrying with backoff, updating notification status ("Waiting for network..."), and resuming when connectivity returns; waiting for the network does not consume FR-026 retry attempts
- **FR-032**: System MUST prevent duplicate file transfers by tracking which files have already been successfully copied in the current session
- **FR-033**: System MUST request only the permissions needed for this feature: network access (INTERNET, ACCESS_NETWORK_STATE), unattended operation (WAKE_LOCK, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC), progress notifications (POST_NOTIFICATIONS, requested at runtime before the first copy on Android 13+; denial MUST NOT block copying), and folder access via SAF only (no broad storage permissions)
- **FR-034**: System MUST update the persistent notification with real-time progress even when app is not in foreground or device is locked
- **FR-035**: System MUST delete leftover `.smbsync.part` files in the target folder tree at the start of each copy operation and log each deletion with INFO severity
- **FR-036**: System MUST resolve sanitized-name collisions by appending a numeric suffix before the extension (e.g., `photo_1.jpg`) and log original → final name with WARNING severity; no file is skipped due to a collision
- **FR-037**: System MUST detect on app start an operation that ended without completion (process killed, reboot), mark it "interrupted" in the logs with WARNING severity, and show it on the home screen; it MUST NOT resume automatically
- **FR-038**: System MUST set each copied file's last-modified time on the server to the source file's last-modified time (added 2026-11-29 after device testing showed copy-time stamps). If the source reports no time, the server time is kept and the file still counts as copied; the creation time is not preserved

### Key Entities

- **LocalFolder**: Represents the user-selected source folder on the Android device
  - Selected via Android Storage Access Framework URI
  - Persisted URI with long-term access permission
  - Contains a list of files to be copied (discovered at copy time)
  - Path display string for user visibility

- **SMBConnection**: Represents the configuration for connecting to a remote SMB share
  - Server address (hostname or IP)
  - Share name
  - Username (stored in plain text)
  - Password (encrypted via Android Keystore)
  - Remote folder path (selected via browsing)
  - Connection state (untested, connected, failed)
  - Last connection test result and timestamp

- **CopyOperation**: Represents a single file copy session from local to remote
  - Source folder reference
  - Destination folder reference
  - List of files to copy with individual file status (pending, in-progress, completed, skipped, failed)
  - Overall progress metrics (files completed, bytes transferred, time elapsed)
  - Operation mode (unattended)
  - Wake lock status (active/released)
  - Network retry state (current retry count, backoff interval)
  - Completion status (completed, completed with errors, stopped - disk full, interrupted) and summary

- **OperationLog**: Represents detailed logging of copy operation events
  - Timestamp for each log entry
  - Severity level (INFO, WARNING, ERROR, CRITICAL)
  - File path (if file-specific event)
  - Action performed (copied, skipped, failed, retrying, etc.)
  - Reason/details (e.g., "already exists", "network timeout", "filename sanitized: old → new")
  - Exportable format for user review

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Users can complete the full workflow (select local folder → configure SMB → select remote folder → start copy) for the first time in under 5 minutes with clear on-screen guidance
- **SC-002**: File copy operations handle at least 1000 files without crashing or significant memory growth
- **SC-003**: Users receive a connection test result (success or specific failure reason) within 10 seconds in all cases, including unreachable servers, with a progress indicator shown while testing
- **SC-004**: Copy operations run completely unattended - zero user prompts or required interactions once operation begins (only pre-operation validation errors require user action)
- **SC-005**: Copy operations continue successfully when the app is minimized or device is locked, with visible progress in persistent notification
- **SC-006**: After every copy operation, 100% of source files are accounted for as copied, skipped, or failed with a logged reason, and zero partially written files exist under a final file name on the remote share
- **SC-007**: When individual files fail to copy (due to permissions, name issues, etc.; remote disk full is the exception and stops the operation per FR-023), the remaining files continue to process automatically without stopping the operation
- **SC-008**: Network interruptions are handled transparently with automatic retry - operations resume within 30 seconds of connectivity restoration without user intervention
- **SC-009**: Users can filter and review detailed operation logs by severity level (INFO, WARNING, ERROR, CRITICAL) to understand what happened during unattended operation
- **SC-010**: Users can identify why specific files failed from the log entries without needing technical knowledge (e.g., "File already exists - skipped" or "Network connection lost - will retry")
- **SC-011**: The UI stays smooth: folder and log lists with 2,000 entries scroll without visible stutter, and no network or disk access happens on the main thread (enforced by StrictMode in debug builds)
- **SC-012**: Users receive confirmation that files are fully transferred (not partial) before each file is marked complete
- **SC-013**: Credentials stored in the app cannot be extracted or logged in plain text, meeting basic security requirements for password storage
- **SC-014**: Device battery drain during unattended copy operations is reasonable (<10% per hour for active transfers on typical hardware)

## Assumptions

- Users have basic knowledge of their network setup (SMB server address, share name, credentials)
- The SMB server is accessible from the Android device's network (same LAN or VPN)
- Users have write permissions to the selected remote folder on the SMB share
- File sizes are reasonable for mobile network transfer (app does not need to handle multi-gigabyte single files in MVP)
- Users running the app have Android 7.0 (API 24) or higher (lowest level supported by current AndroidX/Compose, per constitution Principle III)
- File conflict resolution: Files with existing names in the remote folder are skipped (not overwritten)
- SMB protocol support: SMB2 and SMB3 only (SMB1 excluded for security reasons)
- Copy operations are recursive: all files in selected folder and all subfolders are copied
- Copy operations run in fully unattended mode: no user interaction required once started, all errors handled via logging
- Copy operations are one-way (local → remote); synchronization features (detecting changes, bidirectional sync) are post-MVP
- Device may be locked during copy operations and the operation will continue running

## Out of Scope (Post-MVP)

- Scheduled automatic sync operations
- Bidirectional synchronization (remote → local or merge)
- Sync profile management (multiple saved configurations)
- File filtering options (by type, size, date, pattern)
- Mirror/Archive/Move sync modes (MVP is copy-only)
- Advanced conflict resolution options (overwrite, rename, ask user, compare dates/sizes)
- SMB1 protocol support (excluded for security)
- Automatic discovery of SMB servers on the local network (e.g. mDNS/DNS-SD `_smb._tcp`, WS-Discovery), so the user can pick a server from a list instead of typing the address; the MVP requires a manually entered host
- Custom SMB port: the MVP always uses TCP 445. A later story adds an "Advanced" section in the server dialog for a non-default port (e.g. NAS behind port forwarding or Samba in a container); until then the port can only be changed for debug builds via `-PsmbTestPort` (2026-11-29: a phone build installed with `-PsmbTestPort=1445` could not reach the user's server on 445)
- Integration with external schedulers (Tasker, etc.)
- Automatic resume of an operation after app process death or device reboot (planned as a separate story)
- Batch operations or sync history
- Cloud storage support (only SMB in MVP)
- Multi-device coordination or sync state sharing

## Dependencies

- **Android Storage Access Framework (SAF)**: Required for secure, permission-based folder access across different storage types
- **SMB Client Library**: smbj 0.15.0 (Apache 2.0, SMB 2.0.2–3.1.1 with encryption and signing), chosen in research.md R1; it replaces the legacy jcifs-ng
- **Android Keystore API**: Required for secure credential storage
- **Network Connectivity**: Requires local network or VPN connection to SMB server

## Risks & Mitigations

- **Risk**: SMB library compatibility issues across different NAS vendors and SMB implementations  
  **Mitigation**: Test against common NAS systems (Synology, QNAP, Windows Server, Samba) during development

- **Risk**: Android battery optimization may kill unattended background copy operations  
  **Mitigation**: Use foreground service with persistent notification, and hold a partial wake lock for the duration of the copy run (no battery optimization exemption request, per FR-033). Test unattended operation across multiple Android versions.

- **Risk**: Users may not understand SMB terminology (share, hostname, etc.)  
  **Mitigation**: Provide clear labels, tooltips, and example inputs in the UI (e.g., "Server: 192.168.1.100 or mynas.local")

- **Risk**: Network interruptions causing incomplete file transfers during unattended operation  
  **Mitigation**: Implement file verification after each transfer, automatic retry with exponential backoff, and clear logging of retry attempts. Resume from last successful file when network returns.

- **Risk**: Users may not check logs after unattended operation completes, missing important errors  
  **Mitigation**: Completion notification clearly indicates success vs partial success vs failure. Use notification badges or alert icons to draw attention to issues that need review.

- **Risk**: Wake lock usage during long unattended operations may significantly drain battery  
  **Mitigation**: Use a partial wake lock (not a full wake lock), release it immediately when the run ends (with a 6 h safety timeout), and include battery drain metrics in success criteria testing.

---

**Specification Status**: ✅ Complete - All clarifications resolved + Unattended operation requirement added. Ready for planning phase (`/speckit-plan`).

**Clarification Decisions Made**:
- File conflicts: Skip existing files (safe, simple for MVP)
- SMB protocols: SMB2 and SMB3 only (modern, secure)
- Copy behavior: Recursive copy including all subfolders (traditional backup behavior)
- Operation mode: Fully unattended with structured logging (no user prompts during operation)
