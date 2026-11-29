package com.mori.downloader.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.mori.downloader.MainActivity
import com.mori.downloader.MoriApplication
import com.mori.downloader.R
import com.mori.downloader.data.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var observerJob: Job? = null
    private var eventJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        acquireWakeLock()
        val notification = buildProgressNotification("Pengunduh Alisa", "Mempersiapkan unduhan…", 0, true, "Alisa")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID_PROGRESS, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val dm = (application as MoriApplication).container.downloadManager

        if (observerJob == null) {
            observerJob = serviceScope.launch {
                dm.tasks.collectLatest { tasks ->
                    val active = tasks.filter {
                        it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.RESOLVING ||
                            it.status == DownloadStatus.DOWNLOADING
                    }
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        val first = active.first()
                        val pct = (first.progress * 100).toInt().coerceIn(0, 100)
                        val title = if (active.size == 1) {
                            "[${first.platform}] ${first.title}"
                        } else {
                            "Mengunduh ${active.size} media (${first.platform})"
                        }
                        val text = when (first.status) {
                            DownloadStatus.RESOLVING -> first.errorMessage ?: "Mengurai tautan media…"
                            DownloadStatus.QUEUED -> "Dalam antrean…"
                            else -> if (first.totalBytes > 0) "$pct% • ${first.fileName}" else first.fileName
                        }
                        val nm = getSystemService(NotificationManager::class.java)
                        nm.notify(
                            NOTIF_ID_PROGRESS,
                            buildProgressNotification(
                                title = title,
                                text = text,
                                progress = pct,
                                indeterminate = first.totalBytes <= 0 || first.status != DownloadStatus.DOWNLOADING,
                                subText = first.platform,
                            ),
                        )
                    }
                }
            }
        }

        if (eventJob == null) {
            eventJob = serviceScope.launch {
                dm.events.collect { ev ->
                    val nm = getSystemService(NotificationManager::class.java)
                    when (ev) {
                        is DownloadEvent.Finished -> {
                            nm.notify(
                                ev.task.id.hashCode(),
                                buildResultNotification(
                                    title = "${getString(R.string.notif_complete)} • ${ev.task.platform}",
                                    text = ev.task.fileName,
                                    isError = false,
                                ),
                            )
                        }
                        is DownloadEvent.Failed -> {
                            nm.notify(
                                ev.task.id.hashCode(),
                                buildResultNotification(
                                    title = "${getString(R.string.notif_failed)} • ${ev.task.platform}",
                                    text = "${ev.task.title}: ${ev.reason}",
                                    isError = true,
                                ),
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Alisa:DownloadWakeLock").apply {
                acquire(15 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                getString(R.string.notif_channel_download),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_download_desc)
            }
            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE,
                getString(R.string.notif_channel_complete),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.notif_channel_complete_desc)
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(completeChannel)
        }
    }

    private fun contentPendingIntent(): PendingIntent {
        val i = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean,
        subText: String,
    ) = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(title)
        .setContentText(text)
        .setSubText(subText)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(contentPendingIntent())
        .setProgress(100, progress, indeterminate)
        .build()

    private fun buildResultNotification(title: String, text: String, isError: Boolean) =
        NotificationCompat.Builder(this, CHANNEL_COMPLETE)
            .setSmallIcon(if (isError) android.R.drawable.stat_notify_error else android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent())
            .build()

    companion object {
        const val CHANNEL_PROGRESS = "alisa_dl_progress"
        const val CHANNEL_COMPLETE = "alisa_dl_complete"
        const val NOTIF_ID_PROGRESS = 20241
    }
}
