package com.modernsmbsync.service

import android.os.PowerManager

class WakeLockHolder(private val powerManager: PowerManager) {
    val isHeld: Boolean get() = false

    suspend fun <T> withWakeLock(block: suspend () -> T): T = block()

    companion object {
        const val TAG = "ModernSmbSync:copy"
    }
}
