package com.modernsmbsync.service;

import com.modernsmbsync.data.model.CopyOperation;

/**
 * Interface for the foreground copy service.
 * Manages the Android Service lifecycle for unattended file copy operations.
 */
public interface CopyServiceInterface {
    
    String ACTION_START_COPY = "com.modernsmbsync.action.START_COPY";
    String ACTION_CANCEL_COPY = "com.modernsmbsync.action.CANCEL_COPY";
    
    String EXTRA_OPERATION_ID = "operation_id";
    
    /**
     * Starts the copy operation in foreground mode.
     * 
     * @param operation The copy operation to execute
     */
    void startCopyOperation(CopyOperation operation);
    
    /**
     * Cancels the currently running copy operation.
     */
    void cancelCopyOperation();
    
    /**
     * Gets the current operation status.
     * 
     * @return Current CopyOperation instance, null if no operation running
     */
    CopyOperation getCurrentOperation();
}
