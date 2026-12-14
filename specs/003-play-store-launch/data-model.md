# Data Model: Play Store Launch Preparation

No app data changes. The entities below are release and documentation artifacts.

## Release

| Field | Source | Rule |
|---|---|---|
| tag | git tag `vMAJOR.MINOR.PATCH` | regex `^v(0|[1-9]\d*)\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})$`; commit reachable from `main` |
| versionName | tag without `v` | e.g. `0.9.0` |
| versionCode | `MAJOR*1_000_000 + MINOR*1_000 + PATCH` | > versionCode of highest existing tag |
| bundle / apk | release build | signed with upload key |
| githubRelease | `gh release create` | notes generated since previous tag |
| playStatus | upload job | `pending` → `uploaded` / `failed` (retry re-runs job; same versionCode) |

State: `tagged → checked → built → published (GitHub) → uploaded (Play)`; any failure before
`published` stops everything; a Play failure leaves `published` and is retryable.

## Store listing

| Field | Rule |
|---|---|
| title | "Simple SMB Sync" (≤ 30 chars) |
| shortDescription | ≤ 80 chars |
| fullDescription | ≤ 4000 chars |
| icon | 512×512 PNG, 32-bit |
| featureGraphic | 1024×500 PNG/JPG, no alpha |
| phoneScreenshots | 4–8, 16:9 or 9:16, from reviewed build |
| privacyPolicyUrl | public, non-PDF |
| declarations | see `contracts/store-listing.md` |

## Review finding

| Field | Rule |
|---|---|
| id | `F-NN` |
| screen | screen or dialog name |
| check | R1–R7, touch target, contrast, label, font 200 %, dark, small phone, landscape/tablet |
| severity | high / medium / low |
| decision | fix now / later / accept (with reason) |
| fix | commit or task reference |

High = blocks a task, unreadable, or inaccessible to TalkBack; must be `fix now` or `accept`.
