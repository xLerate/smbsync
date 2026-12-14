# Release readiness log: 003 Play Store launch

Evidence for tasks and success criteria. Newest entries at the end of each section.

## Secret scan (T005, SC-003)

- 2026-12-14: `gitleaks git` (zricethezav/gitleaks:latest, config `.gitleaks.toml`, `--log-opts=--all`): 110 commits scanned, **no leaks found**. Only allowlisted fixture: Samba test container password in `testing/samba/`.

## CI timing (T017, SC-001)

- 2026-12-14: PR #1, run 49394164078: `check` green in **4 min 39 s** (target ≤ 15 min).

## Branch protection (T019)

- 2026-12-14: ruleset `main` (id 29521564, `.github/rulesets/main.json`) active. Probe PR #2 with a failing assertion in `BuildIdentityTest`: `check` red (4 min 29 s), merge state BLOCKED, `gh pr merge` refused. PR closed, branch deleted. Quickstart Q2 passed.

## Device test gate (T035)

## Release timing (T043, SC-002)

## External tester (T044, SC-005)

## Name and icon test (T052, SC-007)
