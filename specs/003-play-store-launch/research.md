# Research: Play Store Launch Preparation

## R1 Branching and publishing

- **Decision**: Create `main` from the `002-usability-enhancements` tip (it contains 001), push it,
  make it the GitHub default, then delete the remote `001-local-to-smb-copy` branch. 003 work
  reaches `main` via a pull request. Local `master` (template commit only) is deleted.
- **Rationale**: 002 is a fast-forward of 001; no merge commits needed. PRs exercise the new CI.
- **Alternatives**: Rewrite history into one squashed commit (loses useful history); keep `master`
  (confusing, only contains the template).

## R2 Repository hygiene and secret scan

- **Decision**: Remove the tracked `SMBSync2` gitlink (mode 160000, no `.gitmodules`; no SMBSync2
  source is in history). Keep `.specify/`, `.github/skills|agents` (Spec Kit tooling, MIT) and
  `specs/`. Extend `.gitignore` for `IMPLEMENTATION_*.md`, `SESSION_SUMMARY.md`, `create_icons.sh`,
  `docs/` (working notes). Run `gitleaks detect` once over the full history before the first
  push of `main`; enable GitHub secret scanning and push protection (free for public repos).
- **Findings**: Tracked root content is only app, gradle, specs, testing, testdocprovider,
  `.vscode`, Spec Kit files; logs are already ignored by `*.log`. History contained a removed
  `prototype/` (npm package files, no secrets). The Samba test container password is a test
  fixture; it is allowlisted in `.gitleaks.toml` with a comment.
- **Alternatives**: gitleaks GitHub Action on every push (extra job; GitHub push protection
  covers new pushes).

## R3 CI check

- **Decision**: `ci.yml` on `push` and `pull_request` to `main`; one job on `ubuntu-latest`:
  JDK 17 and 21 (Robolectric needs 21 runtime), `gradle/actions/setup-gradle` cache, then
  `spotlessCheck lintDebug testDebugUnitTest sambaTest koverVerify`. Uploads test/lint reports as
  artifacts on failure. A ruleset on `main` requires a PR and this check, blocks direct/force pushes and deletion, requires no review (owner merges own PRs; clarified).
- **Rationale**: Docker is available on hosted Ubuntu runners, so Testcontainers-based
  `sambaTest` runs too. Expected 8–12 min with cache (SC-001).
- **Alternatives**: Split into parallel jobs (more runner start overhead, cache duplication).

## R4 Instrumented tests (FR-006)

- **Decision** (clarified): `instrumented.yml` is a reusable workflow (`workflow_call`) and can
  also be started by hand. `release.yml` calls it as a required job before `build`: a matrix of API 24
  (minSdk) and API 36 (latest) emulators in parallel, as the constitution requires; each (`reactivecircus/android-emulator-runner`, KVM) with the Samba container,
  `connectedDebugAndroidTest -PsmbTestPort=1445 -PrequireSamba`. The job waits up to 60 s for the
  Samba port; with `requireSamba` an unreachable Samba fails the tests instead of skipping them. One automatic retry of the test task to absorb
  emulator flakiness (e.g. "System UI isn't responding"); a second failure stops the release.
- **Rationale**: Maintainer chose a hard gate; SC-002 relaxed to 60 min.
- **Alternatives**: Manual run per checklist (rejected by maintainer); nightly run (does not
  test the release commit itself); Firebase Test Lab (needs GCP billing).

## R5 Versioning (FR-007, FR-008)

- **Decision**: Tag `vMAJOR.MINOR.PATCH` (no suffixes). `versionName = MAJOR.MINOR.PATCH`,
  `versionCode = MAJOR*1_000_000 + MINOR*1_000 + PATCH` (MINOR, PATCH < 1000). Gradle reads
  `-PversionName`/`-PversionCode`; local builds default to `0.0.0-dev`/`1`. The script fails if
  the tag is malformed, not on `main`'s history, or not greater than the highest existing `v*` tag.
- **Rationale**: Derived from the tag only → the same tag always gives the same code, so a
  re-run of the Play upload is idempotent (FR-016). Strictly increasing by construction.
- **Alternatives**: `github.run_number` (not reproducible on re-run); manual edit in Gradle
  (error-prone, violates FR-008).

## R6 Signing (FR-009, FR-017)

- **Decision**: Play App Signing with a separate upload key (RSA 4096, 25+ years), created
  locally with `keytool`. Secrets: `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_KEYSTORE_PASSWORD`,
  `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD`. Gradle `signingConfigs.release` reads them from
  environment variables only if present; otherwise release builds stay unsigned. The keystore is
  decoded to `$RUNNER_TEMP` and deleted at job end. Backup of the keystore offline is documented in
  `RELEASING.md`; loss → upload-key reset via Play Console.
- **Alternatives**: Store keystore in repo encrypted (risk, no benefit).

## R7 Release and Play upload

- **Decision**: `release.yml` on tag push `v*`: (1) verify tag (R5), (2) run the same checks as
  CI, (3) `bundleRelease assembleRelease` with signing, (4) `gh release create vX.Y.Z
  --generate-notes` with `.aab`, `.apk`, (5) `r0adkll/upload-google-play` (track `internal`,
  status `completed`, `whatsNewDirectory`, `mappingFile`). Steps 4 and 5 are separate jobs so
  the Play job can be re-run alone (FR-016). Secret `PLAY_SERVICE_ACCOUNT_JSON`. The workflow
  uses a `play` environment to keep secrets away from other workflows.
- **Constraint**: The Play API cannot create an app; the **first bundle must be uploaded manually**
  in the Play Console (documented in `RELEASING.md`, quickstart Q4).
- **Release notes**: GitHub release uses generated notes; Play `whatsnew-en-US` is built by
  `release-notes.sh` from commit subjects since the previous tag, truncated to 500 characters.
- **Alternatives**: Gradle Play Publisher plugin (adds a build dependency, also manages
  listings — not needed now); fastlane supply (Ruby toolchain).
- **Action licenses**: actions/* MIT; gradle/actions MIT; r0adkll/upload-google-play MIT;
  reactivecircus/android-emulator-runner Apache 2.0. Pinned by commit SHA.

## R8 Name and package ID (FR-018, FR-019)

- **Decision**: Display name "Simple SMB Sync"; `applicationId = io.github.xlerate.simplesmbsync`;
  Kotlin namespace `com.modernsmbsync` unchanged. Theme style renamed to `Theme.SimpleSmbSync`.
- **Rationale**: `io.github.<user>` is a domain the developer controls (GitHub Pages);
  changing only applicationId avoids a large package refactor. Play only sees applicationId.
- **Impact**: Installed debug builds with the old ID become a separate app; acceptable pre-release.

## R9 Icon and graphics (FR-020)

- **Decision** (clarified): Generate 3–4 raster drafts with an AI image generator (concept: a
  folder or photo whose arrow points into a network drive/server; flat, two colors, no text).
  The maintainer picks one. The chosen draft is redrawn by hand as SVG in `branding/` (foreground,
  monochrome, background color) and converted to Android vector drawables. Legacy PNG mipmaps
  (API 24–25), the 512×512 store icon and the 1024×500 feature graphic are rendered from the SVGs
  with `rsvg-convert` via `branding/render.sh`. Drafts are kept in `branding/drafts/` for
  provenance; the generator's terms must allow commercial use of the output.
- **Rationale**: Fast exploration of looks via AI; the vector redraw gives a clean monochrome
  layer, small-size legibility and clear ownership of the final artwork.
- **Alternatives**: Pure hand-made SVG concepts (slower to explore); using the AI raster directly
  (no clean monochrome layer, blurry at small sizes).

## R10 Privacy policy (FR-014)

- **Decision**: `PRIVACY.md` on `main`, linked as
  `https://github.com/xLerate/smbsync/blob/main/PRIVACY.md`. If Play rejects the URL, enable
  GitHub Pages for the repository and use `https://xlerate.github.io/smbsync/privacy`.
- **Rationale**: Public, stable, versioned, no hosting setup. Play requires a public, non-PDF URL.

## R11 Store listing and declarations (FR-013, FR-015)

- **Account** (clarified): personal Play developer account exists. If it was created after
  2023-11-13, production needs a closed test with 12 testers for 14 days (out of scope).

- **Decision**: Texts and images live in `fastlane/metadata/android/en-US/` and are entered once
  by hand in the Play Console; declarations are recorded in `contracts/store-listing.md`.
  Key answers: no data collected or shared; ads: no; target audience 18+ (utility, avoids
  Families policy); content rating questionnaire "Utility", all answers no; foreground service
  `dataSync` — user-started copy of files to the user's own server, needs to continue while the
  screen is off; permissions: POST_NOTIFICATIONS (progress), CHANGE_WIFI_MULTICAST_STATE
  (server discovery), INTERNET/ACCESS_NETWORK_STATE.
- **Note**: Since API 35 Play asks for a video of foreground-service use for some types; for
  `dataSync` a short description suffices today; record a screen video anyway in case it is asked.

## R12 UI review method (FR-022–FR-025)

- **Decision**: Walk every screen/dialog on emulator configurations: Pixel 9 Pro (light, dark),
  small phone 360 dp, font scale 2.0, landscape tablet (Pixel Tablet). Check R1–R7, 48 dp
  targets (`Modifier.minimumInteractiveComponentSize` / layout inspector), WCAG AA contrast of
  theme colors, TalkBack labels. Additionally enable Compose accessibility checks
  (`enableAccessibilityChecks()`) in the existing instrumented screen tests to catch missing
  labels and small targets automatically. Findings go to `ui-review.md`.
- **Alternatives**: Accessibility Scanner app only (manual, not repeatable).

## R13 About entry (FR-011)

- **Decision**: An ⓘ icon in the Home top bar opens a full **About screen** with ← (R1): app
  name, version, license, links to source code and privacy policy (open in the browser).
  Wireframe in `contracts/ui-about.md` requires approval.
- **Rationale**: R2 allows dialogs only for confirmations, warnings and single text input; an
  info dialog would be a new pattern.
- **Alternatives**: About dialog (violates R2); version text in the Home footer (clutters the
  main screen).

## R14 License compatibility

- **Decision**: Apache 2.0. Dependencies: AndroidX/Compose/Kotlin (Apache 2.0), smbj (Apache 2.0),
  Bouncy Castle (MIT-style), mbassador/asn-one via smbj (MIT/Apache) — all compatible. Add
  `NOTICE` only if a dependency requires it (none do).
