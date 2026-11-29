package com.modernsmbsync.repository;

import com.modernsmbsync.data.model.LogSeverity;
import com.modernsmbsync.data.model.OperationLog;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public interface LogRepository {
    
    CompletableFuture<Void> log(
        String operationId,
        LogSeverity severity,
        String filePath,
        String action,
        String reason
    );
    
    CompletableFuture<List<OperationLog>> getLogsForOperation(String operationId);
    
    CompletableFuture<List<OperationLog>> getLogsBySeverity(String operationId, LogSeverity severity);
    
    CompletableFuture<List<OperationLog>> getRecentLogs(int limit);
    
    CompletableFuture<Map<LogSeverity, Integer>> getLogCounts(String operationId);
    
    CompletableFuture<String> exportToCsv(String operationId);
    
    CompletableFuture<Void> deleteOldLogs(int daysToKeep);
    
    CompletableFuture<Void> deleteAllLogs();
}
