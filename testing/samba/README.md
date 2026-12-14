# Samba test server

Alpine-based Samba image used by the `sambaTest` Gradle task (via Testcontainers) and for manual
device testing (quickstart.md). Credentials are **test-only**: user `smbtest`, password `smbtest-pass`.

| Share | Purpose |
|-------|---------|
| `public` | Normal read/write share |
| `encrypted` | `smb encrypt = required` |
| `readonly` | Access-denied path (`read only = yes`) |

The config sets `server min protocol = SMB2_02`; SMB1 is not supported by the app.

## Manual use

```bash
docker build -t smbsync-samba testing/samba
docker run --rm -d --name smbsync-samba -p 1445:445 smbsync-samba
```

From the Android emulator the host is reachable at `10.0.2.2:1445`.

## Discovery testing (002, physical device only)

The emulator cannot see LAN multicast, so server discovery is tested on a phone in the same
Wi-Fi. Run the container on the host network with discovery enabled; it then announces itself
as `smbsync-test` via mDNS (`_smb._tcp`, Avahi) and WS-Discovery (`wsdd`):

```bash
docker run --rm -d --name smbsync-samba-disco --network host -e DISCOVERY=1 smbsync-samba
```

Host networking binds port 445 directly (stop any local Samba first; Linux hosts only).
