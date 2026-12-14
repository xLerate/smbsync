# Feature Specification: Play Store Launch Preparation

**Feature Branch**: `003-play-store-launch`

**Created**: 2026-12-14

**Status**: Draft

## Clarifications

### Session 2026-12-14

- Q: Which license? → A: Apache 2.0.
- Q: Which app name? → A: "Simple SMB Sync" (package ID `io.github.xlerate.simplesmbsync`). Rejected: "PhotoSync" (an existing app with over 1M installs) and "PhoToSamba" (risk with the Samba trademark).
- Q: Should changes reach `main` only through pull requests, including the owner's? → A: Yes: a pull request with a green check is required; no review is required, and the owner may merge their own pull requests.
- Q: How are the icon and feature graphic created? → A: An AI image generator produces drafts; the maintainer picks one; it is then redrawn as vector artwork (including the monochrome layer).
- Q: Must the device tests pass automatically before every release? → A: Yes, as an automatic release gate; the release target time becomes 60 minutes.
- Q: Does a Google Play developer account exist? → A: Yes, a personal account.

**Input**: User description: "prepare for app store launch: which means push it to github, create main branch, create ci, create version and release including push to play store test track, find a nice name and app icon, review ui"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Code on GitHub with a main branch and automatic checks (Priority: P1)

As the developer, I want the finished work (features 001 and 002) on GitHub on a `main` branch, with every push and pull request checked automatically, so that broken code cannot reach a release unnoticed.

**Why this priority**: Everything else (releases, store uploads) builds on a clean, checked main branch.

**Independent Test**: Open a pull request against `main` with a deliberately failing unit test; the check fails and the pull request shows it. Fix the test; the check passes.

**Acceptance Scenarios**:

1. **Given** the feature branches exist only locally or as side branches, **When** the work is published, **Then** `main` on GitHub contains 001 and 002, is the default branch, and the old `master` and `001-local-to-smb-copy` defaults no longer confuse visitors.
2. **Given** a push or pull request to `main`, **When** the check runs, **Then** it runs formatting check, lint and all unit tests and reports pass or fail on the commit/pull request.
3. **Given** a failing check, **When** someone tries to merge into `main`, **Then** merging is blocked until the check passes.
4. **Given** the public repository, **When** a visitor opens it, **Then** it contains no build logs, local machine settings, signing keys, passwords or personal working notes, and shows a license and a README that describes the app under its new name.

---

### User Story 2 - Versioned, reproducible releases (Priority: P1)

As the developer, I want to create a release by setting a version, so that a signed app build and a GitHub release with notes are produced without manual build steps.

**Why this priority**: The store upload (US3) needs signed, versioned builds; a manual process is error-prone.

**Independent Test**: Create version `0.9.0` on `main`; within the time in SC-002 a GitHub release `v0.9.0` exists with the signed app files and release notes, and the app's "About"/system info shows version 0.9.0.

**Acceptance Scenarios**:

1. **Given** a green `main` and passing device tests, **When** the developer creates a version tag `vX.Y.Z`, **Then** a release build signed with the upload key is produced, its version name is `X.Y.Z` and its version number is higher than every earlier release.
2. **Given** the release build, **When** the release finishes, **Then** a GitHub release `vX.Y.Z` exists with the store bundle and an installable app file attached, and release notes listing the changes since the previous version.
3. **Given** a tag whose commit fails the checks, **When** the release runs, **Then** no release and no store upload are created, and the failure is visible.
4. **Given** the signing key, **When** anyone reads the repository or the build logs, **Then** the key and its passwords are not visible.

---

### User Story 3 - Testers install the app from the Play Store test track (Priority: P1)

As the developer, I want each release uploaded to a Google Play test track automatically, so that testers (including myself) install and update the app from the Play Store.

**Why this priority**: This is the actual launch step requested; it validates store compliance before a public release.

**Independent Test**: After a release, a tester on the test track sees the new version in the Play Store on their phone and can install or update it.

**Acceptance Scenarios**:

1. **Given** a successful release `vX.Y.Z`, **When** the release finishes, **Then** the same signed bundle is on the Play test track with the release notes, without opening the Play Console.
2. **Given** the Play listing, **When** a tester opens it, **Then** it shows the app name, icon, short and full description, at least 4 phone screenshots, a feature graphic and a privacy policy link.
3. **Given** Play's policy forms (data safety, content rating, target audience, foreground service use, permissions), **When** the first release is submitted, **Then** all forms are completed truthfully and the release is accepted without policy rejection.
4. **Given** the Play upload fails (for example expired access), **When** the release runs, **Then** the GitHub release still exists, the failure is reported, and the upload can be retried for the same version without creating a new version.

---

### User Story 4 - A memorable name and a recognizable icon (Priority: P2)

As a user, I want the app to have a clear name and an icon that shows what it does, so that I find it in the store and on my home screen.

**Why this priority**: Needed for the store listing, but the pipeline (US1–US3) can be built with the current name first.

**Independent Test**: Install the app; the launcher, the app info screen, the notification and the store listing all show the same new name and icon; the icon stays recognizable as a small notification icon and in the themed (monochrome) launcher style.

**Acceptance Scenarios**:

1. **Given** the chosen name, **When** the app is installed, **Then** the launcher label, the title on the home screen, notifications, the README and the store listing all use it.
2. **Given** the new icon, **When** shown on launchers with circle, squircle and themed-icon styles, **Then** it is not cut off and stays legible.
3. **Given** the chosen name, **When** searched in the Play Store and on the web before the launch, **Then** no existing app with the same or a confusingly similar name in the same category is found and no obvious trademark conflict exists.

---

### User Story 5 - UI review before launch (Priority: P2)

As the developer, I want all screens reviewed against the app's interaction rules and basic quality bars before the first store release, so that testers see a consistent, accessible app.

**Why this priority**: Store testers' first impression; issues found here are cheaper to fix now.

**Independent Test**: The review report lists every screen with its findings and severity; all high-severity findings are fixed or explicitly accepted, and the screenshots for the store are taken after the fixes.

**Acceptance Scenarios**:

1. **Given** every screen and dialog of the app, **When** reviewed, **Then** each is checked against the interaction rules R1–R7 (002 ui-contracts), touch target size, text contrast, screen-reader labels, large font size, dark theme, a small phone and a tablet/landscape layout.
2. **Given** findings that change the UI, **When** they are fixed, **Then** they are first shown as text wireframes and approved, as the constitution requires.
3. **Given** the review, **When** finished, **Then** a findings list with severity (high/medium/low) and decision (fix now / later / accept) is stored with this feature.

### Edge Cases

- A new version tag whose version is equal to or lower than the last release: the release stops with a clear message; nothing is uploaded. Re-running the same tag (FR-016) is allowed.
- Pull requests from forks: checks run, but no signing key or store access is available to them.
- The upload key is lost: Play app signing lets the developer request a new upload key; the repository documents how.
- Google Play requires new personal developer accounts to run a closed test with a minimum number of testers for a minimum period before production; this feature stops at the test track and documents that requirement.
- The chosen app name is changed after the first store upload: the store name can change, but the app's package identifier cannot; the identifier is therefore decided together with the name, before the first upload.
- A build from a commit that is not on `main` (for example a local experiment): it is never published.
- Third-party code or assets in the repository (for example the SMBSync2 reference copy) whose license does not allow redistribution under the chosen license: they are removed from the published history or kept out of the repository.

## Requirements *(mandatory)*

### Functional Requirements

**Repository and checks**

- **FR-001**: The completed work of 001 and 002 MUST be merged into a branch `main`, which MUST be the default branch on GitHub.
- **FR-002**: Every push and pull request to `main` MUST run the formatting check, lint and all unit tests and report the result on the commit or pull request.
- **FR-003**: Changes MUST reach `main` only through pull requests whose checks (FR-002) pass; direct pushes, force pushes and deleting `main` are blocked. No review is required; the owner may merge their own pull requests.
- **FR-004**: The published repository MUST NOT contain build logs, local machine settings, working notes, signing keys, passwords or access tokens; secrets needed by releases MUST be stored as repository secrets.
- **FR-005**: The repository MUST contain the Apache 2.0 license file and a README describing the app under its final name, how to build it, and how to make a release.
- **FR-006**: Instrumented tests (emulator and test SMB server) MUST run automatically for every release; if they fail, nothing is published (FR-010).

**Versions and releases**

- **FR-007**: Versions MUST follow `MAJOR.MINOR.PATCH`; a release MUST be started by creating the tag `vMAJOR.MINOR.PATCH` on a commit of `main`.
- **FR-008**: Each release MUST get a version number strictly higher than all earlier releases, derived without manual editing.
- **FR-009**: A release MUST produce a store bundle and an installable app file, both signed with the upload key, and attach them to a GitHub release with release notes generated from the changes since the previous version.
- **FR-010**: A release MUST stop without publishing anything if its commit fails the checks of FR-002 or the instrumented tests (FR-006), or its version is not higher than the last release.
- **FR-011**: The app MUST show its version (for example in an About entry) so testers can report which version they use.

**Play Store**

- **FR-012**: Each successful release MUST upload the same signed bundle with its release notes to the Play test track **internal testing**. Exception: the very first build is uploaded manually in the Play Console, because the Play upload interface cannot create an app (quickstart Q4).
- **FR-013**: The Play listing MUST contain the app name, short description (≤ 80 characters), full description, icon, feature graphic, at least 4 phone screenshots and a privacy policy link.
- **FR-014**: A privacy policy MUST be published at a stable public address and state that the app collects and shares no personal data, stores server credentials only encrypted on the device, and talks only to the servers the user configures.
- **FR-015**: The Play declarations (data safety, content rating, target audience, ads: none, foreground service type "data sync" with its justification, permissions) MUST be completed and recorded in this feature's documentation so they can be repeated.
- **FR-016**: Uploading a release to Play MUST be retryable for the same version without creating a new version.
- **FR-017**: Play app signing MUST be used, so that the key on the developer side is only an upload key.

**Name and icon**

- **FR-018**: The app MUST get a new name, chosen from candidates checked against the Play Store and the web for conflicts (US4 scenario 3). The name is **Simple SMB Sync** (exact spelling with spaces); the package ID is `io.github.xlerate.simplesmbsync`. The store listing must stand apart from the similar apps "SimpleSync" and "SMBSync2".
- **FR-019**: The package identifier MUST be decided together with the name, before the first Play upload, and MUST NOT change afterwards.
- **FR-020**: Icon and feature graphic drafts are produced with an AI image generator; the maintainer picks one, which is then redrawn as vector artwork owned by the developer. The app MUST have a new adaptive launcher icon (foreground, background, monochrome layer), a matching notification icon, a 512×512 store icon and a 1024×500 feature graphic, all in one visual style.
- **FR-021**: The new name and icon MUST be used everywhere: launcher, in-app title, notifications, README, store listing.

**UI review**

- **FR-022**: Every screen and dialog MUST be reviewed against R1–R7, minimum touch target size (48 dp), text contrast (WCAG AA), screen-reader labels, 200 % font size, dark theme, a small phone (360 dp width) and landscape/tablet.
- **FR-023**: Review findings MUST be recorded with severity and decision; all high-severity findings MUST be fixed or explicitly accepted before the first store upload.
- **FR-024**: UI changes from the review MUST be approved as text wireframes before implementation (constitution).
- **FR-025**: Store screenshots MUST be taken from the reviewed and fixed app.

### Key Entities

- **Release**: version name `X.Y.Z`, version number, tag, signed bundle and app file, release notes, Play track and upload status.
- **Store listing**: name, short and full description, icon, feature graphic, screenshots, privacy policy address, declarations.
- **Review finding**: screen, rule or quality bar violated, severity, decision, link to the fix.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A push to `main` shows its check result within 15 minutes.
- **SC-002**: From creating a version tag to the build being available on the Play test track takes under 60 minutes (including device tests) and no manual step besides creating the tag.
- **SC-003**: A scan of the public repository and its history finds 0 secrets (keys, passwords, tokens).
- **SC-004**: The first release is accepted by Google Play for internal testing without a policy rejection.
- **SC-005**: A tester who is not the developer can install the app from the Play Store test track and complete a first copy to an SMB share without help.
- **SC-006**: The UI review covers 100 % of screens and dialogs; 0 high-severity findings remain open at the first upload.
- **SC-007**: In a quick test with 3 people, all 3 describe what the app does correctly from its name and icon alone or with the short description.

## Assumptions

- The developer has a personal Google Play developer account; creating the app entry in the Play Console is part of this feature, account registration is not.
- If the personal account was created after 13 November 2023, Google requires a closed test (currently 12 testers for 14 days) before production; production release is out of scope for this feature.
- "Test track" means Play's internal testing track (up to 100 testers, available within minutes, no review delay).
- CI runs on GitHub's hosted runners; the developer's machine is not needed for checks or releases.
- The app stays English-only at launch; a German translation is a later feature.
- The license is Apache 2.0; all bundled libraries must be compatible with it.
- The SMBSync2 copy used as reference is not part of the published app or repository.
- The first published version is `0.9.0` (pre-1.0 while on the test track); 1.0.0 is reserved for the production launch.
- The privacy policy is hosted from the repository (for example GitHub Pages), so no own web server is needed.
- Icon and graphics are created for this app (AI-generated drafts, redrawn as vectors) and owned by the developer; no stock assets with unclear licenses. The generator's terms must allow commercial use of its output.
