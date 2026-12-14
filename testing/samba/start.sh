#!/bin/sh
# Starts smbd; with DISCOVERY=1 also Avahi (mDNS _smb._tcp) and wsdd (WS-Discovery).
if [ "$DISCOVERY" = "1" ]; then
    avahi-daemon -D --no-drop-root --no-rlimits
    wsdd --shortlog --hostname smbsync-test &
fi
exec smbd --foreground --no-process-group --debug-stdout -s "$SMB_CONF"
