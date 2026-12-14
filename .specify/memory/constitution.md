<!--
Sync Impact Report
- Version: 2.2.0 → 2.3.0 (MINOR: new UI consistency requirement)
- Added: Review Requirements "UI consistency" — app-wide interaction rules (screens, pickers,
  editors, dialogs, feedback) are defined once and every UI change MUST follow them
- Templates: plan-template.md / tasks-template.md need no change
- Follow-up: 002 rules R1–R7 in specs/002-usability-enhancements/contracts/ui-contracts.md
-->
# Modern SMBSync Constitution

## Core Principles

### I. Data Integrity First (NON-NEGOTIABLE)

File synchronization MUST preserve data integrity above all else. Every sync operation MUST:

- Verify file completeness (at minimum: transferred byte count equals source size) before
  declaring success
- Handle partial transfers gracefully: never leave a truncated file under the final target
  name, and clean up or clearly mark incomplete files
- Record every file operation (copy, skip, overwrite, delete, failure) in the operation log
- Never silently fail, skip, or corrupt user data; every skipped file MUST be logged with a
  reason
- Be covered by automated tests proving the above (see Principle VI)

**Rationale**: Users trust this app with their critical files. Data loss or corruption is
unacceptable and undermines the core purpose of the application.

### II. Protocol Robustness

SMB protocol handling MUST be resilient and defensive:

- Support **SMB2 and SMB3 only**; SMB1 MUST NOT be implemented or enabled, including as a
  fallback or hidden option
- Prefer SMB3 with encryption/signing when the server supports it
- Handle network interruptions with automatic retry using bounded backoff
- Validate remote connections before file operations
- Apply explicit timeouts to all network operations
- Log protocol negotiation details (dialect, signing/encryption state) for troubleshooting,
  never credentials

**Rationale**: Network environments vary widely, so the app must work reliably across NAS
devices, Windows versions, and network conditions. SMB1 is insecure, deprecated, and disabled
by default on modern servers; supporting it would carry outdated, vulnerable dependencies.

### III. Modern Android Standards

All code MUST follow modern Android development practices:

- **Kotlin only**: All production and test source code MUST be Kotlin. No new `.java` files
  may be added. Existing Java code is subject to the Kotlin Migration Gate (see Development
  Workflow).
- **Readable Kotlin** (readability and familiarity take precedence over cleverness):
  - Public and internal functions and properties MUST declare explicit types and visibility
  - Scope functions (`let`, `run`, `apply`, `also`, `with`) MUST NOT be nested; prefer named
    local variables or functions when logic exceeds a single expression
  - `!!` MUST NOT be used in production code; nullability is handled explicitly
  - No custom operator overloading, infix functions, or custom DSLs unless required by a
    framework API (e.g., Compose, Gradle)
  - Prefer plain data classes, enums, and sealed interfaces over abstraction-heavy designs
- **Concurrency**: Kotlin coroutines and Flow with structured concurrency. `GlobalScope` is
  forbidden; dispatchers MUST be injectable for tests. RxJava, `CompletableFuture`, and raw
  `Thread`/`Handler` usage MUST NOT be introduced.
- **UI**: Jetpack Compose with Material 3; no XML layouts except where the platform requires
  them (manifest, resources, launcher icons).
- **AndroidX first**: WorkManager for deferrable/scheduled background work, DataStore for
  preferences (not SharedPreferences), Room for structured persistence, Navigation Compose
  for navigation, ViewModel for UI state.
- **Storage**: Storage Access Framework (SAF) for local file access; no legacy external
  storage paths, `requestLegacyExternalStorage`, or `MANAGE_EXTERNAL_STORAGE`.
- **Platform levels**: `minSdk` MUST be the lowest API level supported by the current stable
  AndroidX and Compose releases in use (currently API 24); raising it requires documented
  justification in the feature plan. `targetSdk` MUST meet the current Google Play
  requirement; `compileSdk` follows what current stable AndroidX/Compose releases require.
- **Background execution**: Long-running transfers use a foreground service with the
  correct foreground-service type; behavior MUST respect Doze, App Standby, exact-alarm
  restrictions, and the notification runtime permission.
- **Permissions & secrets**: Request runtime permissions only when needed and handle denials
  gracefully; store credentials using Android Keystore–backed encryption; no hardcoded
  secrets.

**Rationale**: Compose requires Kotlin, and Room, DataStore, WorkManager, and Compose state
are designed around coroutines and Flow. A single language removes interop boundaries and
second-class Java APIs. Android does not provide Java 21 runtime features such as virtual
threads, so the former Java-first approach caused build failures. The readability rules
address the concern that Kotlin can become terse and unfamiliar: code MUST read like
straightforward, explicit code.

### IV. Observability & Diagnostics

Every operation MUST be traceable for user troubleshooting:

- Detailed sync logs with timestamps, severity, and operation context
- Clear error messages with actionable guidance
- Log export capability for support scenarios
- Progress indicators for long-running operations
- Network activity visibility (bytes transferred, speed, ETA)

**Rationale**: File sync issues are often environment-specific. Users and developers need
comprehensive logs to diagnose SMB connectivity, permission issues, or file conflicts.

### V. MVP-First Development (NON-NEGOTIABLE)

Feature development follows an iterative MVP methodology:

- **Start minimal**: The MVP delivers a single local→SMB copy with folder selection and
  credentials
- **Independently deployable**: Each iteration produces a working, testable app
- **User-driven priorities**: Features are ordered by user value (P1, P2, P3, ...)
- **No speculative features**: Build what is needed now, not what might be needed later
- **Legacy is reference only**: SMBSync2 (`../SMBSync2`, outside this repository) MAY be
  consulted for SMB protocol insights and edge cases. Feature parity with SMBSync2 is NOT a
  goal, and its architecture, UI patterns, bundled libraries, and code MUST NOT be ported.
- **Sole compatibility exception**: Importing configurations exported by SMBSync2 is in
  scope as far as they map to features this app supports; unsupported settings MUST be
  reported to the user, never silently dropped.
- **Fast feedback loops**: Small iterations allow course correction based on testing

**Rationale**: A mature reference app creates temptation to over-engineer or chase parity.
MVP-first discipline keeps the foundation simple and modern. Configuration import lowers the
switching cost for existing SMBSync2 users without committing to its feature set.

### VI. Test-First Development (NON-NEGOTIABLE)

All code, including UI, MUST be developed test-first:

- Tests are written first, reviewed against the spec's acceptance scenarios, and observed to
  **fail** before implementation begins (Red → Green → Refactor)
- Every behavior change, bug fix, and Java→Kotlin migration starts with a failing or
  characterizing test
- UI behavior (screen states, user interactions, navigation) is specified with Compose UI
  tests before the composables are implemented
- Tests MUST be deterministic: no real network, clock, or device dependency in unit tests;
  use fakes, injected dispatchers, and test clocks
- A task is not complete until its tests pass in CI/local build

**Rationale**: Neither SMBSync2 nor the current MVP had any tests, which made both risky to
change. Data integrity (Principle I) can only be asserted with executable evidence, and
writing tests first keeps specifications, acceptance scenarios, and code aligned.

## Technical Constraints & Quality Standards

### Technical Context

- **Project Type**: Modern Android application (greenfield rewrite)
- **Reference Implementation**: SMBSync2 at `../SMBSync2` (reference only, see Principle V;
  analysis in `docs/smbsync2-analysis.md`)
- **Language/Version**: Kotlin (current stable compatible with Compose), JVM target 17
- **UI Framework**: Jetpack Compose + Material 3
- **Architecture**: MVVM with Repository pattern, unidirectional data flow
- **Async**: Kotlin coroutines + Flow
- **Primary Dependencies**: AndroidX (Compose, Lifecycle, Navigation, Room, DataStore,
  WorkManager); SMB client library supporting SMB2/SMB3 (currently smbj: Apache 2.0, SMB 2.0.2–3.1.1;
  resolved via Maven, no bundled JARs)
- **Target Platform**: Android, minSdk = lowest supported by current AndroidX/Compose
  (currently 24), targetSdk = current Google Play requirement
- **Constraints**: Minimal battery drain, respect Doze, no root required

**Kotlin Justification**: One language across UI and logic, first-class AndroidX APIs,
structured concurrency, and compile-time null-safety at SAF/SMB boundaries. Readability is
enforced by the rules in Principle III.

### Testing Requirements

- **Unit tests** (JVM): ViewModels, repositories, sync/compare logic, SMB client wrappers,
  configuration import parsing
- **Compose UI tests**: All screens and interactions (state rendering, input, navigation)
- **Integration tests**: Local storage → SMB transfer end-to-end against a test SMB server
  (e.g., Samba container) or a faithful fake
- **Instrumentation tests**: SAF and foreground-service behavior on devices/emulators at
  minSdk and latest API
- **Edge cases**: Network failures, permission denials, large files, special characters and
  Unicode in paths, disk full, authentication expiry
- **Coverage**: Core sync, SMB, and import logic >80% line coverage; UI coverage via
  scenario-complete Compose tests

**Testing Stack**: JUnit, kotlinx-coroutines-test, Turbine (Flow), MockK (prefer fakes over
mocks), Compose UI test (`createComposeRule`), Robolectric where JVM execution of Android
APIs is needed.

### Performance Benchmarks

- **Startup time**: Target: interactive in <2 seconds (cold start). This is a soft goal
  to strive for, not a release gate; significant regressions MUST still be justified
- **UI responsiveness**: Lists of 2,000 entries scroll without visible stutter during
  browsing and copy operations; no disk or network access on the main thread (enforced by
  StrictMode in debug builds)
- **Memory efficiency**: Stable memory during large transfers (tested with 1000+ files)
- **Background efficiency**: Respect battery optimization (Doze, App Standby)
- **Progress updates**: Throttled to reasonable intervals, not per-file spam
- **Threading**: All I/O on `Dispatchers.IO` (or injected equivalent); UI updates on Main

### Security Standards

- **Credentials**: SMB passwords encrypted with Android Keystore–backed keys
- **No plaintext secrets**: Never log credentials or connection strings with passwords;
  imported SMBSync2 credentials are re-encrypted immediately and never logged
- **Input validation**: Sanitize hostnames, share paths, filenames, and imported config files
- **Network security**: Prefer SMB3 encryption/signing; SMB1 forbidden (Principle II)
- **Permission minimalism**: Request only necessary permissions
- **Dependencies**: Resolved from trusted Maven repositories with known-vulnerability checks;
  no unmaintained or bundled binary JARs
- **Secure coding**: Follow OWASP Mobile Top 10

## Development Workflow

### Kotlin Migration Gate

Before any new feature work (any spec after 001) begins, all existing Java source under
`app/` MUST be migrated to Kotlin:

1. Write characterizing tests for the existing Java behavior (Principle VI)
2. Convert to Kotlin following Principle III readability rules, replacing RxJava/
   `CompletableFuture`/executor-based async with coroutines/Flow
3. Tests pass unchanged; remove Java-only dependencies (e.g., RxJava adapters)

Completing in-flight MVP spec 001 work MAY proceed only in Kotlin.

### Feature Development Process

1. **Specification**: Document the feature in `specs/[###-feature-name]/spec.md` with
   prioritized, independently testable user stories and acceptance scenarios
2. **Constitution Check**: Verify alignment with Principles I–VI in `plan.md`
3. **Implementation Plan**: Architecture, dependency choices (AndroidX first), and a
   test plan per user story
4. **UX Prototype**: Every feature that adds or changes screens or user flows MUST first be
   discussed on a prototype that walks through the complete flow, including empty, loading,
   error and warning states. The prototype MAY be rough and throwaway: a clickable prototype
   (any tool) or text wireframes of every state plus a flow diagram in the feature's
   `contracts/`. Either way it MUST be reviewed and approved by the project maintainer before
   UI implementation starts, and the approval and resulting spec changes are recorded in the feature's `checklists/`
5. **Tasks**: Test tasks precede their implementation tasks for every story; the prototype
   review (step 4) precedes all UI implementation tasks
6. **Implementation**: Red → Green → Refactor per task
7. **Code Review**: Compose best practices (state hoisting, recomposition awareness),
   structured concurrency, resource cleanup (`use {}`), readability rules, no credential
   leakage in logs
8. **Documentation**: Update README.md for user-facing changes; in-app help for complex
   features; comments only where logic is non-obvious

### Code Quality Gates

- **All changes MUST**:
  - Pass all tests (unit, Compose UI, integration as applicable) and build without errors
  - Include tests written before the implementation (Principle VI)
  - Pass ktlint/Spotless formatting (official Kotlin code style) and Android Lint without
    new errors
  - Update relevant documentation if user-facing behavior changes
- **Performance regressions MUST** be measured, justified, and have a mitigation plan
- **Architecture changes MUST** align with MVVM + Repository, minimize third-party
  dependencies, and keep iterations independently deployable
- **Breaking changes** to persisted data MUST include a migration (Room migrations,
  DataStore migrations) with tests

### Review Requirements

- **Critical path code** (file transfer, compare/skip logic, SMB client, credential storage,
  configuration import): coverage verification and security review of credential and input
  handling
- **UI changes**: Match the approved UX prototype (Feature Development Process step 4), or
  document and justify deviations; verified on phone and tablet sizes, dark/light theme, accessibility
  (content descriptions, contrast, font scaling), at minSdk and latest API
- **UI consistency**: The same kind of interaction MUST look and behave the same everywhere
  in the app. Choosing from a list, editing and saving a setting, confirming, and showing
  feedback each have exactly one pattern, defined once as app-wide interaction rules
  (currently `specs/002-usability-enhancements/contracts/ui-contracts.md`, rules R1–R7).
  A new pattern requires changing those rules first, with product owner approval
- **Third-party libraries**: Justify why no AndroidX alternative suffices; license
  compatible (Apache 2.0/MIT preferred); actively maintained; no known vulnerabilities;
  documented in the feature's `research.md`

## Governance

This constitution defines the technical and organizational standards for the Modern SMBSync
project and supersedes all other development practices.

**Legacy Reference**: SMBSync2 sources in `../SMBSync2` are reference material only. They do
NOT dictate architecture, UI patterns, features, or dependency choices (Principle V).

### Amendment Process

1. Proposed changes are documented with rationale and impact analysis
2. Amendments are reviewed and approved by the project maintainer
3. Versions increment per the Versioning Policy below
4. Dependent specs, plans, and documentation affected by an amendment are listed as
   follow-up items and updated through the normal Spec Kit workflow

### Compliance & Enforcement

- **Plans** MUST include a Constitution Check covering Principles I–VI; violations require
  documented justification in the plan's Complexity Tracking
- **Code reviews** MUST verify data integrity safeguards (I), SMB2/3-only robust error
  handling (II), Kotlin and AndroidX compliance including readability rules (III), logging
  without secrets (IV), MVP scope (V), and test-first evidence (VI)
- **Repeated violations** trigger an amendment discussion
- **Templates**: Use `.specify/templates/` for specs, plans, tasks, and checklists

### Versioning Policy

- **MAJOR**: Backward-incompatible principle removals or redefinitions
- **MINOR**: New principles/sections or materially expanded guidance
- **PATCH**: Clarifications, wording, typo fixes

**Version**: 2.3.0 | **Ratified**: 2025-11-29 | **Last Amended**: 2026-12-14
