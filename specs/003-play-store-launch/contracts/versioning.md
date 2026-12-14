# Contract: versioning (`version-from-tag.sh`)

Usage: `version-from-tag.sh <tag>` → prints `versionName=…` and `versionCode=…` (GitHub output format), exit 0; otherwise prints an error to stderr and exits 1.

| Input | Existing tags | Result |
|---|---|---|
| `v0.9.0` | none | `versionName=0.9.0`, `versionCode=9000` |
| `v0.9.1` | `v0.9.0` | `0.9.1`, `9001` |
| `v1.0.0` | `v0.9.1` | `1.0.0`, `1000000` |
| `v1.2.30` | `v1.0.0` | `1.2.30`, `1002030` |
| `v0.9.0` | `v0.9.0` (re-run of the same tag) | `0.9.0`, `9000` |
| `v0.8.0` | `v0.9.0` | error "v0.8.0 is not higher than v0.9.0" |
| `0.9.0`, `v0.9`, `v0.9.0-rc1`, `v01.0.0`, `v1.1000.0` | — | error "invalid tag" |
| `v1.0.0` on a commit not reachable from `origin/main` | — | error "tag is not on main" |

Rules: `versionCode = MAJOR*1_000_000 + MINOR*1_000 + PATCH`; MINOR and PATCH 0–999; MAJOR ≤ 2099 (Play max 2 100 000 000). The comparison uses the highest existing `v*` tag other than the input.
