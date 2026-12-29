package com.hesam.megadownloader.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hesam.megadownloader.MainActivity
import com.hesam.megadownloader.MegaDownloaderApp
import com.hesam.megadownloader.R
import com.hesam.megadownloader.data.model.ActiveDownloadState
import com.hesam.megadownloader.data.model.DownloadPhase
import com.hesam.megadownloader.data.model.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Android Foreground Service (type: dataSync) keeping active downloads alive in the background
 * with detailed progress notifications and graceful handling of denied notification permission
 * and Android 15+/16 timeout callbacks.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val coordinator = (application as MegaDownloaderApp).container.downloadCoordinator

        when (action) {
            ACTION_START_DOWNLOAD -> {
                val fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty()
                val initial = buildProgressNotification(
                    ActiveDownloadState(phase = DownloadPhase.PREPARING, fileName = fileName)
                )
                startAsForeground(initial)
                startObserving(coordinator)
            }
            ACTION_CANCEL -> {
                observerJob?.cancel()
                stopForegroundCompat()
                stopSelf()
            }
            ACTION_USER_CANCEL -> {
                coordinator.cancelActiveDownload()
                observerJob?.cancel()
                stopForegroundCompat()
                stopSelf()
            }
            ACTION_NOTIFY_COMPLETE -> {
                val fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty()
                observerJob?.cancel()
                stopForegroundCompat()
                postCompletionNotification(fileName)
                stopSelf()
            }
            ACTION_NOTIFY_FAILED -> {
                val fileName = intent.getStringExtra(EXTRA_FILE_NAME).orEmpty()
                val errorRes = intent.getIntExtra(EXTRA_ERROR_RES, R.string.error_download_failed_restart)
                observerJob?.cancel()
                stopForegroundCompat()
                postFailureNotification(fileName, errorRes)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val coordinator = (application as MegaDownloaderApp).container.downloadCoordinator
        coordinator.cancelActiveDownload()
        observerJob?.cancel()
        stopForegroundCompat()
        stopSelf(startId)
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startObserving(coordinator: DownloadCoordinator) {
        val settingsRepo = (application as MegaDownloaderApp).container.settingsRepository
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            kotlinx.coroutines.flow.combine(
                coordinator.state,
                settingsRepo.settingsFlow
            ) { state, settings ->
                state to settings.speedUnit
            }.collectLatest { (state, speedUnit) ->
                val shouldShow = state.isActiveTransfer ||
                    state.phase == DownloadPhase.VALIDATING ||
                    state.phase == DownloadPhase.ANALYZING
                if (shouldShow) {
                    notifySafe(NOTIFICATION_ID_PROGRESS, buildProgressNotification(state, speedUnit))
                }
            }
        }
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun buildProgressNotification(
        state: ActiveDownloadState,
        speedUnit: com.hesam.megadownloader.data.model.SpeedUnit = com.hesam.megadownloader.data.model.SpeedUnit.MB_PER_SEC
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_USER_CANCEL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when (state.phase) {
            DownloadPhase.VALIDATING -> getString(R.string.state_validating)
            DownloadPhase.ANALYZING -> getString(R.string.state_analyzing)
            DownloadPhase.PREPARING -> getString(R.string.notif_status_preparing)
            DownloadPhase.PROCESSING -> getString(R.string.notif_status_processing)
            DownloadPhase.VERIFYING -> getString(R.string.state_verifying)
            else -> getString(R.string.notif_status_downloading)
        }

        val sizeLine = if (state.totalBytes > 0L) {
            "${FormatUtils.formatBytes(state.downloadedBytes)} / ${FormatUtils.formatBytes(state.totalBytes)}"
        } else if (state.downloadedBytes > 0L) {
            FormatUtils.formatBytes(state.downloadedBytes)
        } else {
            ""
        }
        val speedLine = FormatUtils.formatSpeed(state.speedBytesPerSec, speedUnit)
        val etaLine = FormatUtils.formatEta(state.etaSeconds).takeIf { it.isNotBlank() }?.let { "ETA $it" }.orEmpty()
        val pctLine = if (state.percent in 0..100) "${state.percent}%" else ""

        val detailLine = listOf(sizeLine, speedLine, etaLine, pctLine)
            .filter { it.isNotBlank() }
            .joinToString("  •  ")

        val titleText = if (state.batchTotal > 0 && state.batchIndex > 0) {
            "${getString(R.string.app_name)}  (${state.batchIndex}/${state.batchTotal})"
        } else {
            getString(R.string.app_name)
        }

        val bigText = buildString {
            if (state.fileName.isNotBlank()) appendLine(state.fileName)
            if (detailLine.isNotBlank()) appendLine(detailLine)
            append(statusText)
        }

        val indeterminate = state.percent < 0 ||
            state.phase == DownloadPhase.PREPARING ||
            state.phase == DownloadPhase.VALIDATING ||
            state.phase == DownloadPhase.ANALYZING

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(titleText)
            .setContentText(
                if (detailLine.isNotBlank()) "$detailLine — $statusText" else statusText
            )
            .setSubText(state.fileName.takeIf { it.isNotBlank() })
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setProgress(100, state.percent.coerceIn(0, 100), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.notif_action_cancel),
                cancelIntent
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    private fun postCompletionNotification(fileName: String) {
        val openAppIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_ALERTS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(
                if (fileName.isNotBlank()) "$fileName — ${getString(R.string.state_completed)}"
                else getString(R.string.state_completed)
            )
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    buildString {
                        if (fileName.isNotBlank()) appendLine(fileName)
                        append(getString(R.string.notif_status_completed))
                    }
                )
            )
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        notifySafe(NOTIFICATION_ID_RESULT, notification)
    }

    private fun postFailureNotification(fileName: String, errorRes: Int) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(errorRes))
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    buildString {
                        if (fileName.isNotBlank()) appendLine(fileName)
                        appendLine(getString(errorRes))
                        append(getString(R.string.notif_status_failed))
                    }
                )
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        notifySafe(NOTIFICATION_ID_RESULT, notification)
    }

    private fun notifySafe(id: Int, notification: Notification) {
        if (!hasNotificationPermission()) return
        runCatching {
            NotificationManagerCompat.from(this).notify(id, notification)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val progressChannel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ID_ALERTS,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.notif_channel_desc)
        }
        manager.createNotificationChannel(progressChannel)
        manager.createNotificationChannel(alertChannel)
    }

    companion object {
        const val CHANNEL_ID = "mega_download_progress"
        const val CHANNEL_ID_ALERTS = "mega_download_alerts"
        const val NOTIFICATION_ID_PROGRESS = 1001
        const val NOTIFICATION_ID_RESULT = 1002

        const val ACTION_START_DOWNLOAD = "com.hesam.megadownloader.action.START_DOWNLOAD"
        const val ACTION_CANCEL = "com.hesam.megadownloader.action.STOP_SERVICE"
        const val ACTION_USER_CANCEL = "com.hesam.megadownloader.action.USER_CANCEL"
        const val ACTION_NOTIFY_COMPLETE = "com.hesam.megadownloader.action.NOTIFY_COMPLETE"
        const val ACTION_NOTIFY_FAILED = "com.hesam.megadownloader.action.NOTIFY_FAILED"

        const val EXTRA_FILE_NAME = "extra_file_name"
        const val EXTRA_ERROR_RES = "extra_error_res"
    }
}
