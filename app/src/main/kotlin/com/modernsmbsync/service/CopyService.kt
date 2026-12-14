package com.modernsmbsync.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.VisibleForTesting
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.modernsmbsync.AppContainer
import com.modernsmbsync.ModernSmbSyncApp
import com.modernsmbsync.domain.copy.CopyRequest
import com.modernsmbsync.domain.copy.CopyTimeLimitException
import com.modernsmbsync.domain.copy.RunCommand
import com.modernsmbsync.domain.model.CopyOperation
import com.modernsmbsync.domain.model.SmbCredential
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Runs one copy as a dataSync foreground service (research.md R3). The UI observes it only through
 * [com.modernsmbsync.domain.copy.CopyStateHolder]; there is no binding and no automatic restart.
 */
class CopyService : Service() {
    private lateinit var container: AppContainer
    private lateinit var scope: CoroutineScope
    private lateinit var notifications: CopyNotifications
    private var job: Job? = null

    @get:VisibleForTesting
    lateinit var wakeLock: WakeLockHolder
        private set

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        container = (application as ModernSmbSyncApp).container
        scope = CoroutineScope(SupervisorJob() + container.dispatchers.io)
        notifications = CopyNotifications(this)
        wakeLock = WakeLockHolder(getSystemService(PowerManager::class.java))
        current = this
    }

    // The type constant is inlined; ServiceCompat ignores it below API 29.
    @SuppressLint("InlinedApi")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Notification actions use startService, so no startForeground is owed; ignored when idle.
        when (intent?.action) {
            ACTION_PAUSE, ACTION_RESUME -> {
                if (job == null) {
                    stopSelf(startId)
                } else if (intent.action == ACTION_PAUSE) {
                    container.runControl.pause()
                } else {
                    container.runControl.resume()
                }
                return START_NOT_STICKY
            }
        }
        // Every startForegroundService call must be answered with startForeground, even an ignored one.
        ServiceCompat.startForeground(
            this,
            CopyNotifications.NOTIFICATION_ID,
            notifications.buildProgress(container.copyStateHolder.progress.value),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        val operationId = intent?.getStringExtra(EXTRA_OPERATION_ID)
        if (job == null) {
            if (operationId != null && container.copyStateHolder.tryStart()) {
                job = scope.launch { copy(operationId) }
            } else {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    /** Android 15+: the 6 h data-sync budget is used up; the engine finalizes the run as INTERRUPTED. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        job?.cancel(CopyTimeLimitException()) ?: stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (current === this) current = null
        super.onDestroy()
    }

    private suspend fun copy(operationId: String) {
        var result: CopyOperation? = null
        try {
            wakeLock.withWakeLock {
                val request = request(operationId) ?: return@withWakeLock
                coroutineScope {
                    val followPause = launch {
                        container.runControl.command.collect {
                            if (it == RunCommand.PAUSE) wakeLock.pause() else wakeLock.resume()
                        }
                    }
                    try {
                        result = container.copyEngine.run(request) { progress ->
                            container.copyStateHolder.update(progress)
                            notifications.showProgress(progress)
                        }
                    } finally {
                        followPause.cancel()
                    }
                }
            }
        } catch (e: CancellationException) {
            result = withContext(NonCancellable) {
                container.operationRepository.latest().first()?.takeIf { it.id == operationId }
            }
            throw e
        } finally {
            withContext(NonCancellable + container.dispatchers.main) {
                container.copyStateHolder.finish(result)
                ServiceCompat.stopForeground(this@CopyService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                result?.let(notifications::showCompletion)
                stopSelf()
            }
        }
    }

    private suspend fun request(operationId: String): CopyRequest? {
        val folder = container.settingsRepository.localFolder.first() ?: return null
        val connection = container.settingsRepository.smbConnection.first() ?: return null
        val credential = container.credentialRepository.loadPassword() ?: SmbCredential(CharArray(0))
        return CopyRequest(operationId, folder, connection, credential)
    }

    companion object {
        const val EXTRA_OPERATION_ID = "com.modernsmbsync.extra.OPERATION_ID"
        const val ACTION_PAUSE = "com.modernsmbsync.action.PAUSE"
        const val ACTION_RESUME = "com.modernsmbsync.action.RESUME"

        /** The running instance, for device tests. */
        @VisibleForTesting
        @Volatile
        var current: CopyService? = null
            private set

        fun start(context: Context, operationId: String) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, CopyService::class.java).putExtra(EXTRA_OPERATION_ID, operationId),
            )
        }
    }
}
