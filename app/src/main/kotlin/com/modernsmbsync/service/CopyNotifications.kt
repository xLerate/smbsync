package com.modernsmbsync.service

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import com.modernsmbsync.R
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.CopyProgress

class CopyNotifications(private val context: Context) {
    fun progressText(progress: CopyProgress?): String = ""

    fun buildProgress(progress: CopyProgress?): Notification =
        NotificationCompat.Builder(context, CHANNEL_PROGRESS).setSmallIcon(R.drawable.ic_notification).build()

    fun showProgress(progress: CopyProgress) = Unit

    fun completionText(operation: CopyOperation): String = ""

    fun showCompletion(operation: CopyOperation) = Unit

    companion object {
        const val CHANNEL_PROGRESS = "copy_progress"
        const val CHANNEL_RESULT = "copy_result"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_ROUTE = "com.modernsmbsync.extra.ROUTE"
    }
}
