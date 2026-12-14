package com.modernsmbsync.service

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.modernsmbsync.MainActivity
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.ui.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.time.Duration

@RunWith(AndroidJUnit4::class)
class CopyNotificationsTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifications = CopyNotifications(context)

    @Before
    fun grantNotificationPermission() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun channelsExistWithTheirImportance() {
        val progress = manager.getNotificationChannel(CopyNotifications.CHANNEL_PROGRESS)
        val result = manager.getNotificationChannel(CopyNotifications.CHANNEL_RESULT)

        assertEquals(NotificationManager.IMPORTANCE_LOW, progress.importance)
        assertNull(progress.sound)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, result.importance)
    }

    @Test
    fun progressShowsFilePositionAndADeterminateBar() {
        val n = notifications.buildProgress(progress())

        assertEquals("Copying 37/120 · Photos/2024/a.jpg · 42%", n.text())
        assertEquals(CopyNotifications.CHANNEL_PROGRESS, n.channelId)
        assertEquals(100, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertEquals(42, n.extras.getInt(Notification.EXTRA_PROGRESS))
        assertFalse(n.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun waitingAndRetryingStates() {
        assertEquals("Waiting for network…", notifications.progressText(progress(CopyPhase.WAITING_FOR_NETWORK)))
        assertEquals("Retrying (2/5)…", notifications.progressText(progress(retryAttempt = 2)))
    }

    @Test
    fun aRunningCopyOffersOnlyPause() {
        val n = notifications.buildProgress(progress())

        val action = n.actions.single()
        assertEquals("Pause", action.title.toString())
        val intent = shadowOf(action.actionIntent).savedIntent
        assertEquals(CopyService.ACTION_PAUSE, intent.action)
        assertEquals(CopyService::class.java.name, intent.component?.className)
    }

    @Test
    fun aPausedCopyShowsItsPositionAndOffersOnlyResume() {
        val n = notifications.buildProgress(progress(CopyPhase.PAUSED))

        assertEquals("Paused · 36 of 120", n.text())
        val action = n.actions.single()
        assertEquals("Resume", action.title.toString())
        assertEquals(CopyService.ACTION_RESUME, shadowOf(action.actionIntent).savedIntent.action)
    }

    @Test
    fun noPauseActionBeforeCopyingStarts() {
        assertNull(notifications.buildProgress(null).actions)
    }

    @Test
    fun stoppedByUserOpensTheSummary() {
        val n = completion(operation(OperationStatus.STOPPED_BY_USER, copied = 3))

        assertEquals("Copy stopped by user. Tap to review.", n.text())
        assertOpensSummary(n)
    }

    @Test
    fun successOpensTheSummary() {
        val n = completion(operation(OperationStatus.COMPLETED, copied = 118, skipped = 2))

        assertEquals("Copy complete: copied 118, skipped 2 · 1.2 GB · 4 min", n.text())
        assertEquals(CopyNotifications.CHANNEL_RESULT, n.channelId)
        assertEquals(R.drawable.ic_notification, n.smallIcon.resId)
        assertOpensSummary(n)
    }

    @Test
    fun partialSuccessUsesTheWarningIcon() {
        val n = completion(operation(OperationStatus.COMPLETED_WITH_ERRORS, copied = 110, skipped = 8, failed = 2))

        assertEquals("Copied 110, skipped 8, failed 2 · 1.2 GB · 4 min", n.text())
        assertEquals(R.drawable.ic_notification_warning, n.smallIcon.resId)
        assertOpensSummary(n)
    }

    @Test
    fun failuresUseTheErrorIcon() {
        val diskFull = completion(operation(OperationStatus.STOPPED_DISK_FULL, copied = 3, failed = 117))
        assertEquals("Copy failed: server disk full", diskFull.text())
        assertEquals(R.drawable.ic_notification_error, diskFull.smallIcon.resId)
        assertOpensSummary(diskFull)

        val allFailed = completion(operation(OperationStatus.COMPLETED_WITH_ERRORS, failed = 120))
        assertEquals("Copy failed: 120 files failed", allFailed.text())
        assertEquals(R.drawable.ic_notification_error, allFailed.smallIcon.resId)
        assertOpensSummary(allFailed)
    }

    @Test
    fun interruptedAsksForReview() {
        val n = completion(operation(OperationStatus.INTERRUPTED, copied = 5))

        assertEquals("Copy was interrupted. Tap to review.", n.text())
        assertOpensSummary(n)
    }

    @Test
    fun nothingIsPostedWhenThePermissionIsDenied() {
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifications.showProgress(progress())
        notifications.showCompletion(operation(OperationStatus.COMPLETED, copied = 1))

        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun progressUpdatesAreThrottledTo500Ms() {
        notifications.showProgress(progress(processed = 1))
        notifications.showProgress(progress(processed = 2))
        notifications.showProgress(progress(processed = 3))
        assertEquals("Copying 2/120 · Photos/2024/a.jpg · 42%", posted().text())

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(499))
        assertEquals("Copying 2/120 · Photos/2024/a.jpg · 42%", posted().text())

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1))
        assertEquals("Copying 4/120 · Photos/2024/a.jpg · 42%", posted().text())
    }

    @Test
    fun completionReplacesProgressUnderItsOwnId() {
        notifications.showProgress(progress())
        notifications.showCompletion(operation(OperationStatus.COMPLETED, copied = 1))

        val shown = shadowOf(manager).activeNotifications.map { it.id }
        assertEquals(listOf(CopyNotifications.COMPLETION_ID), shown)
    }

    private fun completion(operation: CopyOperation): Notification {
        notifications.showCompletion(operation)
        return posted()
    }

    private fun posted(): Notification = shadowOf(manager).allNotifications.single()

    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun assertOpensSummary(n: Notification) {
        val intent = shadowOf(n.contentIntent).savedIntent
        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals(Routes.summary(OP), intent.getStringExtra(CopyNotifications.EXTRA_ROUTE))
    }

    private fun progress(phase: CopyPhase = CopyPhase.COPYING, processed: Int = 36, retryAttempt: Int = 0) =
        CopyProgress(OP, phase, "Photos/2024/a.jpg", processed, 120, 42, 100, 0, null, retryAttempt)

    private fun operation(status: OperationStatus, copied: Int = 0, skipped: Int = 0, failed: Int = 0) = CopyOperation(
        id = OP,
        startedAtEpochMs = START,
        finishedAtEpochMs = START + 4 * 60_000,
        status = status,
        sourceDisplayPath = "Photos",
        targetDisplayPath = "nas/share/backup",
        totalFiles = copied + skipped + failed,
        totalBytes = GB_1_2,
        copiedFiles = copied,
        skippedFiles = skipped,
        failedFiles = failed,
        bytesTransferred = GB_1_2,
    )

    private companion object {
        const val OP = "op-1"
        const val START = 1_700_000_000_000L
        const val GB_1_2 = 1_288_490_189L
    }
}
