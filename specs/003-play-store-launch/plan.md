# Implementation Plan: Play Store Launch Preparation

**Branch**: `003-play-store-launch` | **Date**: 2026-12-14 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/003-play-store-launch/spec.md`

## Summary

Publish the finished 001/002 work as `main` on GitHub with a CI check (Spotless, lint, unit and
Samba tests) required for merging. Releases start from a `vX.Y.Z` tag: a GitHub Actions workflow
derives the version from the tag, runs the unit and device tests, builds a bundle and APK signed with the upload key, creates a
GitHub release, and uploads the bundle to the Play **internal testing** track. The app is renamed
to **Simple SMB Sync** (applicationId `io.github.xlerate.simplesmbsync`) and gets a new adaptive
icon. An About screen shows the version. Every screen is reviewed against R1–R7 and the
accessibility bars before the store screenshots are taken.

## Technical Context

**Language/Version**: Kotlin 2.4 (app), YAML (GitHub Actions), Bash (helper scripts)

**Primary Dependencies**: Existing app stack unchanged. CI: `actions/checkout`,
`actions/setup-java` (JDK 17 + 21), `gradle/actions/setup-gradle`, `r0adkll/upload-google-play`.
No new app libraries.

**Storage**: Signing keystore and Play service-account key only as GitHub repository secrets.

**Testing**: Existing JUnit/Robolectric/Compose tests; Compose UI tests for the About screen;
local checks for workflow helper scripts (version derivation); dry runs of the release workflow.

**Target Platform**: Android minSdk 24, targetSdk 36; GitHub-hosted `ubuntu-latest` runners.

**Project Type**: Mobile app plus CI/CD and store assets

**Performance Goals**: CI check ≤ 15 min (SC-001); tag → Play internal track ≤ 60 min incl. device tests (SC-002)

**Constraints**: No secrets in the repository or logs; fork PRs get no secrets; applicationId
fixed after the first upload; the first Play upload must be manual (Play API limitation).

**Scale/Scope**: 1 app module + test helper module; 2 workflows; ~10 screens to review; 1 new
screen (About).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle | Status | Notes |
|---|---|---|
| I. Data integrity | ✅ | No change to copy logic. The applicationId change makes it a new app; test installs of the old ID are not migrated (pre-release, accepted). |
| II. Protocol robustness | ✅ | No SMB change. CI runs the Samba integration tests. |
| III. Modern Android | ✅ | Kotlin only; adaptive icon in XML resources (allowed); targetSdk meets Play requirement; secrets read from env, never hardcoded. |
| IV. Observability | ✅ | Version visible in About (FR-011); CI/release logs visible on GitHub. |
| V. MVP-first | ✅ | Internal track only; listing entered once by hand; no store automation beyond the bundle. SMBSync2 gitlink removed. |
| VI. Test-first | ✅ | About screen: Compose UI test first. Version derivation script: test first. UI-review fixes: test first per finding. |
| UX prototype (workflow step 4) | ⚠️ gate | About screen wireframe in `contracts/ui-about.md` and any UI-review fixes MUST be approved before UI tasks. AI icon drafts are approved by the maintainer before the vector redraw. |
| UI consistency (R1–R7) | ✅ | About is a full screen with ← (R1); R2 forbids info dialogs. Review checks all screens. |
| Third-party libraries | ✅ | No new app libraries. CI actions are listed in research.md with licenses. |

**Post-design re-check**: ✅ unchanged; the only open gate is the wireframe/icon approval, which is a task, not a violation.

## Project Structure

### Documentation (this feature)

```text
specs/003-play-store-launch/
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   ├── ci-workflows.md      # triggers, jobs, secrets, outputs
│   ├── versioning.md        # tag → versionName/versionCode rules
│   ├── store-listing.md     # listing texts, assets, Play declarations
│   └── ui-about.md          # About screen wireframe (needs approval)
├── ui-review.md             # findings (created during implementation)
├── checklists/
└── tasks.md                 # /speckit-tasks
```

### Source Code (repository root)

```text
.github/
├── workflows/
│   ├── ci.yml               # push/PR to main: spotless, lint, unit, samba tests
│   ├── release.yml          # tag v*: checks, device tests, signed build, GitHub release, Play upload
│   └── instrumented.yml     # reusable + manual: emulator + Samba device tests
└── scripts/
    ├── version-from-tag.sh  # vX.Y.Z → versionName/versionCode, monotonic check
    ├── version-from-tag.test.sh
    └── release-notes.sh     # commit subjects since last tag → whatsnew (≤ 500 chars)

app/
├── build.gradle.kts         # applicationId, version from Gradle properties, release signing from env
└── src/main/
    ├── res/mipmap-anydpi-v26/ic_launcher.xml (+ _round)   # adaptive icon
    ├── res/drawable/ic_launcher_foreground.xml, ic_launcher_monochrome.xml, ic_notification.xml
    ├── res/mipmap-*/        # legacy PNGs for API 24–25
    ├── res/values/strings.xml  # app_name "Simple SMB Sync", About strings
    └── kotlin/com/modernsmbsync/ui/about/AboutScreen.kt (+ Home top-bar entry, nav route)

branding/                    # SVG sources: icon, feature graphic; render script
fastlane/metadata/android/en-US/   # title, short/full description, images/ (icon, featureGraphic, phoneScreenshots)
distribution/whatsnew/       # generated in CI, not committed
LICENSE                      # Apache 2.0
PRIVACY.md                   # privacy policy (linked from listing and About)
RELEASING.md                 # release + key handling + first manual upload + local instrumented run
README.md                    # new name, build, release link
```

**Structure Decision**: Single Android app module as today. The Kotlin package/namespace
`com.modernsmbsync` stays (internal only); only the `applicationId` changes. CI lives in
`.github/`, store assets in `fastlane/metadata` (standard layout, also usable by F-Droid later).

## Complexity Tracking

No violations.
