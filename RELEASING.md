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

See also [`quickstart.md`](specs/003-play-store-launch/quickstart.md) Q4 and Q5.

1. **Create the app**: Play Console → **Create app** → name "Simple SMB Sync", default language
   English (United States), App, Free. Accept the declarations.
2. **Fill the app content forms** (app access, ads, content rating, target audience, data safety,
   foreground service, category) exactly as recorded in
   [`contracts/store-listing.md`](specs/003-play-store-launch/contracts/store-listing.md). Privacy
   policy URL: `https://github.com/xLerate/smbsync/blob/main/PRIVACY.md`.
3. **First upload by hand** (the Play API cannot create the first release): tag `v0.9.0` (see
   below); the `play` job fails, which is expected. Download `simple-smb-sync-0.9.0.aab` from the
   GitHub release. Play Console → **Test and release → Testing → Internal testing → Create new
   release**. Accept **Play App Signing** (Google keeps the app signing key; your key is only the
   upload key). Upload the `.aab`, save, roll out.
4. **Testers**: Internal testing → **Testers** → create an e-mail list, add the testers, copy the
   opt-in link and send it to them. Internal testing allows up to 100 testers.
5. **Service account for automatic uploads**:
   1. Google Cloud console → create a project (or use one) → enable **Google Play Android
      Developer API**.
   2. **IAM → Service accounts → Create**, no roles. Open it → **Keys → Add key → JSON**; a file
      is downloaded.
   3. Play Console → **Users and permissions → Invite new users** → the service account's e-mail →
      **App permissions** → add Simple SMB Sync only → **Release to testing tracks** (plus
      "Release apps to production" later, if wanted). Do not grant account-wide permissions.
   4. Store the key in the GitHub environment `play` and delete the downloaded file:

      ```sh
      gh api -X PUT repos/xLerate/smbsync/environments/play
      gh secret set PLAY_SERVICE_ACCOUNT_JSON --env play < service-account.json
      shred -u service-account.json
      gh secret list --env play
      ```

#### Before production

Personal developer accounts created after 13 November 2023 must run a **closed test with at least
12 testers for 14 days in a row** before they can apply for production access. Internal testing
does not count. Plan this before the first public release.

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
