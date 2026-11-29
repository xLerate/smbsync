package com.modernsmbsync.data.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

public class CopyOperation {
    private final String operationId;
    private final LocalFolder source;
    private final SmbConnection destination;
    private final List<FileItem> files;
    private final Instant startTime;
    
    private OperationStatus status;
    private int filesCompleted;
    private int filesSkipped;
    private int filesFailed;
    private long bytesTransferred;
    private Instant endTime;
    private boolean wakeLockHeld;
    private int retryCount;
    
    public enum OperationStatus {
        PENDING, RUNNING, COMPLETED, FAILED, CANCELLED
    }
    
    public CopyOperation(LocalFolder source, SmbConnection destination, List<FileItem> files) {
        this.operationId = UUID.randomUUID().toString();
        this.source = source;
        this.destination = destination;
        this.files = new CopyOnWriteArrayList<>(files);
        this.startTime = Instant.now();
        this.status = OperationStatus.PENDING;
        this.filesCompleted = 0;
        this.filesSkipped = 0;
        this.filesFailed = 0;
        this.bytesTransferred = 0L;
        this.wakeLockHeld = false;
        this.retryCount = 0;
    }
    
    public void incrementCompleted() {
        filesCompleted++;
    }
    
    public void incrementSkipped() {
        filesSkipped++;
    }
    
    public void incrementFailed() {
        filesFailed++;
    }
    
    public void addBytesTransferred(long bytes) {
        bytesTransferred += bytes;
    }
    
    public int getProgressPercent() {
        int total = files.size();
        if (total == 0) return 100;
        int processed = filesCompleted + filesSkipped + filesFailed;
        return (int) ((processed * 100.0) / total);
    }
    
    public OperationSummary getSummary() {
        return new OperationSummary(
            filesCompleted, filesSkipped, filesFailed,
            bytesTransferred, 
            Duration.between(startTime, endTime != null ? endTime : Instant.now())
        );
    }
    
    public String getOperationId() { return operationId; }
    public LocalFolder getSource() { return source; }
    public SmbConnection getDestination() { return destination; }
    public List<FileItem> getFiles() { return files; }
    public OperationStatus getStatus() { return status; }
    public Instant getStartTime() { return startTime; }
    public int getFilesCompleted() { return filesCompleted; }
    public int getFilesSkipped() { return filesSkipped; }
    public int getFilesFailed() { return filesFailed; }
    public long getBytesTransferred() { return bytesTransferred; }
    public Instant getEndTime() { return endTime; }
    public boolean isWakeLockHeld() { return wakeLockHeld; }
    public int getRetryCount() { return retryCount; }
    
    public void setStatus(OperationStatus status) { 
        this.status = status;
        if (status == OperationStatus.COMPLETED || status == OperationStatus.FAILED || status == OperationStatus.CANCELLED) {
            this.endTime = Instant.now();
        }
    }
    
    public void setWakeLockHeld(boolean held) {
        this.wakeLockHeld = held;
    }
    
    public void incrementRetryCount() {
        this.retryCount++;
    }
}
