package com.modernsmbsync.service

import android.os.PowerManager

/** Keeps the CPU awake while a copy runs; the lock is never held outside [withWakeLock]. */
class WakeLockHolder(private val powerManager: PowerManager) {
    private var lock: PowerManager.WakeLock? = null

    val isHeld: Boolean @Synchronized get() = lock?.isHeld == true

    suspend fun <T> withWakeLock(block: suspend () -> T): T {
        val acquired = synchronized(this) {
            powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG).apply {
                setReferenceCounted(false)
                acquire(TIMEOUT_MS)
                lock = this
            }
        }
        try {
            return block()
        } finally {
            synchronized(this) {
                if (acquired.isHeld) acquired.release()
                lock = null
            }
        }
    }

    /** Lets the CPU sleep while the copy is paused (FR-038); [resume] takes the lock again. */
    @Synchronized
    fun pause() {
        lock?.takeIf { it.isHeld }?.release()
    }

    @Synchronized
    fun resume() {
        lock?.takeIf { !it.isHeld }?.acquire(TIMEOUT_MS)
    }

    companion object {
        const val TAG = "ModernSmbSync:copy"

        /** Safety net in case release is never reached; matches the Android 15+ data-sync limit. */
        const val TIMEOUT_MS = 6 * 60 * 60 * 1000L
    }
}
