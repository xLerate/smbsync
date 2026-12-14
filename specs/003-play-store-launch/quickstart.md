# Quickstart: validating Play Store launch preparation

References: [ci-workflows](contracts/ci-workflows.md), [versioning](contracts/versioning.md),
[store-listing](contracts/store-listing.md), [ui-about](contracts/ui-about.md), [data-model](data-model.md).

## Prerequisites

- `gh` logged in as the repository owner; `gitleaks` and `rsvg-convert` installed locally.
- Play Console developer account with an app entry "Simple SMB Sync" (package not yet set).
- Upload keystore created and its four secrets plus `PLAY_SERVICE_ACCOUNT_JSON` stored (see `RELEASING.md`).

## Q1 Repository and default branch (US1, FR-001, FR-004, FR-005)

```bash
gh repo view xLerate/smbsync --json defaultBranchRef --jq .defaultBranchRef.name   # → main
git ls-remote --heads origin                                                        # → main (+ open PR branches)
gitleaks detect --source . --log-opts="--all"                                       # → no leaks found
```

Expected: `LICENSE` (Apache 2.0), `README.md` and `PRIVACY.md` show "Simple SMB Sync"; no `*.log`,
`IMPLEMENTATION_*.md`, `local.properties`, `SMBSync2` in `git ls-files`.

## Q2 CI blocks failing changes (US1, FR-002, FR-003, SC-001)

1. Open a PR with a deliberately failing unit test → check `check` turns red within 15 min; merge button disabled.
2. Push a fix → check green → merge allowed.

## Q3 Version derivation (FR-007, FR-008, FR-010)

```bash
.github/scripts/version-from-tag.test.sh    # all cases of contracts/versioning.md pass
```

## Q4 First release, manual first upload (US2, US3)

1. Tag `v0.9.0` on `main` and push → `verify`, `check`, `build`, `github-release` green; GitHub release `v0.9.0` has the signed `.aab` and `.apk`.
2. The `play` job fails because the app has no build in Play yet (expected, one-time).
3. Play Console → Internal testing → create release → upload the `.aab` from the GitHub release; opt in to Play App Signing; add testers.
4. From now on uploads are automatic (Q5).

## Q5 Automated release (US2, US3, SC-002)

```bash
git tag v0.9.1 && git push origin v0.9.1
gh run watch "$(gh run list --workflow release.yml --limit 1 --json databaseId --jq '.[0].databaseId')"
```

Expected within 60 min (device tests included): GitHub release `v0.9.1` with notes and files; Play internal track shows
0.9.1 (9001) with "What's new"; a tester's phone offers the update; About shows "Version 0.9.1".

## Q6 Failure paths (FR-010, FR-016, edge cases)

- Push `v0.8.0` → `verify` fails "not higher than"; no release, no upload. Delete the tag afterwards.
- Revoke the service account temporarily → `play` job fails, GitHub release exists; restore access → re-run only the `play` job → upload succeeds with the same version code.
- PR from a fork → `check` runs, release secrets unavailable.

## Q7 Name and icon (US4, SC-007)

Install the release build: launcher label "Simple SMB Sync"; icon correct with circle, squircle and
themed-icon launcher styles; notification shows the monochrome icon; Home title and About match.

## Q8 UI review (US5, SC-006)

`ui-review.md` lists every screen/dialog with all checks; no open high-severity finding; store
screenshots in `fastlane/metadata/android/en-US/images/phoneScreenshots/` are newer than the last
UI fix commit.

## Q9 Device tests gate the release (FR-006)

1. On a test branch, break one instrumented test and run `instrumented.yml` manually on it → red after one retry.
2. In `release.yml`, `build` needs `device-tests` (`gh workflow view release.yml` / workflow graph), so a tag on such a commit publishes nothing.
3. Run `instrumented.yml` manually on `main` → green.
