package com.example.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Restores Morgan's live sync service & background delivery watchdog after device reboot
 * or app update so closed-app alerts and double-tick receipts resume automatically.
 */
class MorganBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action.orEmpty()
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) {
            return
        }
        val appCtx = context.applicationContext
        val uid = MorganLiveSyncService.getSavedUid(appCtx) ?: return
        MorganSyncWatchdogJobService.schedulePeriodic(appCtx)
        MorganSyncWatchdogJobService.scheduleImmediateCatchUp(appCtx)
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            MorganLiveSyncService.start(appCtx, uid)
        }
    }
}

/**
 * Triggered shortly after the user swipes Morgan away from Recent Apps to re-engage the
 * sticky live sync service (or run an immediate JobScheduler sweep if OEM restricts FGS).
 */
class MorganSyncRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appCtx = context.applicationContext
        val uid = MorganLiveSyncService.getSavedUid(appCtx) ?: return
        MorganSyncWatchdogJobService.schedulePeriodic(appCtx)
        MorganSyncWatchdogJobService.scheduleImmediateCatchUp(appCtx)
        if (!MorganLiveSyncService.isRunning &&
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        ) {
            MorganLiveSyncService.start(appCtx, uid)
        }
    }

    companion object {
        const val ACTION_RESTART_LIVE_SYNC = "com.example.action.RESTART_LIVE_SYNC"
    }
}

/**
 * Self-healing persisted `JobService` watchdog (runs every 15 minutes with network connectivity,
 * plus an immediate one-shot catch-up job after task swipe or boot).
 */
class MorganSyncWatchdogJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val appCtx = applicationContext
        val uid = MorganLiveSyncService.getSavedUid(appCtx)
        if (uid.isNullOrBlank()) {
            jobFinished(params, false)
            return false
        }

        activeJob?.cancel()
        activeJob = serviceScope.launch {
            try {
                FirebaseProvider.ensureInitialized(appCtx)
                AppNotificationManager.init(appCtx)

                NotificationWatcher.start(appCtx, uid)
                NotificationWatcher.runOneShotBackgroundSweep(appCtx, uid)

                if (!MorganLiveSyncService.isRunning) {
                    MorganLiveSyncService.start(appCtx, uid)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Background sync watchdog sweep failed: ${t.message}")
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        activeJob?.cancel()
        activeJob = null
        return true
    }

    override fun onDestroy() {
        activeJob?.cancel()
        activeJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "MorganSyncWatchdog"
        private const val PERIODIC_WATCHDOG_JOB_ID = 74_101
        private const val IMMEDIATE_CATCHUP_JOB_ID = 74_102
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1_000L

        fun schedulePeriodic(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            val existing = scheduler.getPendingJob(PERIODIC_WATCHDOG_JOB_ID)
            if (existing != null) return

            val component = ComponentName(appCtx, MorganSyncWatchdogJobService::class.java)
            val info = JobInfo.Builder(PERIODIC_WATCHDOG_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(PERIODIC_INTERVAL_MS)
                .setPersisted(true)
                .build()
            runCatching { scheduler.schedule(info) }
                .onFailure { Log.w(TAG, "Failed scheduling periodic watchdog: ${it.message}") }
        }

        fun scheduleImmediateCatchUp(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            val component = ComponentName(appCtx, MorganSyncWatchdogJobService::class.java)
            val info = JobInfo.Builder(IMMEDIATE_CATCHUP_JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(1_500L)
                .setOverrideDeadline(15_000L)
                .build()
            runCatching { scheduler.schedule(info) }
                .onFailure { Log.w(TAG, "Failed scheduling immediate catch-up: ${it.message}") }
        }

        fun cancelAll(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            runCatching {
                scheduler.cancel(PERIODIC_WATCHDOG_JOB_ID)
                scheduler.cancel(IMMEDIATE_CATCHUP_JOB_ID)
            }
        }
    }
}
