package com.modernsmbsync.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager

class CopyService : Service() {
    lateinit var wakeLock: WakeLockHolder
        private set

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wakeLock = WakeLockHolder(getSystemService(PowerManager::class.java))
    }

    companion object {
        const val EXTRA_OPERATION_ID = "com.modernsmbsync.extra.OPERATION_ID"

        @Volatile
        var current: CopyService? = null
            private set

        fun start(context: Context, operationId: String) = Unit
    }
}
