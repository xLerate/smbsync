package com.modernsmbsync.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.modernsmbsync.MainActivity;

/**
 * Implementation of notification management for copy operations.
 * Creates and updates foreground service notifications with progress.
 */
public class NotificationManagerImpl implements NotificationManagerInterface {
    
    private final Context context;
    private final NotificationManager notificationManager;
    
    public NotificationManagerImpl(Context context) {
        this.context = context;
        this.notificationManager = (NotificationManager) 
            context.getSystemService(Context.NOTIFICATION_SERVICE);
    }
    
    @Override
    public void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "File Copy Operations",
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Shows progress of SMB file copy operations");
            channel.setShowBadge(false);
            notificationManager.createNotificationChannel(channel);
        }
    }
    
    @Override
    public Notification buildNotification(String title, String message) {
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context,
            0,
            new Intent(context, MainActivity.class),
            PendingIntent.FLAG_IMMUTABLE
        );
        
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
        }
        
        return builder
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build();
    }
    
    @Override
    public void updateProgress(int filesCompleted, int totalFiles, String currentFile) {
        String title = String.format("Copying Files (%d/%d)", filesCompleted, totalFiles);
        String message = currentFile != null ? currentFile : "Processing...";
        
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
        }
        
        Notification notification = builder
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(totalFiles, filesCompleted, false)
            .setOngoing(true)
            .build();
            
        notificationManager.notify(NOTIFICATION_ID, notification);
    }
    
    @Override
    public void showCompletion(boolean success, String summary) {
        String title = success ? "Copy Completed" : "Copy Failed";
        
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(context, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
        }
        
        Notification notification = builder
            .setContentTitle(title)
            .setContentText(summary)
            .setSmallIcon(success ? 
                android.R.drawable.stat_sys_download_done : 
                android.R.drawable.stat_notify_error)
            .setOngoing(false)
            .setAutoCancel(true)
            .build();
            
        notificationManager.notify(NOTIFICATION_ID, notification);
    }
    
    @Override
    public void cancel() {
        notificationManager.cancel(NOTIFICATION_ID);
    }
}
