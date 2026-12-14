# UI Prototype Review: Usability Enhancements (002)

**Purpose**: Constitution workflow step 4 (UX Prototype). This review gate blocks every (UI) task in `tasks.md`.
**Prototype**: text wireframes in `contracts/ui-contracts.md` (spec clarification 2026-12-14, FR-015a).
**How to review**: Walk flows (a)–(c) through the Destination flow diagram and the wireframes, then check each state. Tick an item once its UX is acceptable, possibly with findings noted below.

## Flows

- [x] (a) First setup: Local folder → Destination → server setup (Find servers, Choose share) → Save → folder picker → Select → Copy (US1, US2)
- [x] (b) Change server: Destination → folder picker → Change → new share → Save → folder picker of new share (no dialog) → Back → Destination "Select a folder on …", Copy disabled (US2)
- [x] (c) Date folders: Destination → folder picker → pattern `Photos/{year}/{month}` → preview → Select → Copy with date reading (US3)

## Home (§ HomeScreen)

- [x] Nothing set up: 3 steps, Destination "Choose server and folder", Copy blocked with reason (FR-009, FR-011)
- [x] Ready: Destination `\\host\share\path · user` plus pattern line (FR-010)
- [x] Folder reset: Destination ⚠ "Select a folder on `\\host\share`", Copy disabled with reason (FR-013)
- [x] Password missing: Destination ⚠ "Password missing"
- [x] Offline: Copy ⚠, disabled (001)
- [x] Tap Destination: no server → server setup; server saved → folder picker (FR-012a)

## Server setup (§ SmbConfigScreen)

- [x] Form with "Find servers" and "Choose"; "Choose" disabled hint (US1, FR-004a)
- [x] Save after host/share change: no dialog, folder reset, folder picker opens (FR-012)
- [x] Save after credentials-only change: folder kept, folder picker opens (FR-014)
- [x] Back without saving: returns to where it was opened from, nothing changed

## Server discovery sheet

- [x] Scanning, list grows, Stop (FR-002, FR-003)
- [x] Finished with "Current" chip, Scan again (US1 scenario 5)
- [x] Nothing found / no local network, manual entry (FR-005, FR-008)

## Share picker

- [x] Loading · Loaded · Empty · Failed (ACCESS_DENIED / wrong password) (FR-004a)

## Remote folder (§ RemoteFolderScreen)

- [x] Header "Folders on `\\host\share`" with Change (FR-015)
- [x] After reset: starts at share root, nothing selected until Select
- [x] Pattern section collapsed / expanded, chips, live preview (FR-016, FR-019)
- [x] Invalid pattern error, Select disabled (FR-025)
- [x] Flatten note; "Files already on the server are not moved" dialog (FR-022, FR-024)

## Copy (§ CopyProgressScreen)

- [x] "Reading photo dates… (n / total)" (R7)
- [x] Summary with `FOLDER_CREATED`, `DATE_FALLBACK`, `RENAMED` (FR-018, FR-020, FR-027)

## Findings

<!-- One line per finding: `screen-id`: observation → decision (change / keep / defer) -->

- Home: full step-list rework not wanted → merge server + remote folder into one Destination step (change)
- Server change: "Change server?" dialog not needed, user goes straight to the folder picker (change)

## Spec changes

<!-- Changes applied to spec.md / contracts/ui-contracts.md because of findings -->

- spec.md: US2 scenarios 1–6, FR-009, FR-010, FR-012, FR-012a, FR-015, FR-015a; clarifications 2026-12-14
- contracts/ui-contracts.md: Destination flow, home 1–3, no reset dialog, Change action, wireframes

## Approval

- [x] Prototype approved for UI implementation. Name: ronald-mueller Date: 2026-12-14 ("looks promising – go ahead")

---

## Amendment 2026-12-14 (US4–US7, FR-043)

Review contracts/ui-contracts.md § "Amendment 2026-12-14".

- [x] Navigation: Home → Destination; Share → server setup → back; folder chooser overlay
- [x] Destination screen: four sections, disabled states, "Select a folder"
- [x] Folder pattern section: placement, save on focus loss, notice dialog
- [x] Filter: types/extensions, time range presets, custom dates, error messages
- [x] Folder chooser overlay: auto-open after share change, dismiss behaviour
- [x] Progress: Pause/Resume/Stop buttons, paused state, stop confirmation, notification
- [x] Summary: "Filtered out", "Stopped by user"
- [x] Log view: newest first, default severities, empty text
- [x] Home: titles without numbers, 2–3 Destination lines

### Findings (amendment)

### Approval (amendment)

- [x] Amendment wireframes approved for UI implementation. Name: ronald-mueller Date: 2026-12-14 ("Approve – generate tasks")

