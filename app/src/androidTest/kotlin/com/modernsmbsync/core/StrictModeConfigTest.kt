package com.modernsmbsync.core

import android.os.StrictMode
import android.os.strictmode.DiskWriteViolation
import android.os.strictmode.Violation
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 28)
class StrictModeConfigTest {
    @Test
    fun diskWriteOnMainThreadIsReported() {
        val violations = CopyOnWriteArrayList<Violation>()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.cacheDir, "strictmode-probe")

        instrumentation.runOnMainSync {
            val previousThread = StrictMode.getThreadPolicy()
            val previousVm = StrictMode.getVmPolicy()
            try {
                StrictModeConfig.install { violations += it }
                file.writeText("probe")
            } finally {
                StrictMode.setThreadPolicy(previousThread)
                StrictMode.setVmPolicy(previousVm)
            }
        }
        file.delete()

        assertTrue("$violations", violations.any { it is DiskWriteViolation })
    }
}
