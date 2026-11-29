package com.modernsmbsync.service;

/**
 * Interface for managing wake locks during copy operations.
 * Ensures device CPU stays awake while copying files, even when screen is off.
 */
public interface WakeLockManagerInterface {
    
    /**
     * Acquires a partial wake lock for the copy operation.
     * Partial wake lock keeps CPU running but allows screen to turn off.
     * 
     * @param tag Unique identifier for this wake lock
     * @param timeoutMs Maximum time to hold wake lock (failsafe)
     */
    void acquire(String tag, long timeoutMs);
    
    /**
     * Releases the wake lock if currently held.
     * Should be called in finally block to ensure release even on errors.
     */
    void release();
    
    /**
     * Checks if wake lock is currently held.
     * 
     * @return true if wake lock is active, false otherwise
     */
    boolean isHeld();
}
