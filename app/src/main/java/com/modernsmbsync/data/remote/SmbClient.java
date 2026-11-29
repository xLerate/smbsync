package com.modernsmbsync.data.remote;

import jcifs.CIFSContext;
import jcifs.CIFSException;
import jcifs.config.PropertyConfiguration;
import jcifs.context.BaseContext;
import jcifs.smb.NtlmPasswordAuthenticator;
import jcifs.smb.SmbFile;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class SmbClient {
    
    private final CIFSContext cifsContext;
    
    public SmbClient(String server, String share, String username, String password, String domain) 
            throws Exception {
        // Configure jcifs-ng for SMB2/SMB3 only
        Properties jcifsProps = new Properties();
        jcifsProps.setProperty("jcifs.smb.client.minVersion", "SMB210"); // SMB 2.1 minimum
        jcifsProps.setProperty("jcifs.smb.client.maxVersion", "SMB311"); // SMB 3.11 maximum
        jcifsProps.setProperty("jcifs.smb.client.responseTimeout", "30000"); // 30 seconds
        jcifsProps.setProperty("jcifs.smb.client.connTimeout", "10000"); // 10 seconds
        jcifsProps.setProperty("jcifs.smb.client.soTimeout", "30000"); // 30 seconds
        
        PropertyConfiguration config = new PropertyConfiguration(jcifsProps);
        BaseContext baseContext = new BaseContext(config);
        
        // Create authenticator
        NtlmPasswordAuthenticator auth = new NtlmPasswordAuthenticator(
            domain != null && !domain.isEmpty() ? domain : null,
            username,
            password
        );
        
        this.cifsContext = baseContext.withCredentials(auth);
    }
    
    public boolean testConnection(String server, String share) throws Exception {
        String smbUrl = buildSmbUrl(server, share, "/");
        try (SmbFile smbFile = new SmbFile(smbUrl, cifsContext)) {
            return smbFile.exists();
        }
    }
    
    public List<FolderInfo> listFolders(String server, String share, String path) throws Exception {
        String smbUrl = buildSmbUrl(server, share, path);
        List<FolderInfo> folders = new ArrayList<>();
        
        try (SmbFile smbFile = new SmbFile(smbUrl, cifsContext)) {
            if (!smbFile.isDirectory()) {
                throw new IllegalArgumentException("Path is not a directory: " + path);
            }
            
            SmbFile[] files = smbFile.listFiles();
            if (files != null) {
                for (SmbFile file : files) {
                    if (file.isDirectory()) {
                        String name = file.getName().replaceAll("/$", ""); // Remove trailing slash
                        String fullPath = path.endsWith("/") ? path + name : path + "/" + name;
                        folders.add(new FolderInfo(name, fullPath, true));
                    }
                }
            }
        }
        
        return folders;
    }
    
    public record FolderInfo(String name, String path, boolean isDirectory) {}
    
    public boolean createFolder(String server, String share, String path) throws Exception {
        String smbUrl = buildSmbUrl(server, share, path);
        try (SmbFile smbFile = new SmbFile(smbUrl, cifsContext)) {
            if (!smbFile.exists()) {
                smbFile.mkdirs();
                return true;
            }
            return false;
        }
    }
    
    public OutputStream createFile(String server, String share, String path) throws Exception {
        String smbUrl = buildSmbUrl(server, share, path);
        SmbFile smbFile = new SmbFile(smbUrl, cifsContext);
        return smbFile.getOutputStream();
    }
    
    public long getFileSize(String server, String share, String path) throws Exception {
        String smbUrl = buildSmbUrl(server, share, path);
        try (SmbFile smbFile = new SmbFile(smbUrl, cifsContext)) {
            return smbFile.length();
        }
    }
    
    public boolean fileExists(String server, String share, String path) throws Exception {
        String smbUrl = buildSmbUrl(server, share, path);
        try (SmbFile smbFile = new SmbFile(smbUrl, cifsContext)) {
            return smbFile.exists();
        }
    }
    
    public void deleteFile(String server, String share, String path) throws Exception {
        String smbUrl = buildSmbUrl(server, share, path);
        try (SmbFile smbFile = new SmbFile(smbUrl, cifsContext)) {
            if (smbFile.exists()) {
                smbFile.delete();
            }
        }
    }
    
    private String buildSmbUrl(String server, String share, String path) {
        // Normalize path
        String normalizedPath = path.startsWith("/") ? path.substring(1) : path;
        normalizedPath = normalizedPath.endsWith("/") ? normalizedPath : normalizedPath + "/";
        
        return String.format("smb://%s/%s/%s", server, share, normalizedPath);
    }
    
    public String buildFullPath(String server, String share, String path) {
        return buildSmbUrl(server, share, path);
    }
    
    public static class SmbConnectionException extends Exception {
        public enum ErrorType {
            NETWORK_UNREACHABLE,
            AUTHENTICATION_FAILED,
            SHARE_NOT_FOUND,
            TIMEOUT,
            PERMISSION_DENIED,
            UNKNOWN
        }
        
        private final ErrorType errorType;
        
        public SmbConnectionException(String message, ErrorType errorType, Throwable cause) {
            super(message, cause);
            this.errorType = errorType;
        }
        
        public ErrorType getErrorType() {
            return errorType;
        }
        
        public static SmbConnectionException fromCIFSException(CIFSException e) {
            String message = e.getMessage().toLowerCase();
            
            if (message.contains("logon failure") || message.contains("access denied")) {
                return new SmbConnectionException(
                    "Authentication failed. Please check your username and password.",
                    ErrorType.AUTHENTICATION_FAILED,
                    e
                );
            } else if (message.contains("timed out") || message.contains("timeout")) {
                return new SmbConnectionException(
                    "Connection timed out. Please check server address and network.",
                    ErrorType.TIMEOUT,
                    e
                );
            } else if (message.contains("not found") || message.contains("does not exist")) {
                return new SmbConnectionException(
                    "Share not found. Please check the share name.",
                    ErrorType.SHARE_NOT_FOUND,
                    e
                );
            } else if (message.contains("network") || message.contains("unreachable")) {
                return new SmbConnectionException(
                    "Network unreachable. Please check your connection.",
                    ErrorType.NETWORK_UNREACHABLE,
                    e
                );
            } else if (message.contains("permission") || message.contains("denied")) {
                return new SmbConnectionException(
                    "Permission denied. Check your account has access to this share.",
                    ErrorType.PERMISSION_DENIED,
                    e
                );
            } else {
                return new SmbConnectionException(
                    "SMB connection error: " + e.getMessage(),
                    ErrorType.UNKNOWN,
                    e
                );
            }
        }
    }
}
