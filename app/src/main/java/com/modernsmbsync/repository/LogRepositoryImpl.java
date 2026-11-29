package com.modernsmbsync.repository;

import com.modernsmbsync.data.local.database.dao.OperationLogDao;
import com.modernsmbsync.data.local.database.entity.OperationLogEntity;
import com.modernsmbsync.data.model.LogSeverity;
import com.modernsmbsync.data.model.OperationLog;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Implementation of LogRepository using Room database.
 * Provides structured logging with severity levels and export capabilities.
 */
public class LogRepositoryImpl implements LogRepository {
    
    private final OperationLogDao dao;
    
    public LogRepositoryImpl(OperationLogDao dao) {
        this.dao = dao;
    }
    
    @Override
    public CompletableFuture<Void> log(
        String operationId,
        LogSeverity severity,
        String filePath,
        String action,
        String reason
    ) {
        return CompletableFuture.runAsync(() -> {
            OperationLogEntity entity = new OperationLogEntity(
                operationId,
                severity,
                filePath,
                action,
                reason
            );
            dao.insert(entity);
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<List<OperationLog>> getLogsForOperation(String operationId) {
        return CompletableFuture.supplyAsync(() -> {
            List<OperationLogEntity> entities = dao.getLogsForOperation(operationId);
            return entities.stream()
                .map(OperationLogEntity::toDomainModel)
                .collect(Collectors.toList());
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<List<OperationLog>> getLogsBySeverity(
        String operationId,
        LogSeverity severity
    ) {
        return CompletableFuture.supplyAsync(() -> {
            List<OperationLogEntity> entities = 
                dao.getLogsBySeverity(severity.name(), operationId);
            return entities.stream()
                .map(OperationLogEntity::toDomainModel)
                .collect(Collectors.toList());
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<Map<LogSeverity, Integer>> getLogCounts(String operationId) {
        return CompletableFuture.supplyAsync(() -> {
            List<OperationLogEntity> entities = dao.getLogsForOperation(operationId);
            return entities.stream()
                .collect(Collectors.groupingBy(
                    e -> LogSeverity.valueOf(e.severity),
                    Collectors.collectingAndThen(Collectors.counting(), Long::intValue)
                ));
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<String> exportToCsv(String operationId) {
        return CompletableFuture.supplyAsync(() -> {
            List<OperationLogEntity> entities = dao.getLogsForOperation(operationId);
            
            StringBuilder csv = new StringBuilder();
            csv.append("Timestamp,Severity,FilePath,Action,Reason\n");
            
            for (OperationLogEntity entity : entities) {
                csv.append(String.format("%s,%s,%s,%s,%s\n",
                    Instant.ofEpochMilli(entity.timestamp).toString(),
                    entity.severity,
                    entity.filePath != null ? escapeCsv(entity.filePath) : "",
                    escapeCsv(entity.action),
                    escapeCsv(entity.reason)
                ));
            }
            
            return csv.toString();
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<Void> deleteOldLogs(int daysOld) {
        return CompletableFuture.runAsync(() -> {
            long cutoffTime = Instant.now()
                .minusSeconds(daysOld * 24L * 60 * 60)
                .toEpochMilli();
            dao.deleteOldLogs(cutoffTime);
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<Void> deleteAllLogs() {
        return CompletableFuture.runAsync(() -> {
            dao.deleteAllLogs();
        }, Executors.newCachedThreadPool());
    }
    
    @Override
    public CompletableFuture<List<OperationLog>> getRecentLogs(int limit) {
        return CompletableFuture.supplyAsync(() -> {
            List<OperationLogEntity> entities = dao.getRecentLogs(limit);
            return entities.stream()
                .map(OperationLogEntity::toDomainModel)
                .collect(java.util.stream.Collectors.toList());
        }, Executors.newCachedThreadPool());
    }
    
    private String escapeCsv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
