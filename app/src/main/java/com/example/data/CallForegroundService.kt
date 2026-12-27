package com.example.data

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
import com.example.call.CallSignalingRepository

/**
 * Ongoing call Foreground Service compliant with Android 14+ foregroundServiceType rules:
 * - Declares `ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE` when voice-only / camera off.
 * - Escalates to `MICROPHONE | CAMERA` strictly while publishing local camera video.
 * - Tears down immediately on Pause, End Call, or `onTaskRemoved`.
 */
class CallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_END_CALL -> {
                CallSignalingRepository.endActiveCall(applicationContext)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                VoiceCallManager.toggleMute()
            }
        }

        val peerName = intent?.getStringExtra(EXTRA_PEER_NAME)?.takeIf { it.isNotBlank() } ?: "Active call"
        val isVideo = intent?.getBooleanExtra(EXTRA_IS_VIDEO, false) == true
        val isMuted = VoiceCallManager.state.value.isMuted

        AppNotificationManager.init(applicationContext)
        val notification = buildNotification(peerName = peerName, isVideo = isVideo, isMuted = isMuted)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val fgType = if (isVideo) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(AppNotificationManager.ACTIVE_CALL_NOTIFICATION_ID, notification, fgType)
            } else {
                startForeground(AppNotificationManager.ACTIVE_CALL_NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "CallForegroundService startForeground warning: ${e.message}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        CallSignalingRepository.endActiveCall(applicationContext)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(peerName: String, isVideo: Boolean, isMuted: Boolean) =
        NotificationCompat.Builder(this, AppNotificationManager.CHANNEL_ACTIVE_CALL)
            .setSmallIcon(R.drawable.ic_stat_morgan)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(peerName)
            .setContentText(
                when {
                    isMuted -> "Muted • Tap to return to call"
                    isVideo -> "Video call in progress"
                    else -> "Voice call in progress"
                }
            )
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setUsesChronometer(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    9401,
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0,
                if (isMuted) "Unmute" else "Mute",
                PendingIntent.getService(
                    this,
                    9402,
                    Intent(this, CallForegroundService::class.java).apply {
                        action = ACTION_TOGGLE_MUTE
                        putExtra(EXTRA_PEER_NAME, peerName)
                        putExtra(EXTRA_IS_VIDEO, isVideo)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0,
                "End",
                PendingIntent.getService(
                    this,
                    9403,
                    Intent(this, CallForegroundService::class.java).apply {
                        action = ACTION_END_CALL
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    companion object {
        private const val TAG = "CallForegroundService"
        private const val ACTION_STOP = "com.example.call.ACTION_STOP"
        private const val ACTION_END_CALL = "com.example.call.ACTION_END_CALL"
        private const val ACTION_TOGGLE_MUTE = "com.example.call.ACTION_TOGGLE_MUTE"
        private const val EXTRA_PEER_NAME = "extra_peer_name"
        private const val EXTRA_IS_VIDEO = "extra_is_video"

        fun startOrUpdate(context: Context, peerName: String, isVideo: Boolean) {
            val intent = Intent(context.applicationContext, CallForegroundService::class.java).apply {
                putExtra(EXTRA_PEER_NAME, peerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start CallForegroundService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context.applicationContext, CallForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.applicationContext.stopService(intent) }
        }
    }
}
