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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 28)
class StrictModeConfigTest {
    @Test
    fun diskWriteOnMainThreadIsReported() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.cacheDir, "strictmode-probe")
        val reported = CountDownLatch(1)
        lateinit var previousThread: StrictMode.ThreadPolicy
        lateinit var previousVm: StrictMode.VmPolicy

        instrumentation.runOnMainSync {
            previousThread = StrictMode.getThreadPolicy()
            previousVm = StrictMode.getVmPolicy()
            StrictModeConfig.install { violation: Violation ->
                if (violation is DiskWriteViolation) reported.countDown()
            }
            file.writeText("probe")
        }
        // Main-thread violations are delivered after the current looper message completes.
        val delivered = reported.await(5, TimeUnit.SECONDS)
        instrumentation.runOnMainSync {
            StrictMode.setThreadPolicy(previousThread)
            StrictMode.setVmPolicy(previousVm)
        }
        file.delete()

        assertTrue(delivered)
    }
}
