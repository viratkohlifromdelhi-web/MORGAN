package com.example.audio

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

/**
 * Android 14+ microphone Foreground Service keeping uncapped HQ game audio recordings alive
 * while players switch apps or lock the screen. Provides Pause/Resume and Stop & Save actions.
 */
class RecordingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                if (!GameAudioRecorder.sessionState.value.isRecording) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                GameAudioRecorder.togglePause(applicationContext)
            }
            ACTION_STOP_AND_SAVE -> {
                GameAudioRecorder.stopAndStage(applicationContext)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val state = GameAudioRecorder.sessionState.value
        val title = intent?.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() }
            ?: if (state.isPaused) "Game Recording Paused" else "Recording Game Audio"
        val subtitle = "${state.mode.badge} • ${state.quality.badge} • Tap to return"
        val elapsedMs = GameAudioRecorder.currentElapsedMs()

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(0xFFD71921.toInt())
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setUsesChronometer(!state.isPaused)
            .setWhen(
                if (state.isRecording) System.currentTimeMillis() - elapsedMs else System.currentTimeMillis()
            )
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    9501,
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0,
                if (state.isPaused) "Resume" else "Pause",
                PendingIntent.getService(
                    this,
                    9502,
                    Intent(this, RecordingForegroundService::class.java).apply {
                        action = ACTION_TOGGLE_PAUSE
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0,
                "Stop & Save",
                PendingIntent.getService(
                    this,
                    9503,
                    Intent(this, RecordingForegroundService::class.java).apply {
                        action = ACTION_STOP_AND_SAVE
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "RecordingForegroundService startForeground warning: ${e.message}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // Save locally before process termination so recordings are never lost when swiped away.
        runCatching { GameAudioRecorder.stopAndSaveLocallyBlocking(applicationContext) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = getSystemService(NotificationManager::class.java) ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Game Audio Recording",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live status for active in-game voice and microphone recordings"
            setShowBadge(false)
        }
        mgr.createNotificationChannel(ch)
    }

    companion object {
        private const val TAG = "RecordingFGS"
        private const val CHANNEL_ID = "morgan_game_recording_v1"
        private const val NOTIFICATION_ID = 9500
        private const val ACTION_STOP_SERVICE = "com.example.audio.ACTION_STOP_SERVICE"
        private const val ACTION_TOGGLE_PAUSE = "com.example.audio.ACTION_TOGGLE_PAUSE"
        private const val ACTION_STOP_AND_SAVE = "com.example.audio.ACTION_STOP_AND_SAVE"
        private const val EXTRA_LABEL = "extra_label"

        fun startOrUpdate(context: Context, label: String? = null) {
            val intent = Intent(context.applicationContext, RecordingForegroundService::class.java).apply {
                if (!label.isNullOrBlank()) putExtra(EXTRA_LABEL, label)
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start RecordingForegroundService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, RecordingForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            runCatching { context.applicationContext.stopService(intent) }
        }
    }
}
