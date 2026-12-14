# Contract: About screen (FR-011) — wireframe, needs maintainer approval

Entry: ⓘ icon (content description "About") at the end of the Home top bar.

```text
┌──────────────────────────────────────────┐
│ ←  About                                 │
├──────────────────────────────────────────┤
│                                          │
│              [ app icon 72dp ]           │
│             Simple SMB Sync              │
│              Version 0.9.0               │
│                                          │
│  Copies folders from this phone to SMB   │
│  shares on your NAS or computer.         │
│                                          │
│  Source code                          ↗  │
│  github.com/xLerate/smbsync              │
│ ──────────────────────────────────────── │
│  Privacy policy                       ↗  │
│ ──────────────────────────────────────── │
│  License                                 │
│  Apache License 2.0                      │
└──────────────────────────────────────────┘
```

States: only one (static). Debug builds show `Version 0.0.0-dev (debug)`.

| Element | Test tag | Behavior |
|---|---|---|
| ⓘ in Home top bar | `home_about` | opens About |
| Version text | `about_version` | `Version <versionName>` from BuildConfig |
| Source code row | `about_source` | opens repository URL in browser (ACTION_VIEW) |
| Privacy row | `about_privacy` | opens privacy policy URL in browser |
| ← | — | back to Home |

If no browser is installed, the row shows the snackbar "No app to open links" (R7).
