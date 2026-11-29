package com.modernsmbsync.service;

import android.content.Context;
import android.os.PowerManager;

/**
 * Implementation of wake lock management using Android PowerManager.
 * Uses partial wake lock to keep CPU running while allowing screen to sleep.
 */
public class WakeLockManagerImpl implements WakeLockManagerInterface {
    
    private final PowerManager powerManager;
    private PowerManager.WakeLock wakeLock;
    
    public WakeLockManagerImpl(Context context) {
        this.powerManager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
    }
    
    @Override
    public void acquire(String tag, long timeoutMs) {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ModernSMBSync::" + tag
        );
        
        wakeLock.acquire(timeoutMs);
    }
    
    @Override
    public void release() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
            wakeLock = null;
        }
    }
    
    @Override
    public boolean isHeld() {
        return wakeLock != null && wakeLock.isHeld();
    }
}
