# Samba server for smbj integration tests (research.md R11). Test-only credentials.
FROM alpine:3.22

RUN apk add --no-cache samba-server samba-common-tools avahi wsdd \
    && adduser -D -H -s /sbin/nologin smbtest \
    && printf 'smbtest-pass\nsmbtest-pass\n' | smbpasswd -a -s smbtest \
    && mkdir -p /shares/public /shares/encrypted /shares/readonly \
    && echo "read-only fixture" > /shares/readonly/fixture.dat \
    && chown -R smbtest:smbtest /shares/public /shares/encrypted \
    && sed -i 's/^#\?enable-dbus=.*/enable-dbus=no/' /etc/avahi/avahi-daemon.conf

COPY smb.conf /etc/samba/
COPY smb.service /etc/avahi/services/
COPY start.sh /usr/local/bin/

ENV SMB_CONF=/etc/samba/smb.conf
# DISCOVERY=1 also announces the server via mDNS (_smb._tcp) and WS-Discovery (needs --network host)
ENV DISCOVERY=0
EXPOSE 445

CMD ["sh", "/usr/local/bin/start.sh"]
