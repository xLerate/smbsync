# UI Prototype Review: Usability Enhancements (002)

**Purpose**: Constitution workflow step 4 (UX Prototype). This review gate blocks every (UI) task in `tasks.md`.
**Prototype**: `prototype/`. Run it with `cd prototype && npm install && npm run dev`, then open http://localhost:5179.
**How to review**: Walk flows (a)–(c) first, then spot-check single states from the sidebar. Tick an item once its UX flow is acceptable, possibly with findings noted below. Use the screen id from the prototype (shown under the phone) when recording findings.

## Flows

- [ ] (a) First setup (`home-empty`): local folder → find server → pick share → pick remote folder → copy (US1, US2)
- [ ] (b) Change server (`home-ready`): change the share → warning → folder reset → home asks for a folder (US2)
- [ ] (c) Date folders (`pattern-from-home`): set `Photos/{year}/{month}` → preview → copy with date reading (US3)

## Home (step list)

- [ ] `home-empty`: nothing set up (US2 · FR-009, FR-010, FR-011)
- [ ] `home-local`: local folder chosen (US2 · FR-009, FR-011)
- [ ] `home-ready`: everything ready (US2 · FR-009, FR-010)
- [ ] `home-offline`: offline (US2 · FR-013)
- [ ] `home-needs-folder`: remote folder needs selecting (US2 scenario 4 · FR-012, FR-013)
- [ ] `home-ready-media`: ready again with the new share (US2 scenario 5)
- [ ] `home-pattern`: ready with folder pattern (US3)

## Server setup

- [ ] `server-empty`: empty form (US1 · FR-001, FR-007)
- [ ] `server-host`: address taken from search (US1 scenario 3 · FR-004)
- [ ] `server-host-pc`: other server picked (US1)
- [ ] `server-creds`: credentials entered (US1 scenario 6 · FR-004a)
- [ ] `server-share`: share chosen (US1 scenario 6)
- [ ] `server-tested`: connection tested (001 behavior)
- [ ] `server-saved`: edit saved server (US2 · FR-012, FR-014)
- [ ] `server-changed`: share changed (US2 · FR-012)
- [ ] `dialog-change-server`: "Change server?" warning (US2 scenario 2–3 · FR-012)

## Server discovery (sheet)

- [ ] `sheet-scanning-1`: searching, 1 found (US1 scenario 1–2 · FR-003)
- [ ] `sheet-scanning-2`: searching, 2 found (US1 · FR-002, FR-003)
- [ ] `sheet-found`: finished (US1 scenario 2–3 · SC-002)
- [ ] `sheet-found-current`: saved server marked (US1 scenario 5)
- [ ] `sheet-empty`: nothing found (US1 scenario 4 · FR-005)
- [ ] `sheet-no-network`: no local network (US1 · FR-008)

## Share list

- [ ] `picker-loading`: loading (US1 scenario 6 · FR-004a)
- [ ] `picker-loaded`: list (US1 scenario 6 · FR-004a)
- [ ] `picker-loaded-b`: list with current share marked (US2)
- [ ] `picker-empty`: no shares available (US1 · FR-004a)
- [ ] `picker-denied`: listing not allowed (US1 scenario 7 · FR-004a)
- [ ] `picker-auth`: wrong password (US1 · FR-004a)

## Remote folder

- [ ] `remote-root`: share root (US2 · FR-015)
- [ ] `remote-handy`: subfolder (US2 · FR-015)
- [ ] `remote-media`: new share after reset (US2 scenario 3)
- [ ] `remote-media-sub`: new share, subfolder (US2 scenario 5)

## Folder pattern

- [ ] `pattern-root`: pattern on share root (US3)
- [ ] `pattern-empty`: section opened, empty (US3 · FR-016, FR-019)
- [ ] `pattern-year`: `{year}` inserted via chip (US3 · FR-019)
- [ ] `pattern-loading`: preview reading date (US3 · FR-019)
- [ ] `pattern-valid`: valid with preview (US3 scenario 1 · FR-019, FR-022)
- [ ] `pattern-invalid`: invalid pattern error (US3 scenario 6 · FR-025)
- [ ] `dialog-pattern-changed`: "existing files are not moved" dialog (US3 scenario 7 · FR-024)

## Copy

- [ ] `confirm-copy` / `progress-copy`: unchanged 001 behavior
- [ ] `confirm-copy-pattern`: confirm with pattern (US3)
- [ ] `progress-dates`: "Reading photo dates…" (US3 · R7)
- [ ] `progress-copy-pattern`: copying into date folders (US3)
- [ ] `summary-pattern`: summary with `FOLDER_CREATED`, `DATE_FALLBACK` and `RENAMED` entries (US3 · FR-018, FR-020, FR-027)

## Findings

<!-- One line per finding: `screen-id`: observation → decision (change / keep / defer) -->

_None yet._

## Spec changes

<!-- Changes applied to spec.md / contracts/ui-contracts.md because of findings -->

_None yet._

## Approval

- [ ] Prototype approved for UI implementation. Name: ______ Date: ______
