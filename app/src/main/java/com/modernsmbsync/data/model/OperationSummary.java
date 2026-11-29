package com.modernsmbsync.data.model;

import java.time.Duration;

public record OperationSummary(
    int filesCompleted,
    int filesSkipped,
    int filesFailed,
    long bytesTransferred,
    Duration totalDuration
) {
    public int getTotalFiles() {
        return filesCompleted + filesSkipped + filesFailed;
    }
    
    public String getFormattedDuration() {
        long seconds = totalDuration.getSeconds();
        if (seconds < 60) {
            return seconds + "s";
        } else if (seconds < 3600) {
            return (seconds / 60) + "m " + (seconds % 60) + "s";
        } else {
            return (seconds / 3600) + "h " + ((seconds % 3600) / 60) + "m";
        }
    }
    
    public String getFormattedBytes() {
        if (bytesTransferred < 1024) {
            return bytesTransferred + " B";
        } else if (bytesTransferred < 1024 * 1024) {
            return String.format("%.2f KB", bytesTransferred / 1024.0);
        } else if (bytesTransferred < 1024 * 1024 * 1024) {
            return String.format("%.2f MB", bytesTransferred / (1024.0 * 1024));
        } else {
            return String.format("%.2f GB", bytesTransferred / (1024.0 * 1024 * 1024));
        }
    }
}
