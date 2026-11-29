package com.modernsmbsync.core

import android.os.Build
import android.os.StrictMode
import android.os.strictmode.Violation

/** Debug-only main-thread I/O and leak detection (SC-011). */
object StrictModeConfig {
    fun install(listener: ((Violation) -> Unit)? = null) {
        val threadPolicy = StrictMode.ThreadPolicy.Builder()
            .detectDiskReads()
            .detectDiskWrites()
            .detectNetwork()
            .penaltyLog()
        if (listener != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            threadPolicy.penaltyListener(Runnable::run) { listener(it) }
        }
        StrictMode.setThreadPolicy(threadPolicy.build())
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .penaltyLog()
                .build(),
        )
    }
}
