---
description: "Task list for 003 Play Store launch preparation"
---

# Tasks: Play Store Launch Preparation

**Input**: Design documents from `specs/003-play-store-launch/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/, quickstart.md

**Tests**: Required by the constitution (Principle VI, test-first). Test tasks come before their implementation and must be seen failing first. Workflow YAML is validated by running it (quickstart scenarios).

**Organization**: Tasks are grouped by user story. Paths are relative to the repository root `/home/ronald/privat/smbsync`.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependencies)
- **[Story]**: US1–US5 from spec.md
- **🧑 Maintainer**: needs the maintainer (GitHub/Play Console access, approval, or secrets); the agent prepares and waits

---

## Phase 1: Setup (repository hygiene)

**Purpose**: Make the repository safe to publish (FR-004, FR-005, research R2, R14)

- [X] T001 Remove the tracked `SMBSync2` gitlink (`git rm --cached SMBSync2`) and commit; confirm `git ls-files -s | grep 160000` is empty
- [X] T002 Extend `.gitignore` with `IMPLEMENTATION_*.md`, `SESSION_SUMMARY.md`, `create_icons.sh`, `docs/`, `distribution/whatsnew/` (`*.jks` and `.env*` are already ignored; `branding/drafts/` stays tracked for provenance); verify `git status --short` lists none of the working notes
- [X] T003 [P] Add Apache 2.0 `LICENSE` file (full text, copyright "2025–2026 xLerate") at repository root
- [X] T004 [P] Add `.gitleaks.toml` at repository root that extends the default rules and allowlists only the Samba test fixture credentials in `testing/samba/` and `app/src/sharedTest/` (comment: test container, not a real secret)
- [X] T005 Run `gitleaks detect --source . --log-opts="--all" --config .gitleaks.toml` over the full history; record the result (0 findings expected) in `specs/003-play-store-launch/checklists/release-readiness.md` (new file, section "Secret scan"); if a real secret is found, stop and report to the maintainer
- [X] T006 [P] Add `PRIVACY.md` at repository root per FR-014: app "Simple SMB Sync" collects and shares no personal data; no analytics, ads or accounts; SMB passwords are stored only on the device, encrypted with Android Keystore; the app talks only to servers the user configures (and local network discovery); contact = GitHub issues; effective date 2026-12-14

**Checkpoint**: Working tree contains only publishable files; history scan clean.

---

## Phase 2: Foundational (identity and build parameters)

**Purpose**: Decisions that must be in place before any release or upload (FR-019, research R5, R6, R8)

**⚠️ CRITICAL**: The applicationId must be final before the first Play upload (US3).

- [X] T007 Write failing test `app/src/test/kotlin/com/modernsmbsync/BuildIdentityTest.kt` asserting `BuildConfig.APPLICATION_ID` starts with `io.github.xlerate.simplesmbsync` and the string `R.string.app_name` equals "Simple SMB Sync" (Robolectric)
- [X] T008 In `app/build.gradle.kts` set `applicationId = "io.github.xlerate.simplesmbsync"` (keep `namespace = "com.modernsmbsync"`); read `versionName` from Gradle property `versionName` (default `"0.0.0-dev"`) and `versionCode` from `versionCode` (default `1`) via `providers.gradleProperty`
- [X] T009 In `app/build.gradle.kts` add `signingConfigs { create("release") }` that is filled only if env vars `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` are all present (via `providers.environmentVariable`), and use it in `buildTypes.release`; without them release builds stay unsigned; never print the values
- [X] T010 Rename the app: `app_name` → "Simple SMB Sync" in `app/src/main/res/values/strings.xml`; theme style `Theme.ModernSMBSync` → `Theme.SimpleSmbSync` in `app/src/main/res/values/themes.xml` (and `values-night` if present) and `app/src/main/AndroidManifest.xml`; grep `app/src` and `testdocprovider/` for remaining user-visible "Modern SMB Sync" and replace (notification channel names, test expectations); make T007 pass
- [X] T011 Update instrumented-test references to the old application ID (e.g. `adb`/`InstrumentationRegistry` package assertions, `testdocprovider` authorities that embed it) under `app/src/androidTest/` and `testdocprovider/`; run `./gradlew -q --no-daemon -Dorg.gradle.jvmargs=-Xmx3g spotlessApply` then `spotlessCheck lintDebug testDebugUnitTest` → green

**Checkpoint**: App builds as `io.github.xlerate.simplesmbsync` named "Simple SMB Sync"; version comes from properties.

---

## Phase 3: User Story 1 — Code on GitHub with main and checks (Priority: P1) 🎯 MVP

**Goal**: `main` is the default branch, protected, with an automatic check on every push/PR (FR-001–FR-005).

**Independent Test**: quickstart Q1 and Q2 (a failing test in a PR blocks the merge).

- [X] T012 [US1] Create `.github/workflows/ci.yml` per `contracts/ci-workflows.md` (ci.yml table): triggers `push`/`pull_request` on `main` and `workflow_call`; job id `check`; `ubuntu-latest`, `timeout-minutes: 30`; actions pinned by commit SHA (`actions/checkout`, `actions/setup-java` with `distribution: temurin` and `java-version: |\n 17\n 21`, `gradle/actions/setup-gradle` with `cache-read-only` on PRs); run `./gradlew spotlessCheck lintDebug testDebugUnitTest sambaTest koverVerify --no-daemon`; upload `app/build/reports/**` and `app/build/test-results/**` on failure; `permissions: contents: read`; concurrency group `ci-${{ github.ref }}` with cancel-in-progress for PRs
- [X] T013 [US1] Update `README.md`: title "Simple SMB Sync", one-paragraph description, CI badge for `ci.yml`, build instructions (JDK 17 + 21, `./gradlew assembleDebug`), test instructions (unit, Samba, device), link to `RELEASING.md`, `PRIVACY.md`, `LICENSE`; remove references to the old name
- [X] T014 [US1] Commit Phase 1–2 and T012–T013 on `003-play-store-launch`; create local `main` from `002-usability-enhancements` (`git branch main 002-usability-enhancements`); push `main` to `origin`
- [X] T015 [US1] 🧑 Set `main` as default branch: `gh repo edit xLerate/smbsync --default-branch main`; delete remote `001-local-to-smb-copy` (`git push origin --delete 001-local-to-smb-copy`) and local `master`
- [X] T016 [US1] 🧑 Enable secret scanning and push protection: `gh api -X PATCH repos/xLerate/smbsync -f "security_and_analysis[secret_scanning][status]=enabled" -f "security_and_analysis[secret_scanning_push_protection][status]=enabled"`
- [X] T017 [US1] Push `003-play-store-launch` and open PR to `main` (`gh pr create --base main`); wait for `check` to pass (SC-001: ≤ 15 min); record duration in `specs/003-play-store-launch/checklists/release-readiness.md`
- [X] T018 [US1] 🧑 Create a repository ruleset on `main` via `gh api repos/xLerate/smbsync/rulesets` (JSON in `.github/rulesets/main.json`, committed): target `~DEFAULT_BRANCH`; rules `deletion`, `non_fast_forward`, `pull_request` (required_approving_review_count 0), `required_status_checks` (context `check`, strict false); no bypass actors
- [X] T019 [US1] Validate quickstart Q2: on a throwaway branch add a failing assertion to an existing unit test, open a PR → `check` red and merge blocked; close the PR and delete the branch; record result in `checklists/release-readiness.md`
- [X] T020 [US1] Merge the 003 PR into `main` (squash off; merge commit) once green; continue further 003 work on new branches with PRs

**Checkpoint**: US1 done — `main` default, protected, CI green.

---

## Phase 4: User Story 2 — Versioned, reproducible releases (Priority: P1)

**Goal**: A `vX.Y.Z` tag yields a signed `.aab`/`.apk` GitHub release, gated by unit and device tests (FR-006–FR-011).

**Independent Test**: quickstart Q3, Q4 step 1, Q6 (first bullet), Q9.

### Tests first

- [X] T021 [P] [US2] Write `.github/scripts/version-from-tag.test.sh` (plain bash, creates a temp git repo with commits on `main` and tags) covering every row of `contracts/versioning.md`: valid tags → `versionName`/`versionCode` (`v0.9.0`→`9000`, `v0.9.1`→`9001`, `v1.0.0`→`1000000`, `v1.2.30`→`1002030`), re-run of the same tag OK, `v0.8.0` after `v0.9.0` → error "not higher", invalid forms `0.9.0`, `v0.9`, `v0.9.0-rc1`, `v01.0.0`, `v1.1000.0` → error "invalid tag", tag not reachable from `main` → error "tag is not on main"; run it and see it fail (script missing)
- [X] T022 [P] [US2] Write `.github/scripts/release-notes.test.sh`: given tags and commits in a temp repo, output contains commit subjects since the previous `v*` tag as `• subject` lines, excludes merge commits, and is ≤ 500 characters (truncated with "…"); first release (no previous tag) lists "First test release"; see it fail
- [X] T023 [P] [US2] Write failing Compose UI test `app/src/test/kotlin/com/modernsmbsync/ui/about/AboutScreenTest.kt` per `contracts/ui-about.md`: shows app name, `about_version` text "Version <BuildConfig.VERSION_NAME>", rows `about_source` and `about_privacy` clickable and calling the injected `openUrl` with `https://github.com/xLerate/smbsync` and `https://github.com/xLerate/smbsync/blob/main/PRIVACY.md`; when `openUrl` reports no browser, snackbar "No app to open links"; ← invokes `onBack`
- [X] T024 [P] [US2] Extend `app/src/test/kotlin/com/modernsmbsync/ui/home/HomeScreenTest.kt`: top bar shows icon with tag `home_about` and content description "About"; click calls `onOpenAbout`; extend `app/src/test/kotlin/com/modernsmbsync/ui/navigation/AppNavHostTest.kt`: `home_about` navigates to the About route and ← returns to Home; see both fail

### Implementation

- [X] T025 [US2] 🧑 Maintainer approves the About wireframe in `contracts/ui-about.md`; record approval (date, changes) in `specs/003-play-store-launch/checklists/ux-approval.md` — blocks T030
- [X] T026 [US2] Implement `.github/scripts/version-from-tag.sh` per `contracts/versioning.md` (regex `^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$`, `versionCode = MAJOR*1000000 + MINOR*1000 + PATCH`, MAJOR ≤ 2099, highest other `v*` tag via `git tag -l 'v*' --sort=-v:refname`, reachability via `git merge-base --is-ancestor <tag> origin/main`); prints `versionName=…` and `versionCode=…`; make T021 pass
- [X] T027 [US2] Implement `.github/scripts/release-notes.sh <tag> <out-dir>` writing `<out-dir>/whatsnew-en-US`; make T022 pass
- [X] T028 [US2] Add `buildConfigField("boolean", "REQUIRE_SAMBA", …)` from Gradle property `requireSamba` (default false) to the debug build type in `app/build.gradle.kts`; write a failing JVM test `app/src/test/kotlin/com/modernsmbsync/integration/SambaAvailabilityTest.kt` for a small helper `app/src/sharedTest/kotlin/com/modernsmbsync/testing/SambaAvailability.kt` (`requireOrSkip(reachable, required)`: not reachable + required → `AssertionError` "Samba required but not reachable"; not reachable + not required → JUnit assumption failure; reachable → no-op); implement it and use it in `app/src/androidTest/kotlin/com/modernsmbsync/smoke/SmbjSmokeTest.kt` and every other device test that calls `assumeTrue` for Samba
- [X] T029 [US2] Create `.github/workflows/instrumented.yml` per `contracts/ci-workflows.md`: triggers `workflow_call` (input `ref`) and `workflow_dispatch` (input `ref`, default `main`); `ubuntu-latest`, timeout 45 min; matrix `api-level: [24, 36]` (fail-fast false, both required); enable KVM (udev rule); JDK 17 + 21; setup-gradle; `docker build -t smbsync-samba testing/samba && docker run -d --name smbsync-samba -p 1445:445 smbsync-samba`; wait up to 60 s until `nc -z localhost 1445` succeeds, else fail; `reactivecircus/android-emulator-runner` (pinned SHA, `api-level: ${{ matrix.api-level }}`, `arch: x86_64`, `target: google_apis`, `disable-animations: true`) running `./gradlew connectedDebugAndroidTest -PsmbTestPort=1445 -PrequireSamba || ./gradlew connectedDebugAndroidTest -PsmbTestPort=1445 -PrequireSamba` (one retry); upload `app/build/reports/androidTests/**` on failure; ensure the emulator reaches the host Samba via `10.0.2.2:1445` (check the test config already uses this)
- [X] T030 [US2] Implement `app/src/main/kotlin/com/modernsmbsync/ui/about/AboutScreen.kt` (stateless; params `versionName`, `openUrl: (String) -> Boolean`, `onBack`), using the shared full-screen scaffold from `ui/components/AppScaffolds.kt` (R1) and snackbar (R7); add strings to `app/src/main/res/values/strings.xml`; add ⓘ action (`Icons.Outlined.Info`) to the Home `TopAppBar` in `ui/home/HomeScreen.kt` with `onOpenAbout`; add route `about` in `ui/navigation/` nav host; `openUrl` uses `ACTION_VIEW` and catches `ActivityNotFoundException`; make T023, T024 pass
- [X] T031 [US2] Create `.github/workflows/release.yml` per `contracts/ci-workflows.md`: trigger `push` tags `v*` and `workflow_dispatch` (input `tag`); `permissions: contents: read` at top, `contents: write` only for `github-release`; jobs `verify` (fetch-depth 0, run `version-from-tag.sh`, outputs), `check` (`uses: ./.github/workflows/ci.yml`), `device-tests` (`uses: ./.github/workflows/instrumented.yml` with the tag ref), `build` (needs all three; decode `UPLOAD_KEYSTORE_BASE64` to `$RUNNER_TEMP/upload.jks`, map secrets to `SIGNING_*` env, `./gradlew bundleRelease assembleRelease -PversionName -PversionCode`, rename outputs to `simple-smb-sync-X.Y.Z.aab/.apk`, upload artifacts incl. `app/build/outputs/mapping/release/mapping.txt`, `rm` keystore with `if: always()`), `github-release` (skip if `gh release view` succeeds; `gh release create "$TAG" --verify-tag --generate-notes` with both files); `play` job is added in US3
- [X] T032 [US2] Write `RELEASING.md` at repository root: creating the upload key (`keytool -genkeypair -v -keystore upload.jks -keyalg RSA -keysize 4096 -validity 10000 -alias upload`), offline backup of keystore and passwords, adding the 4 signing secrets (`gh secret set UPLOAD_KEYSTORE_BASE64 < <(base64 -w0 upload.jks)` …), how to release (`git tag vX.Y.Z origin/main && git push origin vX.Y.Z`), version rules (link `specs/003-play-store-launch/contracts/versioning.md`), re-running a failed job, lost upload key → Play Console "Request upload key reset"
- [ ] T033 [US2] 🧑 Maintainer creates the upload keystore and sets the four secrets (per `RELEASING.md`); agent verifies with `gh secret list` (names only)
- [ ] T034 [US2] Locally build `./gradlew bundleRelease assembleRelease -PversionName=0.9.0 -PversionCode=9000` with `SIGNING_*` env set; verify `apksigner verify --print-certs` shows the upload certificate and `aapt2 dump badging` shows package `io.github.xlerate.simplesmbsync`, versionName `0.9.0`, versionCode `9000`; install the APK on the emulator and smoke-test a copy to the Samba container (R8-minified release)
- [X] T035 [US2] Merge US2 via PR; run `instrumented.yml` manually on `main` → green (quickstart Q9 step 3); validate Q9 steps 1–2 on a throwaway branch; record in `checklists/release-readiness.md`

**Checkpoint**: US2 done except Play upload — tagging produces a signed GitHub release (exercised for real in T041).

---

## Phase 5: User Story 3 — Testers install from the Play test track (Priority: P1)

**Goal**: Releases land on Play internal testing automatically; listing and declarations complete (FR-012–FR-017).

**Independent Test**: quickstart Q4, Q5, Q6.

- [X] T036 [P] [US3] Create `fastlane/metadata/android/en-US/title.txt` ("Simple SMB Sync"), `short_description.txt` (≤ 80 chars, draft in `contracts/store-listing.md`), `full_description.txt` (≤ 4000 chars, content outline in `contracts/store-listing.md`); add a check in `.github/scripts/listing-lengths.test.sh` that enforces title ≤ 30, short ≤ 80, full ≤ 4000 characters and call it from `ci.yml`
- [X] T037 [US3] Add job `play` to `.github/workflows/release.yml`: needs `github-release` and `verify`; `environment: play`; download build artifacts; run `release-notes.sh "$TAG" distribution/whatsnew`; `r0adkll/upload-google-play` (pinned SHA) with `serviceAccountJsonPlainText: ${{ secrets.PLAY_SERVICE_ACCOUNT_JSON }}`, `packageName: io.github.xlerate.simplesmbsync`, `releaseFiles: simple-smb-sync-*.aab`, `track: internal`, `status: completed`, `mappingFile`, `whatsNewDirectory: distribution/whatsnew`; job can be re-run alone (FR-016)
- [X] T038 [US3] Extend `RELEASING.md` with: Play Console app creation, first manual upload (quickstart Q4), opting in to Play App Signing, creating the service account (Play Console → Setup → API access → Google Cloud service account, role "Release manager" for this app only), storing `PLAY_SERVICE_ACCOUNT_JSON` in environment `play` (`gh api -X PUT repos/xLerate/smbsync/environments/play` then `gh secret set PLAY_SERVICE_ACCOUNT_JSON --env play`), adding internal testers, the closed-test requirement for production (12 testers / 14 days, personal accounts created after 2023-11-13)
- [ ] T039 [US3] 🧑 Maintainer creates the Play Console app "Simple SMB Sync" (default language en-US, app, free), the service account and the `play` environment secret; agent verifies `gh secret list --env play`
- [ ] T040 [US3] 🧑 Maintainer fills the Play declarations exactly as recorded in `contracts/store-listing.md` (app access, ads, content rating, target audience, data safety, foreground service `dataSync`, permissions, category Tools); agent records date and any deviations in `contracts/store-listing.md`
- [ ] T041 [US3] Tag `v0.9.0` on `main` and push; watch `release.yml` (`gh run watch`): `verify`, `check`, `device-tests`, `build`, `github-release` green; `play` expected to fail (no build in Play yet) — quickstart Q4
- [ ] T042 [US3] 🧑 Maintainer uploads `simple-smb-sync-0.9.0.aab` from the GitHub release to Internal testing in the Play Console, enables Play App Signing, adds testers, rolls out; confirms a tester can install (SC-005 partly)
- [ ] T043 [US3] After a merged change, tag `v0.9.1`; verify quickstart Q5 end to end in ≤ 60 min (SC-002) and that About shows "Version 0.9.1"; record timings in `checklists/release-readiness.md`
- [ ] T044 [US3] 🧑 A tester other than the maintainer installs the app from internal testing and copies a folder to an SMB share without help (SC-005); record result and any confusion points in `checklists/release-readiness.md`; confusion points become findings in `ui-review.md`
- [ ] T045 [US3] Validate quickstart Q6: `v0.8.0` tag fails in `verify` (then delete the tag locally and remotely); simulate Play failure by temporarily setting an invalid `PLAY_SERVICE_ACCOUNT_JSON`, restore, re-run only `play` → success; fork-PR behavior documented (no secrets on `pull_request`)

**Checkpoint**: Releases reach testers automatically. Listing graphics completed in US4/US5.

---

## Phase 6: User Story 4 — Name and icon (Priority: P2)

**Goal**: New adaptive icon, notification icon, store icon and feature graphic in one style (FR-018–FR-021).

**Independent Test**: quickstart Q7.

- [X] T046 [US4] 🧑 Maintainer confirms the AI image generator to use and that its terms allow commercial use of output; record in `specs/003-play-store-launch/checklists/ux-approval.md`
- [X] T047 [US4] Generate 3–4 icon drafts (flat, two colors, no text; concept: folder or photo with an arrow into a network drive/server) and 2 feature-graphic drafts (1024×500, icon + "Simple SMB Sync" + tagline "Copy your photos to your NAS"); save to `branding/drafts/` with the prompts in `branding/drafts/PROMPTS.md`
- [X] T048 [US4] 🧑 Maintainer picks one icon and one feature-graphic draft (or asks for another round); record choice in `checklists/ux-approval.md`
- [X] T049 [US4] Redraw the chosen icon by hand as SVG in `branding/icon-foreground.svg` (108×108 dp canvas, content inside the 66 dp safe zone), `branding/icon-monochrome.svg` (single color, same silhouette), `branding/icon-background.svg` (solid color from `ui/theme`), and `branding/feature-graphic.svg`; add `branding/render.sh` using `rsvg-convert` to render `fastlane/metadata/android/en-US/images/icon.png` (512×512), `images/featureGraphic.png` (1024×500, no alpha), and legacy `app/src/main/res/mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher.png` + `ic_launcher_round.png` (48/72/96/144/192 px)
- [X] T050 [US4] Convert the SVGs to vector drawables `app/src/main/res/drawable/ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, color `ic_launcher_background` in `values/colors.xml`; add `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` (`<adaptive-icon>` with background, foreground, monochrome); replace `app/src/main/res/drawable/ic_notification.xml` with a 24 dp white silhouette of the new icon (keep `ic_notification_error/warning` consistent in style); delete obsolete `create_icons.sh` if present
- [X] T051 [US4] Verify on the emulator: launcher icon with circle and squircle masks (Pixel launcher + `adb shell cmd overlay` icon shapes), themed icons on (Android 13+), notification icon during a copy, Home title and About match "Simple SMB Sync"; take a screenshot set into `specs/003-play-store-launch/checklists/icon-check/`; `./gradlew lintDebug` (no new icon lint warnings)
- [ ] T052 [US4] SC-007 quick test: show icon + name (and short description) to 3 people; record their one-sentence descriptions in `checklists/release-readiness.md`

**Checkpoint**: Branding complete; store icon and feature graphic ready.

---

## Phase 7: User Story 5 — UI review (Priority: P2)

**Goal**: Every screen and dialog reviewed; high findings fixed or accepted; store screenshots taken after fixes (FR-022–FR-025).

**Independent Test**: quickstart Q8.

- [X] T053 [US5] Create `specs/003-play-store-launch/ui-review.md` with the inventory of all screens and dialogs (Home, local folder picker hand-off, Destination hub, Share editor (smb_config), Server picker, Share picker, Remote folder picker, New folder dialog, Pattern editor, Filter editor, Discard dialog, Confirm copy dialog, Progress incl. Pause/Stop dialog, Summary, Logs, About, notification rationale dialog, notifications) and a findings table with columns from `data-model.md` (id `F-NN`, screen, check, severity high/medium/low, decision fix now/later/accept, fix)
- [X] T054 [US5] Add Compose accessibility checks: in the existing instrumented screen tests under `app/src/androidTest/kotlin/` call `composeRule.enableAccessibilityChecks()` (Compose ui-test ATF integration) in a shared test rule/helper; run `connectedDebugAndroidTest` and add every reported issue as a finding in `ui-review.md`
- [X] T055 [US5] Manual walk-through on emulator configurations (research R12): Pixel 9 Pro light and dark, an API 24 emulator (Home, Destination, About, Progress at least; constitution: minSdk and latest API), a 360 dp-wide phone AVD, font scale 2.0 (`adb shell settings put system font_scale 2.0`), Pixel Tablet landscape, TalkBack on Home and Destination; check R1–R7, 48 dp targets, WCAG AA contrast of theme color pairs (compute from `ui/theme/Color.kt`), labels; record findings with screenshots in `specs/003-play-store-launch/ui-review/`
- [X] T056 [US5] 🧑 Maintainer reviews `ui-review.md` and sets the decision for each finding; for every UI change, text wireframes are added to `ui-review.md` and approved (FR-024); record approval in `checklists/ux-approval.md`
- [X] T057 [US5] For each "fix now" finding: write a failing Compose test first (in the matching `app/src/test/kotlin/.../*ScreenTest.kt`), then fix in `app/src/main/kotlin/...`; reference the commit in `ui-review.md`; one PR for all fixes; CI green
- [X] T058 [US5] Take store screenshots after the fixes from the release build on Pixel 9 Pro, light theme, demo server "nas.local" (Samba container with sample photos): Home (configured), Destination hub, Server picker, Copy progress, Summary, Logs → `fastlane/metadata/android/en-US/images/phoneScreenshots/1.png … 6.png` (9:16); confirm their commit is newer than the last UI fix (FR-025) — done: 1280×2276, SystemUI demo mode; #3 shows the share picker (the emulator server list only shows its own IP); taken after T057 and the status bar fix 9d76edb
- [ ] T059 [US5] 🧑 Maintainer enters the store listing in the Play Console from `fastlane/metadata/android/en-US/` (title, descriptions, icon, feature graphic, screenshots, privacy policy URL `https://github.com/xLerate/smbsync/blob/main/PRIVACY.md`); if Play rejects the URL, enable GitHub Pages and update `PRIVACY.md` link in About, README and listing (research R10)

**Checkpoint**: 0 open high findings (SC-006); listing complete (FR-013).

---

## Phase 8: Polish & cross-cutting

- [ ] T060 Tag the release with listing and fixes (`v0.9.2` or next) and verify the complete quickstart Q1–Q9 once more; tick all items in `checklists/release-readiness.md`
- [ ] T061 [P] Update `specs/003-play-store-launch/quickstart.md` and `RELEASING.md` with anything learned (timings, Play UI wording)
- [ ] T062 [P] Update `.specify/memory/constitution.md` "Technical Context" and title references from "Modern SMBSync" to "Simple SMB Sync" (PATCH version bump, Sync Impact Report), and README links
- [ ] T063 Final run: `./gradlew -q --no-daemon -Dorg.gradle.jvmargs=-Xmx3g spotlessApply` then `spotlessCheck lintDebug testDebugUnitTest sambaTest koverVerify`; all green; mark all tasks [X]

---

## Dependencies & Execution Order

- **Phase 1 → Phase 2 → US1** strictly in order (publishing needs clean files; `main` should contain the new identity).
- **US2** needs US1 (`ci.yml` is reused; tags must be on `main`).
- **US3** needs US2 (release workflow, signing). T041–T045 need T039–T040.
- **US4** can start after Phase 2 (independent of US1–US3), but its assets are needed by T059.
- **US5** can start after Phase 2; T058 needs US4 (new icon visible) and T057; T059 needs T058 and T049.
- **Polish** after all stories.

Story graph: `Setup → Foundational → US1 → US2 → US3`; `Foundational → US4 → US5 (screenshots) → US3 listing (T059)`.

## Parallel Opportunities

- Phase 1: T003, T004, T006 together.
- US2: T021, T022, T023, T024 (tests) together; T026/T027 in parallel with T029.
- US3: T036 in parallel with T037/T038.
- US4 drafts (T047) and US5 inventory/accessibility checks (T053–T055) can run while waiting for maintainer steps in US1–US3.
- Polish: T061, T062.

### Parallel example (US2 tests)

```text
T021 version-from-tag.test.sh
T022 release-notes.test.sh
T023 AboutScreenTest.kt
T024 HomeScreenTest.kt + AppNavHostTest.kt
```

## Implementation Strategy

1. **MVP = Phase 1 + 2 + US1**: code public on a protected `main` with CI.
2. **Release pipeline**: US2, then US3 with the manual first upload — testers get builds.
3. **Polish for listing**: US4 (icon) and US5 (review, screenshots), then complete the listing (T059) and cut the next release.
4. Maintainer steps (🧑) are batched where possible: T015/T016/T018 together; T033/T039 together; T046/T048 together.
