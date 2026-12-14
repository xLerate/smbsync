package com.modernsmbsync.service

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.modernsmbsync.AppContainer
import com.modernsmbsync.MainActivity
import com.modernsmbsync.ModernSmbSyncApp
import com.modernsmbsync.domain.model.LocalFolder
import com.modernsmbsync.domain.model.LogSeverity
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.model.SmbConnection
import com.modernsmbsync.fakes.FakeCredentialRepository
import com.modernsmbsync.fakes.FakeLocalFileRepository
import com.modernsmbsync.fakes.FakeLogRepository
import com.modernsmbsync.fakes.FakeNetworkMonitor
import com.modernsmbsync.fakes.FakeOperationRepository
import com.modernsmbsync.fakes.FakeSettingsRepository
import com.modernsmbsync.fakes.FakeSmbGateway
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The real CopyEngine runs against fakes; uploads block on [gate] so the test controls the timing. */
@RunWith(AndroidJUnit4::class)
class CopyServiceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<ModernSmbSyncApp>()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val original = app.container
    private val logs = FakeLogRepository()
    private val operations = FakeOperationRepository(logs)
    private val uploadStarted = CountDownLatch(1)
    private val gate = CountDownLatch(1)
    private val gateway = FakeSmbGateway(PASSWORD).apply {
        beforeUpload = {
            uploadStarted.countDown()
            gate.await(GATE_TIMEOUT_S, TimeUnit.SECONDS)
        }
    }
    private lateinit var container: AppContainer
    private var activity: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        val local = FakeLocalFileRepository().apply {
            addTree(TREE, mapOf("a.jpg" to "a".repeat(FILE_SIZE), "2024/b.jpg" to "b".repeat(FILE_SIZE)))
            grant(TREE)
        }
        container = AppContainer(
            app,
            settingsRepository = FakeSettingsRepository(
                LocalFolder(TREE, "Photos"),
                SmbConnection("nas", "share", "", "user", "backup"),
            ),
            credentialRepository = FakeCredentialRepository(PASSWORD),
            smbGateway = gateway,
            networkMonitor = FakeNetworkMonitor(),
            localFileRepository = local,
            operationRepository = operations,
            logRepository = logs,
        )
        app.container = container
        manager.cancelAll()
        // A dataSync service may only be started while the app is in the foreground (API 31+).
        activity = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun tearDown() {
        gate.countDown()
        awaitUntil { CopyService.current == null }
        activity?.close()
        app.container = original
        manager.cancelAll()
    }

    @Test
    fun runsInTheForegroundHoldsTheWakeLockAndPostsTheCompletion() {
        val service = startAndAwaitUpload("op-1")

        assertTrue(isForeground())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, service.foregroundServiceType)
        }
        assertTrue(service.wakeLock.isHeld)

        gate.countDown()
        awaitUntil { CopyService.current == null }

        assertEquals(OperationStatus.COMPLETED, container.copyStateHolder.lastResult.value?.status)
        assertFalse(container.copyStateHolder.isRunning.value)
        assertFalse(service.wakeLock.isHeld)
        val text = completionText()
        assertTrue(text, text.startsWith("Copy complete: copied 2, skipped 0"))
    }

    @Test
    fun aSecondStartIsIgnoredAndStartsAreNotSticky() {
        val service = startAndAwaitUpload("op-1")

        CopyService.start(app, "op-2")
        var result = -1
        instrumentation.runOnMainSync {
            result = service.onStartCommand(
                Intent(app, CopyService::class.java).putExtra(CopyService.EXTRA_OPERATION_ID, "op-3"),
                0,
                UNUSED_START_ID,
            )
        }
        assertEquals(Service.START_NOT_STICKY, result)

        gate.countDown()
        awaitUntil { CopyService.current == null }

        assertEquals("op-1", container.copyStateHolder.lastResult.value?.id)
        assertNull(operations.get("op-2"))
        assertNull(operations.get("op-3"))
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun theAndroidTimeLimitInterruptsTheCopy() {
        gateway.chunkDelayMs = SLOW_CHUNK_MS
        val service = startAndAwaitUpload("op-1")

        instrumentation.runOnMainSync { service.onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) }
        gate.countDown()
        awaitUntil { CopyService.current == null }

        assertEquals(OperationStatus.INTERRUPTED, operations.get("op-1")?.status)
        assertTrue(
            logs.all.any { it.severity == LogSeverity.CRITICAL && it.message.contains("Android time limit reached") },
        )
        assertFalse(service.wakeLock.isHeld)
        assertEquals("Copy was interrupted. Tap to review.", completionText())
    }

    private fun startAndAwaitUpload(operationId: String): CopyService {
        CopyService.start(app, operationId)
        assertTrue("upload did not start", uploadStarted.await(GATE_TIMEOUT_S, TimeUnit.SECONDS))
        return checkNotNull(CopyService.current) { "service is not running" }
    }

    @Suppress("DEPRECATION")
    private fun isForeground(): Boolean = app.getSystemService(ActivityManager::class.java)
        .getRunningServices(Int.MAX_VALUE)
        .any { it.service.className == CopyService::class.java.name && it.foreground }

    private fun completionText(): String {
        awaitUntil { manager.activeNotifications.any { it.id == CopyNotifications.COMPLETION_ID } }
        val n = manager.activeNotifications.single { it.id == CopyNotifications.COMPLETION_ID }.notification
        return n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    }

    private fun awaitUntil(timeoutMs: Long = AWAIT_TIMEOUT_MS, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { "condition not met within $timeoutMs ms" }
            SystemClock.sleep(POLL_MS)
        }
    }

    private companion object {
        const val TREE = "content://tree/photos"
        const val PASSWORD = "secret"
        const val FILE_SIZE = 256 * 1024
        const val GATE_TIMEOUT_S = 20L
        const val AWAIT_TIMEOUT_MS = 20_000L
        const val POLL_MS = 20L
        const val SLOW_CHUNK_MS = 200L
        const val UNUSED_START_ID = 99
    }
}
