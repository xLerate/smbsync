package com.modernsmbsync.service;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

import com.modernsmbsync.data.model.CopyOperation;
import com.modernsmbsync.data.model.OperationSummary;
import com.modernsmbsync.repository.ConfigRepository;
import com.modernsmbsync.repository.LocalFileRepository;
import com.modernsmbsync.repository.LogRepository;
import com.modernsmbsync.repository.SmbRepository;

/**
 * Foreground service that executes file copy operations.
 * Runs in unattended mode with wake lock and persistent notification.
 */
public class CopyService extends Service {
    
    public static final String ACTION_START_COPY = "com.modernsmbsync.action.START_COPY";
    public static final String ACTION_CANCEL_COPY = "com.modernsmbsync.action.CANCEL_COPY";
    public static final String EXTRA_OPERATION_ID = "operation_id";
    
    private static final long WAKE_LOCK_TIMEOUT_MS = 3 * 60 * 60 * 1000L; // 3 hours max
    
    private final IBinder binder = new CopyServiceBinder();
    
    private WakeLockManagerInterface wakeLockManager;
    private NotificationManagerInterface notificationManager;
    private CopyWorkerInterface copyWorker;
    private CopyOperation currentOperation;
    
    @Override
    public void onCreate() {
        super.onCreate();
        
        wakeLockManager = new WakeLockManagerImpl(this);
        notificationManager = new NotificationManagerImpl(this);
        
        // Create notification channel
        notificationManager.createNotificationChannel();
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            return START_NOT_STICKY;
        }
        
        String action = intent.getAction();
        
        if (ACTION_START_COPY.equals(action)) {
            String operationId = intent.getStringExtra(EXTRA_OPERATION_ID);
            
            // TODO: Reconstruct CopyOperation from operationId or pass via binder
            // For now, this will be called via binder with startCopyOperation()
            
        } else if (ACTION_CANCEL_COPY.equals(action)) {
            cancelCopyOperation();
        }
        
        return START_NOT_STICKY;
    }
    
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }
    
    public void startCopyOperation(CopyOperation operation) {
        this.currentOperation = operation;
        
        // Acquire wake lock
        wakeLockManager.acquire("CopyOperation", WAKE_LOCK_TIMEOUT_MS);
        
        // Start foreground with notification
        startForeground(
            NotificationManagerInterface.NOTIFICATION_ID,
            notificationManager.buildNotification(
                "Starting copy operation",
                "Preparing files..."
            )
        );
        
        // Initialize dependencies (in real implementation, use DI)
        LocalFileRepository localFileRepo = null; // TODO: Inject
        SmbRepository smbRepo = null; // TODO: Inject
        LogRepository logRepo = null; // TODO: Inject
        ConfigRepository configRepo = null; // TODO: Inject
        
        copyWorker = new CopyWorkerImpl(this, localFileRepo, smbRepo, logRepo);
        
        // Execute copy operation
        copyWorker.executeCopyOperation(
            operation,
            (filesCompleted, totalFiles, currentFile) -> {
                // Update notification with progress
                notificationManager.updateProgress(filesCompleted, totalFiles, currentFile);
            }
        ).thenRun(() -> {
            // Operation completed
            onCopyCompleted(true);
        }).exceptionally(throwable -> {
            // Operation failed
            onCopyCompleted(false);
            return null;
        });
    }
    
    public void cancelCopyOperation() {
        if (currentOperation != null) {
            currentOperation.setStatus(CopyOperation.OperationStatus.CANCELLED);
        }
        cleanup();
    }
    
    public CopyOperation getCurrentOperation() {
        return currentOperation;
    }
    
    private void onCopyCompleted(boolean success) {
        String summary = "";
        if (currentOperation != null) {
            summary = String.format(
                "%d copied, %d skipped, %d failed",
                currentOperation.getFilesCompleted(),
                currentOperation.getFilesSkipped(),
                currentOperation.getFilesFailed()
            );
        }
        
        notificationManager.showCompletion(success, summary);
        cleanup();
    }
    
    private void cleanup() {
        // Release wake lock
        if (wakeLockManager.isHeld()) {
            wakeLockManager.release();
        }
        
        // Stop foreground service
        stopForeground(STOP_FOREGROUND_DETACH);
        stopSelf();
    }
    
    @Override
    public void onDestroy() {
        super.onDestroy();
        
        // Ensure wake lock is released
        if (wakeLockManager != null && wakeLockManager.isHeld()) {
            wakeLockManager.release();
        }
    }
    
    /**
     * Callback interface for progress updates.
     */
    public interface ProgressCallback {
        void onProgress(int percent, String fileName);
        void onComplete(OperationSummary operationSummary);
        void onError(String error);
    }
    
    /**
     * Binder for binding to this service from ViewModels.
     */
    public class CopyServiceBinder extends Binder {
        private ProgressCallback progressCallback;
        
        public CopyService getService() {
            return CopyService.this;
        }
        
        public void setProgressCallback(ProgressCallback callback) {
            this.progressCallback = callback;
        }
        
        public CopyOperation getCurrentOperation() {
            return currentOperation;
        }
        
        void notifyProgress(int percent, String fileName) {
            if (progressCallback != null) {
                progressCallback.onProgress(percent, fileName);
            }
        }
        
        void notifyComplete(OperationSummary summary) {
            if (progressCallback != null) {
                progressCallback.onComplete(summary);
            }
        }
        
        void notifyError(String error) {
            if (progressCallback != null) {
                progressCallback.onError(error);
            }
        }
    }
}
