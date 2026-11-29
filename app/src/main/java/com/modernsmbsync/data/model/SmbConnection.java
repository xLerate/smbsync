package com.modernsmbsync.data.model;

import java.time.Instant;

public record SmbConnection(
    String server,
    String share,
    String username,
    String domain,
    String remotePath,
    ConnectionState connectionState,
    Instant lastTested
) {
    public enum ConnectionState {
        UNTESTED, TESTING, CONNECTED, FAILED
    }
    
    public SmbConnection {
        if (server == null || server.isBlank()) {
            throw new IllegalArgumentException("Server address required");
        }
        if (share == null || share.isBlank()) {
            throw new IllegalArgumentException("Share name required");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Username required");
        }
        if (connectionState == null) {
            connectionState = ConnectionState.UNTESTED;
        }
    }
    
    public String getFullSmbPath() {
        return String.format("smb://%s/%s/%s", 
            server, share, remotePath != null ? remotePath : "");
    }
    
    public SmbConnection withTestResult(ConnectionState newState) {
        return new SmbConnection(
            server, share, username, domain, remotePath,
            newState, Instant.now()
        );
    }
    
    public static SmbConnection empty() {
        return new SmbConnection("", "", "", "", "", ConnectionState.UNTESTED, null);
    }
}
