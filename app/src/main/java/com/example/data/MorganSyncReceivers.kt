package com.example.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores Morgan's non-FGS background delivery sweeps after device reboot
 * or app update without starting any persistent foreground notification.
 */
class MorganBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val appCtx = context.applicationContext
        AppNotificationManager.cancelLiveSyncNotification(appCtx)
        val uid = MorganLiveSyncService.getSavedUid(appCtx) ?: return
        runCatching {
            BackgroundDeliveryWorker.schedulePeriodicFallback(appCtx)
            MorganSyncWatchdogJobService.schedule(appCtx)
        }
    }
}

/**
 * Native Android JobScheduler watchdog (runs silently every 15 minutes when network is available).
 * Performs a lightweight one-shot Firestore delivery-receipt sweep for undelivered messages
 * without ever showing a persistent foreground notification.
 */
class MorganSyncWatchdogJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val appCtx = applicationContext
        val uid = MorganLiveSyncService.getSavedUid(appCtx)
        if (uid.isNullOrBlank()) {
            jobFinished(params, false)
            return false
        }
        scope.launch {
            runCatching {
                AppNotificationManager.init(appCtx)
                NotificationWatcher.runOneShotBackgroundSweep(appCtx, uid)
            }.onFailure { err ->
                Log.w(TAG, "Watchdog sync sweep error: ${err.message}")
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    companion object {
        private const val TAG = "MorganSyncWatchdog"
        private const val JOB_ID = 44_901

        fun schedule(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            val existing = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                scheduler.getPendingJob(JOB_ID)
            } else {
                scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
            }
            if (existing != null) return

            val component = ComponentName(appCtx, MorganSyncWatchdogJobService::class.java)
            val builder = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                builder.setPeriodic(60L * 60L * 1000L, 15L * 60L * 1000L)
            } else {
                builder.setPeriodic(60L * 60L * 1000L)
            }
            runCatching {
                scheduler.schedule(builder.build())
            }.onFailure { err ->
                Log.w(TAG, "Failed to schedule sync watchdog job: ${err.message}")
            }
        }

        fun cancel(context: Context) {
            val scheduler = context.applicationContext
                .getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            runCatching { scheduler.cancel(JOB_ID) }
        }
    }
}
