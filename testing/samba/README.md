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
