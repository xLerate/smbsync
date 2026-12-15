# UI review: Simple SMB Sync (FR-022 – FR-025)

Review of every screen and dialog before the first store listing. The method is described in research R12.
Screenshots are in [`ui-review/`](ui-review/).

## Method

| Check | How |
|---|---|
| R1–R7 (UI rules, `specs/002-usability-enhancements/contracts/ui-contracts.md`) | Manual walk-through on Pixel 9 Pro (API 36), debug build against the Samba test container |
| Touch targets 48 dp, labels, text contrast | `ScreenAccessibilityTest` (androidTest, T054): Accessibility Test Framework on 17 screen/dialog states, run on the Pixel 9 Pro emulator. ERROR fails the test; all WARNING/INFO results are listed below |
| WCAG AA theme contrast | Computed from `ui/theme/Color.kt` (static scheme, used below Android 12) |
| Dark theme | `cmd uimode night yes` |
| Small phone 360 dp | `wm density 569` on the Pixel 9 Pro (1280 px / 569 dpi = 360 dp) |
| Font 200 % | `settings put system font_scale 2.0` (combined with 360 dp as the worst case) |
| Tablet landscape | `wm size 2560x1600`, `wm density 320` (1280 × 800 dp, Pixel Tablet class) |
| TalkBack | TalkBack enabled on the emulator; adb-injected gestures do not reach TalkBack's touch exploration, so the spoken content was verified from the merged semantics tree (what TalkBack reads) for Home and Destination, plus the ATF label checks |
| minSdk | API 24 emulator (Pixel 2 profile): Home, Destination, About, Local folder and the system folder picker |

ATF limitation: dialogs open in their own window and are not scanned from the screen's root; they were checked manually (all use the Material 3 `AlertDialog` with text buttons).

## Inventory

| # | Screen / dialog | Light | Dark | 360 dp / 200 % | Tablet | ATF |
|---|---|---|---|---|---|---|
| 1 | Home (empty, ready, last copy) | 01, 13 | 31 | 40, 42 | 50 | ✓ |
| 2 | Local folder (hand-off to system picker) | 02 | – | – | – | – |
| 3 | Destination hub | 03, 08 | 32 | 43 | 51 | ✓ |
| 4 | Share editor (smb_config) | 04, 07 | 33 | 41, 44 | 52 | ✓ |
| 5 | "Connection was not tested" dialog | 07b | – | – | – | manual |
| 6 | Server picker | 05 | – | – | – | ✓ |
| 7 | Share picker | 06 | – | – | – | ✓ |
| 8 | Remote folder picker | 09 | – | – | – | ✓ |
| 9 | New folder dialog | 10 | – | – | – | manual |
| 10 | Pattern editor | 11, 15 | – | – | – | ✓ |
| 11 | Filter editor | 12 | 34 | – | – | ✓ |
| 12 | Discard dialog | 14 | – | – | – | manual |
| 13 | Confirm copy dialog | 16 | – | – | – | manual |
| 14 | Notification rationale dialog | 16b | – | – | – | manual |
| 15 | Progress (copying, paused) | 17, 17b | – | – | – | ✓ |
| 16 | Stop dialog | 18 | – | – | – | manual |
| 17 | Summary | 19 | – | 45 | 53 | ✓ |
| 18 | Logs | 20 | – | 46 | – | ✓ |
| 19 | About | 21 | 30 | 47 | – | ✓ |
| 20 | API 24: Home, Destination, About, Local folder, system picker | 70–75 | – | – | – | – |
| 21 | Notifications | `checklists/icon-check/` | – | – | – | – |

Numbers are screenshot prefixes in `ui-review/`.

## Theme contrast (static scheme, WCAG AA ≥ 4.5)

Values for the blue scheme generated from #0D47A1 (F-09, T057).

| Pair | Light | Dark |
|---|---|---|
| onPrimary / primary | 6.43 | 7.71 |
| onPrimaryContainer / primaryContainer | 13.28 | 7.20 |
| onSecondaryContainer / secondaryContainer | 13.32 | 7.28 |
| onError / error | 6.46 | 7.72 |
| onErrorContainer / errorContainer | 13.26 | 7.24 |
| onSurface / surface | 16.72 | 14.41 |
| primary / surface (text buttons) | 6.26 | 10.94 |
| error / surface (Stop) | 6.29 | 10.94 |

All pairs pass. On Android 12+ the app uses dynamic (wallpaper) colors; Material generates those with AA contrast.

## Findings

Severity: high = blocks a task, unreadable or unusable with TalkBack; medium = noticeable friction or polish gap; low = cosmetic.
Decision: set by the maintainer on 2026-12-15 (T056). Wireframes W-01 – W-03 approved.

| ID | Screen | Check | Severity | Finding | Proposal | Decision | Fix |
|---|---|---|---|---|---|---|---|
| F-01 | Share, Pattern, Filter editors | R4 | medium | With the keyboard open, the pinned Save button is hidden behind the keyboard (15). The user has to close the keyboard before saving. | Save bar moves up with the keyboard (W-01) | Fix now | T057 (4ccd5fe) |
| F-02 | Share editor | R2 | medium | After choosing a share from the share list, Save still asks "Connection was not tested" (07b), although listing the shares proved server, user and password. | A successful share listing counts as a tested connection; no dialog | Fix now: run the connection test automatically after a share is picked from the list | T057 (4ccd5fe) |
| F-03 | Share editor | label | low | With empty fields the path preview shows a bare `\\\` (04). | Hide the preview until a server is entered | Fix now | T057 (4ccd5fe) |
| F-04 | Remote folder picker | contrast | medium | The current folder in the breadcrumb is a disabled button: contrast 1.94 (ATF), the most important item is the faintest (09). | Show the current folder as normal bold text (W-02) | Fix now | T057 (4ccd5fe) |
| F-05 | Remote folder picker | TalkBack | low | The "›" separators are read aloud ("›" twice, ATF info). | Hide separators from TalkBack | Fix now | T057 (4ccd5fe) |
| F-06 | Home, editors | contrast | low | Disabled "Copy Now" / Save buttons: contrast 1.82 (ATF). | Accept: WCAG 1.4.3 exempts inactive controls; Home lists the reasons below "Copy" | Accept | – |
| F-07 | Share and Pattern editor | contrast | low | ATF warns 4.24 for text fields; it sampled the outline border (#757780). The entered text is onSurface on surface (about 16:1). | Accept: false positive | Accept | – |
| F-08 | Launcher | label | medium | The Pixel launcher truncates the name to "Simple SMB …". | Option A: launcher label "SMB Sync" (store title and in-app name stay "Simple SMB Sync"). Option B: accept | Accept | – |
| F-09 | All | brand | low | The UI uses wallpaper colors (Android 12+) or the Material baseline purple (below 12); the icon is blue #0D47A1. | Option A: static color scheme generated from #0D47A1 for Android < 12, keep dynamic colors on 12+. Option B: always use the blue scheme. Option C: accept | Fix now: blue scheme from #0D47A1 below Android 12, dynamic colors on 12+ | T057 (4ccd5fe) |
| F-10 | All (tablet landscape) | layout | medium | On a 1280 dp wide screen, fields, cards and buttons stretch over the full width (50–53). | Limit content to 600 dp, centered (W-03) | Fix now | T057 (4ccd5fe) |
| F-11 | Progress | layout | low | Pause/Stop jump up when paused because the speed/ETA row disappears (17 → 17b). | Keep the row while paused, showing "Paused" instead of the speed | Fix now | T057 (4ccd5fe) |
| F-12 | Summary, confirm dialog | layout | low | Long UNC paths wrap after a backslash: "…/IconTest → \" / "\10.0.2.2\public" (45). | Accept (later): wrapping inside paths is hard to avoid | Later (backlog) | – |
| F-13 | Logs | 200 % font | low | At 360 dp / 200 %, the "Critical" chip is cut off (46); the row scrolls sideways. | Accept: the cut-off chip shows that the row scrolls | Accept | – |
| F-14 | Confirm copy dialog | label | low | "Copy to \\\\10.0.2.2\\public?" omits the root folder and pattern; the files go to `\\10.0.2.2\public\Photos\2026` (16). | Show the full destination: "Copy to \\\\10.0.2.2\\public\\Photos\\{year}?" | Fix now | T057 (4ccd5fe) |
| F-15 | Home | wording | low | "Copy Now" is title case; all other buttons use sentence case ("Start copy", "Test connection", "View logs"). | "Copy now" | Fix now | T057 (4ccd5fe) |
| F-16 | Home | TalkBack | low | The copy section reads "Blocked", "Copy", then each reason as separate stops. | Accept (later): merge into "Copy, blocked: …" | Later (backlog) | – |
| F-17 | Local folder (system picker) | minSdk | high | On Android 7 (API 24) the system folder picker opens on "Recent" only; internal storage appears only after ⋮ → "Show internal storage" (74, 75). Most users cannot find their photo folder. | Open the picker with internal storage shown (`android.content.extra.SHOW_ADVANCED`); no visible UI change in the app | Accepted for launch, fix later (FR-023; Android 7 users can still use ⋮ → Show internal storage) | – |

One high-severity finding (F-17). Touch targets: ATF reported no target below 48 dp. Dark theme: no issues (30–34).

## Wireframes (proposed UI changes)

### W-01 Save bar above the keyboard (F-01)

```text
Before (keyboard open)          After (keyboard open)
┌────────────────────────┐      ┌────────────────────────┐
│ ← Folder pattern       │      │ ← Folder pattern       │
│ [Photos/{year}       ] │      │ [Photos/{year}       ] │
│ {year} {month} {day}   │      │ {year} {month} {day}   │
│ Example: …\2026\a.jpg  │      │ Example: …\2026\a.jpg  │
│                        │      │ ┌────────────────────┐ │
│                        │      │ │       Save         │ │
│ ┌────────────────────┐ │      │ └────────────────────┘ │
│ │ q w e r t z u i o p│ │      │ ┌────────────────────┐ │
│ │ a s d f g h j k l  │ │      │ │ q w e r t z u i o p│ │
│ │   (Save hidden)    │ │      │ │ a s d f g h j k l  │ │
│ └────────────────────┘ │      │ └────────────────────┘ │
└────────────────────────┘      └────────────────────────┘
```

Same for Share and Filter editors. The content above scrolls if it does not fit.

### W-02 Breadcrumb current folder (F-04, F-05)

```text
Before:  ↑  \\nas\public  ›  a  ›  b        ("b" greyed out like a disabled button)
After:   ↑  \\nas\public  ›  a  ›  **b**    ("b" normal text color, bold; not a button)
```

Parent crumbs stay tappable text buttons. Separators are not read by TalkBack.

### W-03 Content width on large screens (F-10)

```text
┌──────────────────────────────────────────────────────────────┐
│ ← Share                                                      │
│                ┌──────────────────────────────┐              │
│                │ [Server                   ☰] │              │
│                │ [Share                    ☰] │              │
│                │ [Domain (optional)         ] │              │
│                │ …                            │              │
│                └──────────────────────────────┘              │
│                ┌──────────────────────────────┐              │
│                │            Save              │              │
│                └──────────────────────────────┘              │
└──────────────────────────────────────────────────────────────┘
```

Top bar stays full width; the content column and bottom bar are at most 600 dp wide, centered. Phones are unchanged (≤ 600 dp).

F-02, F-03, F-05, F-11, F-14, F-15 and F-17 change only behavior or text, so they have no wireframe.
