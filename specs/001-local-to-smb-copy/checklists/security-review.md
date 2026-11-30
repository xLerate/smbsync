# Security Review: Local-to-SMB Copy (T107)

**Date**: 2026-11-30
**Scope**: critical paths (credentials, SMB transport, copy engine, Android surface), constitution
Security Standards, OWASP Mobile Top 10.
**Environment**: API 36 emulator (Pixel_9_Pro) against the Samba container on port 1445; JVM tests.

## Credential storage (FR-007, SC-013) — M1, M9

- [x] **PASS** Password stored only as AES-256-GCM ciphertext (`base64(iv||ct)`) with the
  AndroidKeyStore key `smb_credentials_v1` — `data/credentials/KeystoreCipher.kt:12-29`;
  DataStore file `credentials`, key `smb_password_enc` — `KeystoreCredentialRepository`.
  Tests: `KeystoreCredentialRepositoryJvmTest`, `CredentialRepositoryContract`.
- [x] **PASS** No plaintext copy in SharedPreferences, Room, `SavedStateHandle` (not used), Intent
  extras (only the operation id and route) or `toString()` (`SmbConfigUiState`,
  `PasswordChanged` redacted). Tests: `ConfigRedactionTest`.
- [x] **N/A** Legacy EncryptedSharedPreferences migration: the Java app was never released and its
  KeystoreManager was removed in T026, so no legacy entries exist.

## Backup exclusion — M9

- [x] **PASS (API 36)** `backup_rules.xml:4` and `data_extraction_rules.xml:5,8` exclude
  `datastore/credentials.preferences_pb`. Device check: `bmgr` local transport → `backupnow` →
  `pm clear` → `bmgr restore 1`: settings and database restored, credential file absent.
- **DEFERRED (API 24–30)**: no API 24 image; deferred with T100 (backlog). The same exclude is
  present in `backup_rules.xml`.

## No leakage (FR-008) — M6

- [x] **PASS** After a real copy on the emulator, the canary password `smbtest-pass` and its base64
  form had zero hits in app-private files (`run-as`), logcat and the exported log file.
- [x] **PASS** smbj logging: only `slf4j-api` 2.0.18 is on the runtime classpath with no provider,
  so slf4j falls back to NOP. Tests: `LogRedactionTest`.

## Input validation — M4

- [x] **PASS** Local file names: `..` → `unnamed`, separators and control characters replaced —
  `FileNameSanitizerTest`.
- [x] **PASS (fixed F6)** Host: RFC 1123 or IP literal; share name and remote folder reject `..`
  and control characters — `SmbConnectionValidator.remotePathError()`; test
  `SmbConnectionValidatorTest.shareAndRemotePath_rejectControlCharacters`.
- [x] **PASS (fixed F3)** Hostile server entry names (`../x`, `a/b`, `a\b`) are skipped in
  `listFolders` and `listTree` — `SmbjSession.kt:27` `isPlainEntryName`; test `EntryNameTest`.

## Network (Principle II) — M3, M5

- [x] **PASS** Dialects SMB 3.1.1 … 2.0.2 only, `withEncryptData(true)` —
  `data/smb/SmbjGateway.kt:101-107`. `CONNECTED` log against the container:
  "SMB 3.1.1, signing off, encryption on".
- [x] **PASS (fixed F1)** No cleartext traffic, no user CAs: `network_security_config.xml` base
  config `cleartextTrafficPermitted=false`, system trust anchors only; `usesCleartextTraffic`
  absent. Test: `NetworkSecurityConfigTest`.

## Android surface — M8

- [x] **PASS** Merged release manifest: FR-033 permissions plus the AndroidX-added
  `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` only.
- [x] **PASS** Exported components: launcher activity and `ProfileInstallReceiver` (guarded by
  `android.permission.DUMP`); providers and services `exported="false"`.
- [x] **PASS** Single `PendingIntent` is `FLAG_IMMUTABLE` — `service/CopyNotifications.kt:197`.
- [x] **PASS** Release: not debuggable, R8 enabled (`app/build.gradle.kts:35,42`, mapping produced).

## Findings

| ID | Severity | Finding | Status |
|----|----------|---------|--------|
| F1 | Medium | Network security config allowed cleartext for (invalid) CIDR domains and trusted user CAs | Fixed `fb97bf6`, test `NetworkSecurityConfigTest` |
| F2 | Low | Compose `OutlinedSecureTextField` exposes the plaintext password to accessibility services (`password=true` but `text` readable); a classic `EditText` would expose dots | **Accepted by user 2026-11-30** as a framework limitation; an app-side semantics override risks breaking TalkBack and autofill. Revisit when Compose changes. |
| F3 | Medium | Server entry names containing `/` or `\` were not rejected | Fixed `fb97bf6`, test `EntryNameTest` |
| F4 | Info | Password managers (e.g. Keepass) offer to save the password | Expected (autofill support) |
| F5 | Medium | No known-vulnerability dependency scan (constitution Security Standards › Dependencies) | **Accepted by user 2026-11-30** for this MVP; tracked as T106 (backlog) |
| F6 | Low | Share name and remote folder accepted control characters | Fixed `fb97bf6`, test `SmbConnectionValidatorTest.shareAndRemotePath_rejectControlCharacters` |

**Result**: no open unaccepted findings; T108 is unblocked.
