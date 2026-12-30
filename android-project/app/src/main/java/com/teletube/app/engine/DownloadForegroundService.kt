package com.teletube.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.teletube.app.MainActivity
import com.teletube.app.model.DownloadJobStatus

/**
 * Keeps YouTube/link conversions and Telegram MP3/video downloads + Saved Messages uploads
 * alive in the background with a single calm, consolidated notification.
 */
class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DownloadQueueManager.ensureContext(this)
        val notification = buildNotification(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (!DownloadQueueManager.hasActiveWork()) {
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "teletube_downloads"
        private const val NOTIFICATION_ID = 4201

        fun startOrRefresh(context: Context) {
            val intent = Intent(context, DownloadForegroundService::class.java)
            if (DownloadQueueManager.hasActiveWork()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } else {
                context.stopService(intent)
            }
        }

        @Volatile
        private var lastNotificationUpdateMs: Long = 0L

        fun updateNotification(context: Context, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && now - lastNotificationUpdateMs < 400L) return
            lastNotificationUpdateMs = now
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureChannel(context)
            mgr.notify(NOTIFICATION_ID, buildNotification(context))
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "TeleTube Background Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress for YouTube and Telegram background downloads and syncs."
                }
                mgr.createNotificationChannel(channel)
            }
        }

        private fun buildNotification(context: Context): Notification {
            val jobs = DownloadQueueManager.jobs.value
            val tel = DownloadQueueManager.telemetry.value
            val active = jobs.filter {
                it.status == DownloadJobStatus.RUNNING ||
                    it.status == DownloadJobStatus.VERIFYING ||
                    it.status == DownloadJobStatus.QUEUED
            }
            val lead = active.firstOrNull()
            val title = when {
                active.isEmpty() -> "TeleTube transfers complete"
                active.size == 1 -> lead?.title ?: "Transferring..."
                else -> "Transferring ${active.size} items (${tel.activeDownloadCount}↓ ${tel.activeUploadCount}↑)"
            }
            val avgProgress = if (active.isEmpty()) 100 else active.map { it.progressPercent }.average().toInt()
            val speedParts = buildList {
                if (tel.downloadBytesPerSec > 0L) add("↓ ${formatNotifSpeed(tel.downloadBytesPerSec)}")
                if (tel.uploadBytesPerSec > 0L) add("↑ ${formatNotifSpeed(tel.uploadBytesPerSec)}")
            }
            val text = when {
                speedParts.isNotEmpty() && lead != null -> "${speedParts.joinToString(" · ")} · ${lead.statusLine}"
                lead != null -> lead.statusLine
                else -> "All downloads and cloud uploads finished."
            }

            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openIntent)
                .setOnlyAlertOnce(true)
                .setOngoing(active.isNotEmpty())
                .setProgress(100, avgProgress.coerceIn(0, 100), active.isNotEmpty() && avgProgress == 0)
                .build()
        }

        private fun formatNotifSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return ""
            val mb = bytesPerSec / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB/s", mb)
            else "${bytesPerSec / 1024L} KB/s"
        }
    }
}
