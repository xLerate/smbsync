package com.modernsmbsync.repository;

import com.modernsmbsync.domain.model.SmbConnection;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface SmbRepository {
    
    CompletableFuture<TestResult> testConnection(SmbConnection connection, String password);
    
    CompletableFuture<List<RemoteFolder>> listFolders(SmbConnection connection, String password, String remotePath);
    
    CompletableFuture<Boolean> fileExists(SmbConnection connection, String password, String remotePath);
    
    CompletableFuture<Void> createDirectory(SmbConnection connection, String password, String remotePath);
    
    CompletableFuture<CopyResult> copyFile(
        SmbConnection connection, 
        String password,
        InputStream inputStream, 
        String remotePath, 
        long fileSize,
        ProgressCallback progressCallback
    );
    
    record TestResult(boolean success, String message) {}
    
    record RemoteFolder(String name, String path, boolean isDirectory) {}
    
    record CopyResult(boolean success, long bytesCopied, String errorMessage) {}
    
    interface ProgressCallback {
        void onProgress(long bytesTransferred, long totalBytes);
    }
}
