package com.modernsmbsync

import android.app.Application
import androidx.annotation.VisibleForTesting
import com.modernsmbsync.core.StrictModeConfig
import kotlinx.coroutines.launch

class ModernSmbSyncApp : Application() {
    lateinit var container: AppContainer
        @VisibleForTesting set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) StrictModeConfig.install()
        container = AppContainer(this)
        container.applicationScope.launch { container.interruptedOperationDetector.run() }
    }
}
