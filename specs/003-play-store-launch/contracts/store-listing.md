# Contract: store listing and Play declarations

Files under `fastlane/metadata/android/en-US/`.

| File | Content (draft) |
|---|---|
| `title.txt` | Simple SMB Sync |
| `short_description.txt` | Copy photos and files from your phone to a NAS or Windows share (SMB). (≤ 80) |
| `full_description.txt` | What it does (copy a local folder to an SMB2/SMB3 share), features (server discovery, folder patterns by date, file-type and date filters, skip existing, progress and pause/stop, logs), privacy (no account, no cloud, no tracking, password encrypted on device), what it is not (no two-way sync, no SMB1). |
| `images/icon.png` | 512×512 from `branding/` |
| `images/featureGraphic.png` | 1024×500 from `branding/` |
| `images/phoneScreenshots/1..n.png` | Home (configured), Destination hub, Server picker, Copy progress, Summary, Logs — light theme, demo server "nas.local", taken after the UI review |
| `changelogs/` | not used (whatsnew built in CI) |

Privacy policy URL: `https://github.com/xLerate/smbsync/blob/main/PRIVACY.md` (fallback GitHub Pages, research R10).

## Play declarations (record answers; repeat for each app entry)

| Form | Answer |
|---|---|
| App access | All functionality available without special access (tester needs own SMB server; explain in notes) |
| Ads | No ads |
| Content rating | Category "Utility, productivity, communication, or other"; all questions No → expected rating: Everyone / PEGI 3 |
| Target audience | 18+ ; not appealing to children |
| Data safety | Collects no data; shares no data. Files and credentials go only to the server the user configures, which Play does not count as collection by the developer. |
| Government / financial / health / news | No |
| Foreground service | Type `dataSync`: "User starts copying a local folder to their own SMB server; the copy must continue while the screen is off and shows progress in a notification." Optional video of starting a copy |
| Permissions | POST_NOTIFICATIONS (copy progress/result), WAKE_LOCK (keep copying with screen off), CHANGE_WIFI_MULTICAST_STATE (find servers in local network), INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC |
| App category | Tools |
| Contact | developer e-mail (from Play account), website = GitHub repository |
