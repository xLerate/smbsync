package com.modernsmbsync.util;

import com.modernsmbsync.data.model.LogSeverity;
import com.modernsmbsync.repository.LogRepository;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;

public class RetryPolicy {
    
    private static final int MAX_RETRIES = 5;
    private static final long BASE_DELAY_MS = 1000;
    private static final long MAX_DELAY_MS = 60000;
    
    private final LogRepository logRepository;
    
    public RetryPolicy(LogRepository logRepository) {
        this.logRepository = logRepository;
    }
    
    public <T> CompletableFuture<T> executeWithRetry(
        Callable<T> operation, 
        String operationId,
        String context
    ) {
        return CompletableFuture.supplyAsync(() -> {
            int attempt = 0;
            while (attempt < MAX_RETRIES) {
                try {
                    return operation.call();
                } catch (IOException e) {
                    attempt++;
                    if (attempt >= MAX_RETRIES) {
                        logRepository.log(operationId, LogSeverity.ERROR, null, 
                            "failed", "Max retries exceeded for " + context + ": " + e.getMessage());
                        throw new CompletionException(e);
                    }
                    
                    long delay = calculateDelay(attempt);
                    logRepository.log(operationId, LogSeverity.WARNING, null,
                        "retrying", String.format("%s - Attempt %d/%d, waiting %dms", 
                            context, attempt, MAX_RETRIES, delay));
                    
                    try {
                        Thread.sleep(delay);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new CompletionException(ie);
                    }
                } catch (Exception e) {
                    logRepository.log(operationId, LogSeverity.ERROR, null,
                        "failed", context + " failed: " + e.getMessage());
                    throw new CompletionException(e);
                }
            }
            throw new RuntimeException("Retry logic failed for " + context);
        }, Executors.newCachedThreadPool());
    }
    
    public <T> CompletableFuture<T> executeWithRetry(String operationId, Callable<T> operation) {
        return executeWithRetry(operation, operationId, "operation");
    }
    
    private long calculateDelay(int attempt) {
        long exponential = BASE_DELAY_MS * (long) Math.pow(2, attempt - 1);
        long jitter = (long) (exponential * 0.25 * Math.random());
        return Math.min(exponential + jitter, MAX_DELAY_MS);
    }
}
