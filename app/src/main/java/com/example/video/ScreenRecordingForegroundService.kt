package com.example.video

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CompletableDeferred

/**
 * Android 14+ compliant foreground service strictly scoped to `mediaProjection`.
 * Guarantees `startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)` completes
 * before `MediaProjectionManager.getMediaProjection()` is invoked.
 */
class ScreenRecordingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_RECORDING -> {
                LocalScreenRecorder.stopRecording(applicationContext)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_DISMISS -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val label = intent?.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() } ?: "Screen recording"
        ensureChannel(applicationContext)
        val notification = buildNotification(label)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            readyDeferred?.complete(true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start mediaProjection foreground service", e)
            readyDeferred?.complete(false)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        readyDeferred?.complete(false)
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        LocalScreenRecorder.stopRecording(applicationContext)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Call & Gameplay Video Recording",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while saving a call or gameplay video locally."
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(label: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(0xFFEF4444.toInt())
            .setContentTitle("Recording $label")
            .setContentText("Saving full-screen video locally")
            .setOngoing(true)
            .setUsesChronometer(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    9501,
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0,
                "Stop & Save",
                PendingIntent.getService(
                    this,
                    9502,
                    Intent(this, ScreenRecordingForegroundService::class.java).apply {
                        action = ACTION_STOP_RECORDING
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    companion object {
        private const val TAG = "ScreenRecFGS"
        private const val CHANNEL_ID = "morgan_screen_recording_v1"
        private const val NOTIFICATION_ID = 9500
        private const val ACTION_STOP_RECORDING = "com.example.video.ACTION_STOP_SCREEN_REC"
        private const val ACTION_DISMISS = "com.example.video.ACTION_DISMISS_SCREEN_REC"
        private const val EXTRA_LABEL = "extra_label"

        @Volatile
        private var readyDeferred: CompletableDeferred<Boolean>? = null

        suspend fun startAndAwaitReady(context: Context, label: String): Boolean {
            val deferred = CompletableDeferred<Boolean>()
            readyDeferred = deferred
            val intent = Intent(context.applicationContext, ScreenRecordingForegroundService::class.java).apply {
                putExtra(EXTRA_LABEL, label)
            }
            val started = runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
                true
            }.getOrElse { err ->
                Log.e(TAG, "Unable to launch ScreenRecordingForegroundService", err)
                false
            }
            if (!started) {
                readyDeferred = null
                return false
            }
            return kotlinx.coroutines.withTimeoutOrNull(3_000L) { deferred.await() } ?: false
        }

        fun stop(context: Context) {
            readyDeferred = null
            val intent = Intent(context.applicationContext, ScreenRecordingForegroundService::class.java).apply {
                action = ACTION_DISMISS
            }
            runCatching { context.applicationContext.stopService(intent) }
        }
    }
}
