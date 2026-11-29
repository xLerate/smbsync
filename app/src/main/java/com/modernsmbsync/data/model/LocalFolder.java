package com.modernsmbsync.data.model;

public record LocalFolder(
    String uri,
    String displayPath,
    int fileCount,
    long totalSizeBytes
) {
    public LocalFolder {
        if (uri == null || uri.isEmpty()) {
            throw new IllegalArgumentException("URI cannot be null or empty");
        }
        if (fileCount < 0) {
            throw new IllegalArgumentException("File count cannot be negative");
        }
        if (totalSizeBytes < 0) {
            throw new IllegalArgumentException("Total size cannot be negative");
        }
    }
    
    public static LocalFolder empty() {
        return new LocalFolder("", "Not selected", 0, 0L);
    }
}
