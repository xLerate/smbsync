# UI Prototype Review: Usability Enhancements (002)

**Purpose**: Constitution workflow step 4 (UX Prototype). This review gate blocks every (UI) task in `tasks.md`.
**Prototype**: text wireframes in `contracts/ui-contracts.md` (spec clarification 2026-12-14, FR-015a).
**How to review**: Walk flows (a)–(c) through the Destination flow diagram and the wireframes, then check each state. Tick an item once its UX is acceptable, possibly with findings noted below.

## Flows

- [ ] (a) First setup: Local folder → Destination → server setup (Find servers, Choose share) → Save → folder picker → Select → Copy (US1, US2)
- [ ] (b) Change server: Destination → folder picker → Change → new share → Save → folder picker of new share (no dialog) → Back → Destination "Select a folder on …", Copy disabled (US2)
- [ ] (c) Date folders: Destination → folder picker → pattern `Photos/{year}/{month}` → preview → Select → Copy with date reading (US3)

## Home (§ HomeScreen)

- [ ] Nothing set up: 3 steps, Destination "Choose server and folder", Copy blocked with reason (FR-009, FR-011)
- [ ] Ready: Destination `\\host\share\path · user` plus pattern line (FR-010)
- [ ] Folder reset: Destination ⚠ "Select a folder on `\\host\share`", Copy disabled with reason (FR-013)
- [ ] Password missing: Destination ⚠ "Password missing"
- [ ] Offline: Copy ⚠, disabled (001)
- [ ] Tap Destination: no server → server setup; server saved → folder picker (FR-012a)

## Server setup (§ SmbConfigScreen)

- [ ] Form with "Find servers" and "Choose"; "Choose" disabled hint (US1, FR-004a)
- [ ] Save after host/share change: no dialog, folder reset, folder picker opens (FR-012)
- [ ] Save after credentials-only change: folder kept, folder picker opens (FR-014)
- [ ] Back without saving: returns to where it was opened from, nothing changed

## Server discovery sheet

- [ ] Scanning, list grows, Stop (FR-002, FR-003)
- [ ] Finished with "Current" chip, Scan again (US1 scenario 5)
- [ ] Nothing found / no local network, manual entry (FR-005, FR-008)

## Share picker

- [ ] Loading · Loaded · Empty · Failed (ACCESS_DENIED / wrong password) (FR-004a)

## Remote folder (§ RemoteFolderScreen)

- [ ] Header "Folders on `\\host\share`" with Change (FR-015)
- [ ] After reset: starts at share root, nothing selected until Select
- [ ] Pattern section collapsed / expanded, chips, live preview (FR-016, FR-019)
- [ ] Invalid pattern error, Select disabled (FR-025)
- [ ] Flatten note; "Files already on the server are not moved" dialog (FR-022, FR-024)

## Copy (§ CopyProgressScreen)

- [ ] "Reading photo dates… (n / total)" (R7)
- [ ] Summary with `FOLDER_CREATED`, `DATE_FALLBACK`, `RENAMED` (FR-018, FR-020, FR-027)

## Findings

<!-- One line per finding: `screen-id`: observation → decision (change / keep / defer) -->

_None yet._

## Spec changes

<!-- Changes applied to spec.md / contracts/ui-contracts.md because of findings -->

_None yet._

## Approval

- [ ] Prototype approved for UI implementation. Name: ______ Date: ______
