# Contract: CI and release workflows

## ci.yml — check

| Item | Value |
|---|---|
| Triggers | `push` to `main`; `pull_request` to `main` (incl. forks; no secrets) |
| Runner | `ubuntu-latest`, timeout 30 min |
| Steps | checkout → JDK 17 + 21 → setup-gradle (cache read-only on PRs) → `./gradlew spotlessCheck lintDebug testDebugUnitTest sambaTest koverVerify` |
| Artifacts on failure | `app/build/reports/**`, `app/build/test-results/**` |
| Check name | `check` — required status for `main` (ruleset: PR required, 0 approvals, check required, no direct/force push, no deletion) |
| Concurrency | `ci-${{ github.ref }}`, cancel in progress for PRs |

## release.yml — release

| Item | Value |
|---|---|
| Trigger | `push` of tags `v*`; `workflow_dispatch` with input `tag` (re-run for an existing tag) |
| Permissions | `contents: write` (release); nothing else |
| Job `verify` | `.github/scripts/version-from-tag.sh "$TAG"` → outputs `versionName`, `versionCode`; fails if malformed, not on `main`, or not greater than the previous `v*` tag (re-run for the same tag allowed when a GitHub release for it already exists) |
| Job `check` | same steps as `ci.yml` (reusable workflow `ci.yml` via `workflow_call`) |
| Job `device-tests` | needs verify; calls `instrumented.yml` (reusable) on the tag commit; one retry, then fail |
| Job `build` | needs verify, check, device-tests. Decode keystore to `$RUNNER_TEMP`; `./gradlew bundleRelease assembleRelease -PversionName=… -PversionCode=…`; upload `app-release.aab`, `app-release.apk`, `mapping.txt` as artifacts; delete keystore (`if: always()`) |
| Job `github-release` | needs build. `gh release create vX.Y.Z --generate-notes --verify-tag` with `simple-smb-sync-X.Y.Z.aab/.apk`; skipped if the release exists |
| Job `play` | needs github-release; environment `play`. `release-notes.sh` → `distribution/whatsnew/whatsnew-en-US`; `r0adkll/upload-google-play` (`packageName: io.github.xlerate.simplesmbsync`, `track: internal`, `status: completed`, `releaseFiles`, `mappingFile`, `whatsNewDirectory`). Re-runnable alone (FR-016) |
| Failure reporting | failed job marks the run red; GitHub notifies the tag author |

### Secrets

| Name | Scope | Content |
|---|---|---|
| `UPLOAD_KEYSTORE_BASE64` | repo | base64 of upload keystore (`.jks`) |
| `UPLOAD_KEYSTORE_PASSWORD` | repo | keystore password |
| `UPLOAD_KEY_ALIAS` | repo | key alias |
| `UPLOAD_KEY_PASSWORD` | repo | key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | environment `play` | Play Console API service account key (release manager on this app only) |

Secrets are never echoed; Gradle reads them from env vars `SIGNING_*`.

## instrumented.yml — device tests (release gate, also manual)

| Item | Value |
|---|---|
| Trigger | `workflow_call` (from `release.yml`, input `ref`) and `workflow_dispatch` (input `ref`, default `main`) |
| Matrix | `api-level: [24, 36]` in parallel; both must pass |
| Steps | enable KVM → start Samba container on port 1445 → wait ≤ 60 s for port 1445 → android-emulator-runner (x86_64) → `./gradlew connectedDebugAndroidTest -PsmbTestPort=1445 -PrequireSamba` |
| Use | required job in `release.yml` (FR-006); timeout 45 min; `connectedDebugAndroidTest` retried once |

## Gradle interface

| Property / env | Default | Used by |
|---|---|---|
| `-PrequireSamba` | unset → Samba tests skip if unreachable | `BuildConfig.REQUIRE_SAMBA` in debug; tests fail instead of skip |
| `-PversionName` | `0.0.0-dev` | defaultConfig.versionName |
| `-PversionCode` | `1` | defaultConfig.versionCode |
| `SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD` | unset → release unsigned | signingConfigs.release |
