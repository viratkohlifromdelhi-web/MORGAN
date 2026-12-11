package com.example.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Sticky foreground service (`remoteMessaging`) that keeps Morgan's real-time Firestore and RTDB
 * listeners alive even after the user swipes Morgan away from Recent Apps.
 *
 * Guarantees:
 * - Instant push-like message & game invite notifications while the app is closed.
 * - Instant recipient delivery acknowledgement (`deliveredTo.{uid}` + `status = "delivered"` -> ✓✓)
 *   so senders immediately see double ticks even when the recipient has closed the app.
 * - Self-healing recovery via `onTaskRemoved` restart broadcast + persisted `JobScheduler` watchdog.
 */
class MorganLiveSyncService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val appCtx = applicationContext
        val startedAsFgs = intent?.getBooleanExtra(EXTRA_STARTED_AS_FOREGROUND, false) == true
        val action = intent?.action.orEmpty()

        // If started via startForegroundService(), Android requires startForeground() BEFORE stopSelf().
        if (startedAsFgs) {
            enterForegroundSafely(appCtx)
        }

        if (action == ACTION_STOP) {
            isRunning = false
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        return runCatching {
            FirebaseProvider.ensureInitialized(appCtx)
            AppNotificationManager.init(appCtx)

            val resolvedUid = intent?.getStringExtra(EXTRA_UID)?.trim()?.takeIf { it.isNotBlank() }
                ?: FirebaseProvider.getAuth(appCtx).getOrNull()?.currentUser?.uid?.trim()?.takeIf { it.isNotBlank() }
                ?: getSavedUid(appCtx)

            if (resolvedUid.isNullOrBlank()) {
                isRunning = false
                runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
                return@runCatching START_NOT_STICKY
            }

            saveActiveUid(appCtx, resolvedUid)
            if (!startedAsFgs) {
                enterForegroundSafely(appCtx)
            }

            NotificationWatcher.start(appCtx, resolvedUid)
            MorganSyncWatchdogJobService.schedulePeriodic(appCtx)

            isRunning = true
            START_STICKY
        }.getOrElse { err ->
            Log.w(TAG, "MorganLiveSyncService onStartCommand error: ${err.message}")
            isRunning = false
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun enterForegroundSafely(appCtx: Context) {
        runCatching {
            val notification = AppNotificationManager.buildLiveSyncForegroundNotification(appCtx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    AppNotificationManager.LIVE_SYNC_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                )
            } else {
                startForeground(AppNotificationManager.LIVE_SYNC_NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            Log.w(TAG, "Unable to enter foreground live sync cleanly: ${err.message}")
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val appCtx = applicationContext
        val uid = getSavedUid(appCtx)
        if (!uid.isNullOrBlank()) {
            scheduleRestartBroadcast(appCtx)
            MorganSyncWatchdogJobService.scheduleImmediateCatchUp(appCtx)
            MorganSyncWatchdogJobService.schedulePeriodic(appCtx)
        }
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MorganLiveSyncService"
        private const val PREFS_NAME = "morgan_live_sync_prefs"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val ACTION_START = "com.example.action.START_LIVE_SYNC"
        private const val ACTION_STOP = "com.example.action.STOP_LIVE_SYNC"
        private const val EXTRA_UID = "extra_uid"
        private const val EXTRA_STARTED_AS_FOREGROUND = "extra_started_as_foreground"
        private const val RESTART_REQUEST_CODE = 74_201

        @Volatile
        var isRunning: Boolean = false
            private set

        fun saveActiveUid(context: Context, uid: String) {
            val clean = uid.trim()
            if (clean.isBlank()) return
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_ACTIVE_UID, clean)
                    .apply()
            }
        }

        fun getSavedUid(context: Context): String? = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ACTIVE_UID, null)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()

        fun clearActiveUid(context: Context) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_ACTIVE_UID)
                    .apply()
            }
        }

        fun start(context: Context, uid: String) {
            val cleanUid = uid.trim()
            if (cleanUid.isBlank()) return
            val appCtx = context.applicationContext
            saveActiveUid(appCtx, cleanUid)
            MorganSyncWatchdogJobService.schedulePeriodic(appCtx)

            val useRegularService = AppNotificationManager.isAppInForeground
            val intent = Intent(appCtx, MorganLiveSyncService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_UID, cleanUid)
                putExtra(EXTRA_STARTED_AS_FOREGROUND, !useRegularService)
            }
            val started = runCatching {
                if (useRegularService) {
                    // Starting as a normal service while in foreground avoids
                    // ForegroundServiceDidNotStartInTimeException if OEM/OS restricts FGS promotion.
                    appCtx.startService(intent)
                } else {
                    ContextCompat.startForegroundService(appCtx, intent)
                }
                true
            }.getOrElse { err ->
                Log.w(TAG, "Foreground service start deferred (${err.javaClass.simpleName}): ${err.message}")
                false
            }
            if (!started) {
                MorganSyncWatchdogJobService.scheduleImmediateCatchUp(appCtx)
            }
        }

        fun stop(context: Context, clearSavedUser: Boolean = true) {
            val appCtx = context.applicationContext
            if (clearSavedUser) {
                clearActiveUid(appCtx)
                MorganSyncWatchdogJobService.cancelAll(appCtx)
            }
            isRunning = false
            runCatching {
                val intent = Intent(appCtx, MorganLiveSyncService::class.java).apply {
                    action = ACTION_STOP
                }
                appCtx.stopService(intent)
            }
        }

        internal fun scheduleRestartBroadcast(context: Context) {
            val appCtx = context.applicationContext
            val alarmManager = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val restartIntent = Intent(appCtx, MorganSyncRestartReceiver::class.java).apply {
                action = MorganSyncRestartReceiver.ACTION_RESTART_LIVE_SYNC
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appCtx,
                RESTART_REQUEST_CODE,
                restartIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = SystemClock.elapsedRealtime() + 1_500L
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            }.onFailure {
                runCatching {
                    alarmManager.set(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAt,
                        pendingIntent
                    )
                }
            }
        }
    }
}
