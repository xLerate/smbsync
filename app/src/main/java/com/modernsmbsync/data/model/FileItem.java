package com.modernsmbsync.data.model;

public record FileItem(
    String relativePath,
    String fileName,
    long sizeBytes,
    FileStatus status,
    String failureReason
) {
    public enum FileStatus {
        PENDING, IN_PROGRESS, COMPLETED, SKIPPED, FAILED
    }
    
    public FileItem {
        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException("File name required");
        }
        if (sizeBytes < 0) {
            throw new IllegalArgumentException("Size cannot be negative");
        }
        if (status == null) {
            status = FileStatus.PENDING;
        }
    }
    
    public FileItem withStatus(FileStatus newStatus, String reason) {
        return new FileItem(relativePath, fileName, sizeBytes, newStatus, reason);
    }
    
    public boolean isCompleted() {
        return status == FileStatus.COMPLETED || status == FileStatus.SKIPPED;
    }
}
