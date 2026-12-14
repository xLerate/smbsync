# Release readiness log: 003 Play Store launch

Evidence for tasks and success criteria. Newest entries at the end of each section.

## Secret scan (T005, SC-003)

- 2026-12-14: `gitleaks git` (zricethezav/gitleaks:latest, config `.gitleaks.toml`, `--log-opts=--all`): 110 commits scanned, **no leaks found**. Only allowlisted fixture: Samba test container password in `testing/samba/`.

## CI timing (T017, SC-001)

- 2026-12-14: PR #1, run 49394164078: `check` green in **4 min 39 s** (target ≤ 15 min).

## Branch protection (T019)

- 2026-12-14: ruleset `main` (id 29521564, `.github/rulesets/main.json`) active. Probe PR #2 with a failing assertion in `BuildIdentityTest`: `check` red (4 min 29 s), merge state BLOCKED, `gh pr merge` refused. PR closed, branch deleted. Quickstart Q2 passed.

## Device test gate (T035)

- 2026-12-14: `instrumented.yml` dispatched on `main` (a4ff143), run [49400395465](https://github.com/xLerate/smbsync/actions/runs/49400395465): API 24 ✅, API 36 ✅ (≈10 min).
- Q9 step 1: throwaway branch `probe-device-gate` with a failing instrumented assertion, run [49408622814](https://github.com/xLerate/smbsync/actions/runs/49408622814): API 24 ❌, API 36 ❌, so the gate turns red. Branch deleted.
- Q9 step 2: in `release.yml`, `build` needs `[verify, check, device-tests]`; `github-release` and `play` need `build`, so a red device test publishes nothing.
- Local R8 run (T034, `connectedMinifiedDebugAndroidTest -PtestMinified`, Pixel 9 Pro API 36): 24 tests, 0 failures, 1 skipped (`sambaHostIsFoundWithin10Seconds`, no discovery in the emulator network).
  Before that the run was red because the minified setup had fallen behind 002: the test APK's own shrunk `j$.time` shadowed the app's (startup crash in `AndroidMediaDateReader`), and tests used DataStore/Room/app members that R8 removed. Fixed in `app/build.gradle.kts` (app desugar keep rules fed into the test APK's L8) and `proguard-minified-debug-rules.pro`.

## Release timing (T043, SC-002)

## External tester (T044, SC-005)

## Name and icon test (T052, SC-007)
