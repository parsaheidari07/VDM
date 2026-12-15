package com.example.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.VdmApplication
import com.example.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        val app = application as? VdmApplication
        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                app?.engine?.pauseAll("Paused from notification")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RESUME_ALL -> {
                app?.engine?.startAll()
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val notif = buildProgressNotification(
            context = this,
            snapshot = app?.engine?.telemetry?.value ?: EngineTelemetrySnapshot()
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_PROGRESS, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID_PROGRESS, notif)
        }
        return START_STICKY
    }

    companion object {
        const val ACTION_START = "com.example.vdm.ACTION_START"
        const val ACTION_STOP = "com.example.vdm.ACTION_STOP"
        const val ACTION_PAUSE_ALL = "com.example.vdm.ACTION_PAUSE_ALL"
        const val ACTION_RESUME_ALL = "com.example.vdm.ACTION_RESUME_ALL"

        private const val CHANNEL_PROGRESS = "vdm_progress"
        private const val CHANNEL_COMPLETE = "vdm_complete"
        private const val NOTIF_ID_PROGRESS = 1001

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_PROGRESS) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_PROGRESS,
                        context.getString(R.string.notif_channel_progress_name),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = context.getString(R.string.notif_channel_progress_desc)
                        setShowBadge(false)
                    }
                )
            }
            if (nm.getNotificationChannel(CHANNEL_COMPLETE) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_COMPLETE,
                        context.getString(R.string.notif_channel_complete_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.notif_channel_complete_desc)
                    }
                )
            }
        }

        fun updateProgressNotification(context: Context, snapshot: EngineTelemetrySnapshot) {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.notify(NOTIF_ID_PROGRESS, buildProgressNotification(context, snapshot))
        }

        private fun buildProgressNotification(context: Context, snapshot: EngineTelemetrySnapshot): Notification {
            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val pauseIntent = PendingIntent.getService(
                context,
                1,
                Intent(context, DownloadForegroundService::class.java).apply { action = ACTION_PAUSE_ALL },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val totalBytes = snapshot.taskTelemetry.values.sumOf { it.totalBytes.coerceAtLeast(0L) }
            val doneBytes = snapshot.taskTelemetry.values.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
            val progressPct = if (totalBytes > 0L) ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0

            val title = "VDM · ${snapshot.activeTaskCount} active · ${FormatUtils.formatSpeed(snapshot.globalSpeedBytesPerSec)}"
            val content = if (totalBytes > 0L) {
                "${FormatUtils.formatBytes(doneBytes)} / ${FormatUtils.formatBytes(totalBytes)} ($progressPct%)"
            } else {
                "${FormatUtils.formatBytes(doneBytes)} transferred"
            }

            return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progressPct, totalBytes <= 0L)
                .setContentIntent(openIntent)
                .addAction(android.R.drawable.ic_media_pause, "Pause All", pauseIntent)
                .build()
        }

        fun notifyCompletion(context: Context, fileName: String, success: Boolean, message: String = "") {
            ensureChannels(context)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openIntent = PendingIntent.getActivity(
                context,
                2,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
                .setSmallIcon(if (success) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
                .setContentTitle(if (success) "Download Complete" else "Download Failed")
                .setContentText(if (success) fileName else "$fileName — $message")
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()
            nm.notify((System.currentTimeMillis() and 0x7FFF).toInt() + 2000, notif)
        }
    }
}

class BootAndScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? VdmApplication ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val settings = app.settingsStore.getSettingsOnce()
            if (settings.autoStartOnBoot) {
                app.engine.scheduleQueueProcessing()
            }
        }
    }
}
