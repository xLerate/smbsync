# Samba server for smbj integration tests (research.md R11). Test-only credentials.
FROM alpine:3.22

RUN apk add --no-cache samba-server samba-common-tools \
    && adduser -D -H -s /sbin/nologin smbtest \
    && printf 'smbtest-pass\nsmbtest-pass\n' | smbpasswd -a -s smbtest \
    && mkdir -p /shares/public /shares/encrypted /shares/tiny /shares/readonly \
    && echo "read-only fixture" > /shares/readonly/fixture.dat \
    && chown -R smbtest:smbtest /shares/public /shares/encrypted /shares/tiny \
    && chmod 1777 /shares/tiny

COPY smb.conf smb1-only.conf /etc/samba/

ENV SMB_CONF=/etc/samba/smb.conf
EXPOSE 445

CMD ["sh", "-c", "exec smbd --foreground --no-process-group --debug-stdout -s \"$SMB_CONF\""]
