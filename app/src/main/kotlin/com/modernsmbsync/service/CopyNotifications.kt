package com.modernsmbsync.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.modernsmbsync.MainActivity
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyPhase
import com.modernsmbsync.domain.model.CopyProgress
import com.modernsmbsync.domain.model.OperationStatus
import com.modernsmbsync.domain.retry.RetryPolicy
import com.modernsmbsync.ui.navigation.Routes
import java.util.Locale

/**
 * Progress and completion notifications (contracts/service-interfaces.md). Texts never contain credentials;
 * posting is skipped silently while POST_NOTIFICATIONS is denied.
 */
class CopyNotifications(context: Context, private val maxAttempts: Int = RetryPolicy().maxAttemptsPerFile) {
    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)
    private val handler = Handler(Looper.getMainLooper())
    private val flush = Runnable { flushPending() }
    private var lastPostedAt = -THROTTLE_MS
    private var pending: CopyProgress? = null
    private var flushScheduled = false
    private var completed = false

    init {
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CHANNEL_PROGRESS, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(this.context.getString(R.string.notification_channel_progress))
                    .setSound(null, null)
                    .build(),
                NotificationChannelCompat.Builder(CHANNEL_RESULT, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName(this.context.getString(R.string.notification_channel_result))
                    .build(),
            ),
        )
    }

    fun progressText(progress: CopyProgress?): String = when (progress?.phase) {
        null, CopyPhase.PREPARING -> context.getString(R.string.notification_preparing)

        CopyPhase.READING_DATES -> context.getString(
            if (progress.datesForFilterOnly) {
                R.string.progress_phase_checking_dates
            } else {
                R.string.notification_reading_dates
            },
            progress.processedFiles,
            progress.totalFiles,
        )

        CopyPhase.SCANNING_REMOTE -> context.getString(R.string.notification_scanning)

        CopyPhase.WAITING_FOR_NETWORK -> context.getString(R.string.notification_waiting)

        CopyPhase.PAUSED -> context.getString(
            R.string.notification_paused,
            progress.processedFiles,
            progress.totalFiles,
        )

        CopyPhase.COPYING -> if (progress.retryAttempt > 0) {
            context.getString(R.string.notification_retrying, progress.retryAttempt, maxAttempts)
        } else {
            context.getString(
                R.string.notification_copying,
                (progress.processedFiles + 1).coerceAtMost(progress.totalFiles),
                progress.totalFiles,
                progress.currentFile.orEmpty(),
                percentOf(progress),
            )
        }

        CopyPhase.FINISHING, CopyPhase.DONE -> context.getString(R.string.notification_finishing)
    }

    fun buildProgress(progress: CopyProgress?): Notification {
        val determinate = progress?.phase == CopyPhase.COPYING
        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(progressText(progress))
            .setProgress(PERCENT, if (determinate) percentOf(checkNotNull(progress)) else 0, !determinate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openRoute(Routes.COPY_PROGRESS))
        // FR-040: Pause/Resume only; Stop needs the confirmation on the progress screen.
        when (progress?.phase) {
            null, CopyPhase.PREPARING, CopyPhase.FINISHING, CopyPhase.DONE -> Unit

            CopyPhase.PAUSED ->
                builder.addAction(
                    0,
                    context.getString(R.string.notification_resume),
                    serviceAction(CopyService.ACTION_RESUME),
                )

            else ->
                builder.addAction(
                    0,
                    context.getString(R.string.notification_pause),
                    serviceAction(CopyService.ACTION_PAUSE),
                )
        }
        return builder.build()
    }

    private fun serviceAction(action: String): PendingIntent = PendingIntent.getService(
        context,
        action.hashCode(),
        Intent(context, CopyService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** At most one update per [THROTTLE_MS]; the newest skipped update is posted when the window ends. */
    @Synchronized
    fun showProgress(progress: CopyProgress) {
        if (completed) return
        pending = progress
        val now = SystemClock.uptimeMillis()
        if (now - lastPostedAt >= THROTTLE_MS) {
            flushPending()
        } else if (!flushScheduled) {
            flushScheduled = true
            handler.postAtTime(flush, lastPostedAt + THROTTLE_MS)
        }
    }

    @Synchronized
    private fun flushPending() {
        handler.removeCallbacks(flush)
        flushScheduled = false
        val progress = pending ?: return
        pending = null
        lastPostedAt = SystemClock.uptimeMillis()
        post(buildProgress(progress))
    }

    fun completionText(operation: CopyOperation): String = when {
        operation.status == OperationStatus.INTERRUPTED -> context.getString(R.string.notification_interrupted)

        operation.status == OperationStatus.STOPPED_BY_USER -> context.getString(R.string.notification_stopped)

        operation.status == OperationStatus.STOPPED_DISK_FULL ->
            context.getString(R.string.notification_failed_disk_full)

        operation.status == OperationStatus.COMPLETED -> context.getString(
            R.string.notification_complete,
            operation.copiedFiles,
            operation.skippedFiles,
            formatSize(operation.bytesTransferred),
            formatDuration(operation),
        )

        operation.copiedFiles > 0 -> context.getString(
            R.string.notification_partial,
            operation.copiedFiles,
            operation.skippedFiles,
            operation.failedFiles,
            formatSize(operation.bytesTransferred),
            formatDuration(operation),
        )

        operation.failedFiles > 0 -> context.resources.getQuantityString(
            R.plurals.notification_failed_files,
            operation.failedFiles,
            operation.failedFiles,
        )

        else -> context.getString(R.string.notification_failed)
    }

    fun buildCompletion(operation: CopyOperation): Notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
        .setSmallIcon(iconFor(operation))
        .setContentTitle(context.getString(R.string.app_name))
        .setContentText(completionText(operation))
        .setAutoCancel(true)
        .setContentIntent(openRoute(Routes.summary(operation.id)))
        .build()

    /**
     * Replaces the progress notification; later progress updates are ignored. Uses its own ID because
     * the system re-posts a detached foreground notification asynchronously and would overwrite it.
     */
    fun showCompletion(operation: CopyOperation) {
        synchronized(this) {
            completed = true
            pending = null
            flushScheduled = false
            handler.removeCallbacks(flush)
        }
        manager.cancel(NOTIFICATION_ID)
        post(buildCompletion(operation), COMPLETION_ID)
    }

    private fun post(notification: Notification, id: Int = NOTIFICATION_ID) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!manager.areNotificationsEnabled()) return
        manager.notify(id, notification)
    }

    @DrawableRes
    private fun iconFor(operation: CopyOperation): Int = when {
        operation.status == OperationStatus.COMPLETED -> R.drawable.ic_notification

        operation.status == OperationStatus.STOPPED_DISK_FULL -> R.drawable.ic_notification_error

        operation.status == OperationStatus.COMPLETED_WITH_ERRORS && operation.copiedFiles == 0 ->
            R.drawable.ic_notification_error

        else -> R.drawable.ic_notification_warning
    }

    private fun openRoute(route: String): PendingIntent = PendingIntent.getActivity(
        context,
        route.hashCode(),
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_ROUTE, route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        const val CHANNEL_PROGRESS = "copy_progress"
        const val CHANNEL_RESULT = "copy_result"
        const val NOTIFICATION_ID = 1001
        const val COMPLETION_ID = 1002

        /** MainActivity navigates to this route when opened from a notification (T099). */
        const val EXTRA_ROUTE = "com.modernsmbsync.extra.ROUTE"
        const val THROTTLE_MS = 500L
        private const val PERCENT = 100
        private const val KB = 1024.0
        private const val SECONDS_PER_MINUTE = 60L
        private const val MINUTES_PER_HOUR = 60L
        private const val MS_PER_SECOND = 1000L

        private fun percentOf(progress: CopyProgress): Int = if (progress.totalBytes > 0) {
            (progress.bytesTransferred * PERCENT / progress.totalBytes).toInt().coerceIn(0, PERCENT)
        } else {
            progress.percent
        }

        fun formatSize(bytes: Long): String {
            if (bytes < KB) return "$bytes B"
            var value = bytes / KB
            var unit = 0
            while (value >= KB && unit < UNITS.lastIndex) {
                value /= KB
                unit++
            }
            return String.format(Locale.ROOT, "%.1f %s", value, UNITS[unit])
        }

        private val UNITS = listOf("KB", "MB", "GB", "TB")

        fun formatDuration(operation: CopyOperation): String {
            val ms = (operation.finishedAtEpochMs ?: operation.startedAtEpochMs) - operation.startedAtEpochMs
            val seconds = (ms / MS_PER_SECOND).coerceAtLeast(0)
            if (seconds < SECONDS_PER_MINUTE) return "$seconds s"
            val minutes = (seconds + SECONDS_PER_MINUTE / 2) / SECONDS_PER_MINUTE
            return if (minutes < MINUTES_PER_HOUR) {
                "$minutes min"
            } else {
                "${minutes / MINUTES_PER_HOUR} h ${minutes % MINUTES_PER_HOUR} min"
            }
        }
    }
}
