package app.capsa

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.capsa.core.model.FileDownload
import app.capsa.feature.discover.server.ServerDownloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/** Keeps Capsa running while comics are downloaded. Android would otherwise stop them soon after the screen is off. */
class ServerDownloadService : Service() {
    private val downloads: ServerDownloads by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watching: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "capsa:downloads")
            .apply { acquire(MAX_RUNNING_MS) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(downloads.files.value.values),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        watching?.cancel()
        watching = scope.launch {
            downloads.files.takeWhile { files -> files.values.any { it.isActive } }.collect { files ->
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(files.values))
                delay(UPDATE_MS)
            }
            // Does nothing if more was asked for in the meantime.
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    /** Android allows this kind of work for a few hours a day, and ends the app if it goes on. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        downloads.stopAll()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun notification(files: Collection<FileDownload>): Notification {
        val left = files.count { it.isActive }
        val percent = files.firstNotNullOfOrNull { (it as? FileDownload.Running)?.percent }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Keeping comics on this device")
            .setContentText(if (left == 1) "1 file left" else "$left files left")
            .setProgress(PERCENT, percent ?: 0, percent == null)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 1
        private const val PERCENT = 100
        private const val UPDATE_MS = 500L
        private const val MAX_RUNNING_MS = 6L * 60L * 60L * 1000L

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, ServerDownloadService::class.java))
    }
}
