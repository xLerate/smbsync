package com.modernsmbsync.data.model;

import java.time.Instant;

public record OperationLog(
    String operationId,
    Instant timestamp,
    LogSeverity severity,
    String filePath,
    String action,
    String reason
) {
    public OperationLog {
        if (operationId == null || operationId.isEmpty()) {
            throw new IllegalArgumentException("Operation ID required");
        }
        if (timestamp == null) {
            timestamp = Instant.now();
        }
        if (severity == null) {
            throw new IllegalArgumentException("Severity required");
        }
        if (action == null || action.isEmpty()) {
            throw new IllegalArgumentException("Action required");
        }
        if (reason == null || reason.isEmpty()) {
            throw new IllegalArgumentException("Reason required");
        }
    }
}
