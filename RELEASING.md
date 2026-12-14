# Releasing Simple SMB Sync

Releases are built by GitHub Actions from a tag `vX.Y.Z` on `main`
([`.github/workflows/release.yml`](.github/workflows/release.yml)). Nothing is built or signed on a
developer machine.

## Pipeline

| Job | What it does |
|---|---|
| `verify` | Checks the tag: format `vX.Y.Z`, on `main`, higher than the previous tag. Derives the version. |
| `check` | Format, lint, unit, Samba and coverage checks (same as every PR). |
| `device-tests` | Device tests on emulators with API 24 and API 36 against a Samba container. One retry. |
| `build` | Signed `.aab` and `.apk` with the upload key, plus the R8 `mapping.txt`. |
| `github-release` | GitHub release with `simple-smb-sync-X.Y.Z.aab` / `.apk` and generated notes. |
| `play` | Uploads the bundle to the Play **internal testing** track (environment `play`). |

If any job fails, nothing after it runs, and GitHub notifies whoever pushed the tag.

## Versions

`versionName` is the tag without `v`. `versionCode = MAJOR·1,000,000 + MINOR·1,000 + PATCH`
(for example `v1.2.30` → `1002030`). MINOR and PATCH are 0–999. A tag that is not higher than the
previous one is rejected. Details: [`contracts/versioning.md`](specs/003-play-store-launch/contracts/versioning.md).

Local builds without properties are `0.0.0-dev` with versionCode 1.

## One-time setup

### 1. Create the upload key

```sh
keytool -genkeypair -v -keystore upload.jks -keyalg RSA -keysize 4096 -validity 10000 -alias upload
```

Choose strong passwords for the keystore and the key.

**Back up** `upload.jks` and both passwords **offline** (for example a password manager plus an
encrypted USB stick). Never commit the keystore; `.gitignore` excludes `*.jks` and `*.keystore`.

The upload key only proves to Google that an upload comes from you. Google re-signs the app with
the app signing key it keeps (Play App Signing).

### 2. Add the signing secrets

```sh
gh secret set UPLOAD_KEYSTORE_BASE64 < <(base64 -w0 upload.jks)
gh secret set UPLOAD_KEYSTORE_PASSWORD
gh secret set UPLOAD_KEY_ALIAS --body upload
gh secret set UPLOAD_KEY_PASSWORD
gh secret list
```

`gh secret set` without `--body` asks for the value, so it does not end up in your shell history.

### 3. Play Console (once)

See [`specs/003-play-store-launch/quickstart.md`](specs/003-play-store-launch/quickstart.md) (Q4, Q5).
In short:

1. Create the app "Simple SMB Sync" in the Play Console, opt in to Play App Signing.
2. Upload the first `.aab` **by hand** to internal testing (the Play API cannot create an app).
3. Create a Google Cloud service account with access to this app only (permission "Release to
   testing tracks") and store its JSON key in the environment `play`:

   ```sh
   gh secret set PLAY_SERVICE_ACCOUNT_JSON --env play < service-account.json
   ```

## Making a release

```sh
git fetch origin
git tag v0.9.1 origin/main
git push origin v0.9.1
```

Watch it under **Actions → Release**. When it is green, the GitHub release exists and the build is
on the internal testing track.

## When something fails

- **`verify`** — wrong tag. Delete it (`git push origin --delete v0.9.1 && git tag -d v0.9.1`) and
  tag again correctly.
- **`check` / `device-tests`** — fix the problem on `main` with a PR, then tag a **new** patch
  version. A tag stays tied to its commit.
- **`build`, `github-release`, `play`** (for example an expired secret or a Play API error) — fix
  the cause, then **Re-run failed jobs** in the Actions run. Or start the workflow by hand:
  **Actions → Release → Run workflow** with the existing tag. Existing GitHub releases are kept.

## Lost upload key

If `upload.jks` or its password is lost or leaked: Play Console → **Test and release → App
integrity → App signing → Request upload key reset**. Create a new key as above and upload its
certificate (`keytool -export -rfc -keystore upload.jks -alias upload -file upload_certificate.pem`).
Google needs a few days. Then update the four secrets.
