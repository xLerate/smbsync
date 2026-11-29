package com.modernsmbsync.service;

import android.app.Notification;

/**
 * Interface for managing foreground service notifications.
 * Handles notification creation, updates, and channel management.
 */
public interface NotificationManagerInterface {
    
    String CHANNEL_ID = "copy_operation_channel";
    int NOTIFICATION_ID = 1001;
    
    /**
     * Creates the notification channel (required for Android 8.0+).
     * Should be called once during app initialization.
     */
    void createNotificationChannel();
    
    /**
     * Builds the initial notification for foreground service.
     * 
     * @param title Notification title
     * @param message Notification message
     * @return Notification object for startForeground()
     */
    Notification buildNotification(String title, String message);
    
    /**
     * Updates the notification with progress information.
     * 
     * @param filesCompleted Number of files completed
     * @param totalFiles Total number of files to copy
     * @param currentFile Current file being copied (nullable)
     */
    void updateProgress(int filesCompleted, int totalFiles, String currentFile);
    
    /**
     * Updates notification when operation completes.
     * 
     * @param success true if operation completed successfully
     * @param summary Summary message (e.g., "10 files copied")
     */
    void showCompletion(boolean success, String summary);
    
    /**
     * Cancels/dismisses the notification.
     */
    void cancel();
}
