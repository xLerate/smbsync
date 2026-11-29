package com.modernsmbsync.service;

import com.modernsmbsync.data.model.CopyOperation;
import java.util.concurrent.CompletableFuture;

/**
 * Interface for the copy worker that executes the actual file copy logic.
 * Validates pre-conditions, copies files, and handles errors with structured logging.
 */
public interface CopyWorkerInterface {
    
    /**
     * Validation error types for pre-operation checks.
     */
    enum ValidationError {
        NETWORK_UNAVAILABLE("Network connection not available"),
        LOCAL_FOLDER_NOT_ACCESSIBLE("Local folder cannot be accessed"),
        LOCAL_FOLDER_EMPTY("Local folder contains no files"),
        SMB_CONNECTION_FAILED("Cannot connect to SMB server"),
        REMOTE_FOLDER_NOT_ACCESSIBLE("Remote folder cannot be accessed"),
        INSUFFICIENT_DISK_SPACE("Insufficient disk space on remote server");
        
        private final String message;
        
        ValidationError(String message) {
            this.message = message;
        }
        
        public String getMessage() {
            return message;
        }
    }
    
    /**
     * Validates all pre-conditions before starting copy operation.
     * Checks network, local folder, SMB connection, and remote folder.
     * 
     * @param operation The copy operation to validate
     * @return CompletableFuture with ValidationError if failed, null if all checks passed
     */
    CompletableFuture<ValidationError> validatePreConditions(CopyOperation operation);
    
    /**
     * Executes the complete copy operation.
     * Iterates through all files, copies them, handles errors, and updates progress.
     * 
     * @param operation The copy operation to execute
     * @param progressCallback Callback for progress updates (filesCompleted, totalFiles, currentFile)
     * @return CompletableFuture that completes when operation finishes
     */
    CompletableFuture<Void> executeCopyOperation(
        CopyOperation operation, 
        ProgressCallback progressCallback
    );
    
    /**
     * Callback interface for progress updates during copy operation.
     */
    interface ProgressCallback {
        void onProgress(int filesCompleted, int totalFiles, String currentFile);
    }
}
