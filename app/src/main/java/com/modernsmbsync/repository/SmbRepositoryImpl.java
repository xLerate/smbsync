package com.modernsmbsync.repository;

import android.content.Context;
import com.modernsmbsync.domain.model.SmbConnection;
import com.modernsmbsync.data.remote.SmbClient;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

public class SmbRepositoryImpl implements SmbRepository {
    
    private final Context context;
    private final Executor executor;
    private SmbClient smbClient;
    
    public SmbRepositoryImpl(Context context) {
        this.context = context;
        this.executor = Executors.newCachedThreadPool();
    }
    
    @Override
    public CompletableFuture<TestResult> testConnection(SmbConnection connection, String password) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                SmbClient client = new SmbClient(
                    connection.getHost(),
                    connection.getShare(),
                    connection.getUsername(),
                    password,
                    connection.getDomain()
                );
                
                boolean success = client.testConnection(connection.getHost(), connection.getShare());
                return new TestResult(success, success ? "Connection successful" : "Connection failed");
                
            } catch (SmbClient.SmbConnectionException e) {
                return new TestResult(false, e.getMessage());
            } catch (Exception e) {
                return new TestResult(false, "Connection test failed: " + e.getMessage());
            }
        }, executor);
    }
    
    @Override
    public CompletableFuture<List<RemoteFolder>> listFolders(
        SmbConnection connection,
        String password,
        String remotePath
    ) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                ensureClient(connection, password);
                List<SmbClient.FolderInfo> folders = smbClient.listFolders(
                    connection.getHost(), 
                    connection.getShare(), 
                    remotePath != null ? remotePath : "/"
                );
                
                // Convert SmbClient.FolderInfo to RemoteFolder
                return folders.stream()
                    .map(f -> new RemoteFolder(f.name(), f.path(), f.isDirectory()))
                    .collect(Collectors.toList());
                    
            } catch (Exception e) {
                throw new RuntimeException("Failed to list folders: " + e.getMessage(), e);
            }
        }, executor);
    }
    
    @Override
    public CompletableFuture<Boolean> fileExists(
        SmbConnection connection,
        String password,
        String remotePath
    ) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                ensureClient(connection, password);
                return smbClient.fileExists(connection.getHost(), connection.getShare(), remotePath);
            } catch (Exception e) {
                throw new RuntimeException("Failed to check file existence: " + e.getMessage(), e);
            }
        }, executor);
    }
    
    @Override
    public CompletableFuture<Void> createDirectory(
        SmbConnection connection,
        String password,
        String remotePath
    ) {
        return CompletableFuture.runAsync(() -> {
            try {
                ensureClient(connection, password);
                smbClient.createFolder(connection.getHost(), connection.getShare(), remotePath);
            } catch (Exception e) {
                throw new RuntimeException("Failed to create directory: " + e.getMessage(), e);
            }
        }, executor);
    }
    
    @Override
    public CompletableFuture<CopyResult> copyFile(
        SmbConnection connection,
        String password,
        InputStream inputStream,
        String remotePath,
        long fileSize,
        ProgressCallback progressCallback
    ) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                ensureClient(connection, password);
                
                // Create output stream for remote file
                try (var outputStream = smbClient.createFile(connection.getHost(), connection.getShare(), remotePath)) {
                    byte[] buffer = new byte[8192];
                    long totalBytesRead = 0;
                    int bytesRead;
                    
                    while ((bytesRead = inputStream.read(buffer)) != -1) {
                        outputStream.write(buffer, 0, bytesRead);
                        totalBytesRead += bytesRead;
                        
                        if (progressCallback != null) {
                            progressCallback.onProgress(totalBytesRead, fileSize);
                        }
                    }
                    
                    outputStream.flush();
                    return new CopyResult(true, totalBytesRead, null);
                }
            } catch (Exception e) {
                return new CopyResult(false, 0, "Failed to copy file: " + e.getMessage());
            }
        }, executor);
    }
    
    
    private void ensureClient(SmbConnection connection, String password) throws Exception {
        if (smbClient == null) {
            smbClient = new SmbClient(
                connection.getHost(),
                connection.getShare(),
                connection.getUsername(),
                password,
                connection.getDomain()
            );
        }
    }
    
    public void close() {
        smbClient = null;
    }
}
