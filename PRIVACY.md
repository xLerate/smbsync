# Privacy Policy — Simple SMB Sync

Effective date: 14 December 2026

Simple SMB Sync ("the app") copies files from your Android device to an SMB file share (for
example a NAS or a Windows computer) that **you** configure. This policy explains what happens
with your data.

## Data we collect

**None.** The developer does not collect, store, sell or share any personal data. The app has
no account, no analytics, no advertising, no crash reporting service and no tracking.

## Data that stays on your device

- **Server settings** (server name or address, share, user name, folders, filters) are stored
  in the app's private storage on your device.
- **Your SMB password** is stored only on your device, encrypted with a key held in the Android
  Keystore. It is never written to logs.
- **Copy logs** are stored on your device. They leave the device only if you export them
  yourself.

Uninstalling the app or clearing its data deletes all of the above.

## Network connections

The app connects only to:

- the SMB servers you configure, to copy your files there, and
- your local network, to find SMB servers when you tap "Find servers".

Your files go directly from your device to your server. They never pass through the developer
or any third party.

## Permissions

- **Access to the folders you pick** (Android folder picker): to read the files you want to copy.
- **Notifications**: to show copy progress and results.
- **Network and Wi-Fi multicast**: to connect to your server and find servers in your network.
- **Foreground service (data sync)**: to keep copying while the screen is off.

## Children

The app is not directed at children.

## Changes

Changes to this policy are published in this file; its history is visible in the
[repository](https://github.com/xLerate/smbsync/commits/main/PRIVACY.md).

## Contact

Questions: open an issue at <https://github.com/xLerate/smbsync/issues>.
