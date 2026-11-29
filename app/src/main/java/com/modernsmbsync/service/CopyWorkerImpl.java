package com.modernsmbsync.service;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;

import com.modernsmbsync.data.model.CopyOperation;
import com.modernsmbsync.data.model.FileItem;
import com.modernsmbsync.data.model.LogSeverity;
import com.modernsmbsync.data.model.SmbConnection;
import com.modernsmbsync.repository.LocalFileRepository;
import com.modernsmbsync.repository.LogRepository;
import com.modernsmbsync.repository.SmbRepository;
import com.modernsmbsync.util.RetryPolicy;

import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

/**
 * Implementation of copy worker that executes file copy operations.
 * Handles validation, file iteration, error handling, and logging.
 */
public class CopyWorkerImpl implements CopyWorkerInterface {
    
    private final Context context;
    private final LocalFileRepository localFileRepo;
    private final SmbRepository smbRepo;
    private final LogRepository logRepo;
    private final RetryPolicy retryPolicy;
    
    public CopyWorkerImpl(
        Context context,
        LocalFileRepository localFileRepo,
        SmbRepository smbRepo,
        LogRepository logRepo
    ) {
        this.context = context;
        this.localFileRepo = localFileRepo;
        this.smbRepo = smbRepo;
        this.logRepo = logRepo;
        this.retryPolicy = new RetryPolicy(logRepo);
    }
    
    @Override
    public CompletableFuture<ValidationError> validatePreConditions(CopyOperation operation) {
        return CompletableFuture.supplyAsync(() -> {
            // Check network connectivity
            if (!isNetworkAvailable()) {
                return ValidationError.NETWORK_UNAVAILABLE;
            }
            
            // Check local folder accessibility
            Uri localUri = Uri.parse(operation.getSource().uri());
            try {
                int fileCount = localFileRepo.getFileCount(localUri).join();
                if (fileCount == 0) {
                    return ValidationError.LOCAL_FOLDER_EMPTY;
                }
            } catch (Exception e) {
                logRepo.log(
                    operation.getOperationId(),
                    LogSeverity.CRITICAL,
                    null,
                    "validation_failed",
                    "Local folder not accessible: " + e.getMessage()
                );
                return ValidationError.LOCAL_FOLDER_NOT_ACCESSIBLE;
            }
            
            // All validations passed
            return null;
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<Void> executeCopyOperation(
        CopyOperation operation,
        ProgressCallback progressCallback
    ) {
        return CompletableFuture.runAsync(() -> {
            String opId = operation.getOperationId();
            List<FileItem> files = operation.getFiles();
            SmbConnection destination = operation.getDestination();
            
            logRepo.log(opId, LogSeverity.INFO, null, "operation_started",
                String.format("Starting copy of %d files", files.size()));
            
            operation.setStatus(CopyOperation.OperationStatus.RUNNING);
            
            int completed = 0;
            String smbPassword = ""; // TODO: Get from KeystoreManager via ConfigRepository
            
            for (FileItem file : files) {
                if (operation.getStatus() == CopyOperation.OperationStatus.CANCELLED) {
                    logRepo.log(opId, LogSeverity.WARNING, null, "operation_cancelled",
                        "Operation cancelled by user");
                    break;
                }
                
                try {
                    copySingleFile(operation, file, smbPassword, progressCallback);
                    completed++;
                    operation.incrementCompleted();
                    
                } catch (Exception e) {
                    operation.incrementFailed();
                    logRepo.log(opId, LogSeverity.ERROR, file.relativePath(),
                        "file_failed", e.getMessage());
                }
                
                if (progressCallback != null) {
                    progressCallback.onProgress(completed, files.size(), file.fileName());
                }
            }
            
            operation.setStatus(CopyOperation.OperationStatus.COMPLETED);
            logRepo.log(opId, LogSeverity.INFO, null, "operation_completed",
                String.format("Completed: %d, Skipped: %d, Failed: %d",
                    operation.getFilesCompleted(),
                    operation.getFilesSkipped(),
                    operation.getFilesFailed()));
                    
        }, Executors.newCachedThreadPool());
    }
    
    private void copySingleFile(
        CopyOperation operation,
        FileItem file,
        String smbPassword,
        ProgressCallback progressCallback
    ) throws Exception {
        String opId = operation.getOperationId();
        SmbConnection destination = operation.getDestination();
        
        // Build remote path with subfolder structure preserved
        String remotePath = destination.remotePath() + "/" + file.relativePath();
        
        // Check if file exists on remote (skip-existing strategy)
        boolean exists = smbRepo.fileExists(destination, smbPassword, remotePath).join();
        if (exists) {
            operation.incrementSkipped();
            logRepo.log(opId, LogSeverity.INFO, file.relativePath(),
                "file_skipped", "File already exists on remote");
            return;
        }
        
        // Ensure parent directory exists
        String parentDir = getParentDirectory(remotePath);
        if (parentDir != null && !parentDir.isEmpty()) {
            smbRepo.createDirectory(destination, smbPassword, parentDir).join();
        }
        
        // Sanitize filename for SMB/Windows compatibility
        String sanitizedPath = sanitizeFilename(remotePath);
        if (!sanitizedPath.equals(remotePath)) {
            logRepo.log(opId, LogSeverity.WARNING, file.relativePath(),
                "filename_sanitized",
                String.format("Renamed: %s → %s", remotePath, sanitizedPath));
        }
        final String finalRemotePath = sanitizedPath;
        
        // Copy file with retry logic
        retryPolicy.executeWithRetry(opId, () -> {
            // Construct file URI from source folder + relative path
            String sourceUri = operation.getSource().uri();
            String fileUriString = sourceUri + "/" + file.relativePath();
            Uri fileUri = Uri.parse(fileUriString);
            try (InputStream inputStream = localFileRepo.openFileInputStream(fileUri).join()) {
                
                SmbRepository.CopyResult result = smbRepo.copyFile(
                    destination,
                    smbPassword,
                    inputStream,
                    finalRemotePath,
                    file.sizeBytes(),
                    (bytesTransferred, totalBytes) -> {
                        // Progress callback for individual file
                    }
                ).join();
                
                if (result.success()) {
                    operation.addBytesTransferred(result.bytesCopied());
                    logRepo.log(opId, LogSeverity.INFO, file.relativePath(),
                        "file_copied",
                        String.format("Copied %d bytes", result.bytesCopied()));
                } else {
                    throw new RuntimeException(result.errorMessage());
                }
                
                return null;
            }
        }).join();
    }
    
    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) 
            context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
        return activeNetwork != null && activeNetwork.isConnectedOrConnecting();
    }
    
    private String getParentDirectory(String path) {
        int lastSlash = path.lastIndexOf('/');
        if (lastSlash > 0) {
            return path.substring(0, lastSlash);
        }
        return null;
    }
    
    private String sanitizeFilename(String filename) {
        // Replace Windows/SMB invalid characters with underscores
        return filename.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
